package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.CandidatosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.PedidosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Acompanhamento;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Cabecalho;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.CriterioDeInelegibilidade;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.PedidosDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.Recrutamento;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.RetiradaDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.SituacoesDePedido;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.TotaisDeVisitas;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse.VisitaDoRelatorio;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoCandidato;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.AvaliacaoElegibilidade;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Criterio;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.RespostaAvaliacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.RegraElegibilidade;
import UEPB.ESWII.ClinicalStudyPB.repository.AvaliacaoElegibilidadeRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.CandidatoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.CriterioRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.RetiradaParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository.ContagemPorTipoESituacao;
import UEPB.ESWII.ClinicalStudyPB.repository.UsuarioRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.ContagemPorVisitaPrevista;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.VisitaNaoAgendada;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository.LinhaDoRelatorio;

/**
 * Monta o relatório de recrutamento e acompanhamento de um estudo (RF22, T151). O conteúdo, as fórmulas e a regra do
 * período estão em {@code docs/sprint4/conteudo-do-relatorio.md} (T150).
 *
 * <p>O relatório é gerado na hora, sem ser armazenado (regra 7), com um único "agora" lido do {@link PainelService}.
 * <b>Sem período</b>, os totais (funil, totais das visitas e pedidos pendentes) são os do {@link PainelService}, para
 * relatório e painel nunca divergirem. <b>Com período</b>, as mesmas definições são aplicadas por consultas com limites
 * de data, e o funil pode não ser decrescente (os incluídos usam a data de inclusão).</p>
 *
 * <p>O número de consultas não depende do número de participantes, de visitas agendadas nem de candidatos (RQ-T151-12).
 * O relatório nunca traz o nome do participante: só o código.</p>
 */
@Service
@Transactional(readOnly = true)
public class RelatorioService {

    /** Limites usados quando só um lado do período (ou nenhum) foi informado; mesmos da agenda. */
    private static final LocalDate DATA_INICIAL = LocalDate.of(1900, 1, 1);
    private static final LocalDate DATA_FINAL = LocalDate.of(2999, 12, 31);

    /** Ordem dos critérios: quem mais reprovou primeiro e, no empate, o título (sem diferenciar maiúsculas) e o id. */
    private static final Comparator<CriterioDeInelegibilidade> ORDEM_DOS_CRITERIOS = Comparator
            .comparingLong(CriterioDeInelegibilidade::quantidade).reversed()
            .thenComparing(CriterioDeInelegibilidade::titulo, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(CriterioDeInelegibilidade::criterioId);

    private final PainelService painel;
    private final EstudoRepository estudos;
    private final UsuarioRepository usuarios;
    private final CandidatoRepository candidatos;
    private final ParticipacaoRepository participacoes;
    private final AvaliacaoElegibilidadeRepository avaliacoes;
    private final CriterioRepository criterios;
    private final VisitaPlanejadaRepository visitasPlanejadas;
    private final VisitaAgendadaRepository visitasAgendadas;
    private final RetiradaParticipacaoRepository retiradas;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final Clock clock;

    public RelatorioService(PainelService painel, EstudoRepository estudos, UsuarioRepository usuarios,
            CandidatoRepository candidatos, ParticipacaoRepository participacoes,
            AvaliacaoElegibilidadeRepository avaliacoes, CriterioRepository criterios,
            VisitaPlanejadaRepository visitasPlanejadas, VisitaAgendadaRepository visitasAgendadas,
            RetiradaParticipacaoRepository retiradas, SolicitacaoParticipanteRepository solicitacoes, Clock clock) {
        this.painel = painel;
        this.estudos = estudos;
        this.usuarios = usuarios;
        this.candidatos = candidatos;
        this.participacoes = participacoes;
        this.avaliacoes = avaliacoes;
        this.criterios = criterios;
        this.visitasPlanejadas = visitasPlanejadas;
        this.visitasAgendadas = visitasAgendadas;
        this.retiradas = retiradas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    /**
     * Gera o relatório do estudo.
     *
     * @param de          início do período, inclusivo; nulo para não limitar
     * @param ate         fim do período, inclusivo (o dia inteiro entra); nulo para não limitar
     * @param geradoPorId usuário autenticado que pediu o relatório
     * @throws RecursoNaoEncontradoException 404 quando o estudo não existe
     * @throws ValidacaoRegraException       400 {@code PARAMETRO_INVALIDO} quando {@code de} é posterior a {@code ate}
     */
    public RelatorioEstudoResponse gerar(UUID estudoId, LocalDate de, LocalDate ate, UUID geradoPorId) {
        return gerar(estudoId, de, ate, geradoPorId, painel.agora());
    }

    /** Igual a {@link #gerar(UUID, LocalDate, LocalDate, UUID)}, para o instante {@code agora} (usado nos testes). */
    public RelatorioEstudoResponse gerar(UUID estudoId, LocalDate de, LocalDate ate, UUID geradoPorId,
            LocalDateTime agora) {
        Estudo estudo = estudos.findById(estudoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudo não encontrado: " + estudoId));
        if (de != null && ate != null && de.isAfter(ate)) {
            throw new ValidacaoRegraException("PARAMETRO_INVALIDO",
                    "A data inicial do período não pode ser posterior à data final.");
        }
        Periodo periodo = new Periodo(de, ate);

        Cabecalho cabecalho = new Cabecalho(estudo.getId(), estudo.getTitulo(), estudo.getStatus(),
                estudo.getResponsavel().getNome(), estudo.getDataInicio(), estudo.getDataFim(), de, ate,
                nomeDe(geradoPorId), agora.atZone(clock.getZone()).toOffsetDateTime(),
                RelatorioEstudoResponse.AVISO_DADOS_FICTICIOS);
        return new RelatorioEstudoResponse(cabecalho, recrutamento(estudoId, periodo),
                acompanhamento(estudoId, periodo, agora));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Recrutamento
    // ---------------------------------------------------------------------------------------------------------------

    private Recrutamento recrutamento(UUID estudoId, Periodo periodo) {
        CandidatosDoPainel porSituacao;
        long incluidos;
        if (periodo.informado()) {
            Map<SituacaoCandidato, Long> contagem = new EnumMap<>(SituacaoCandidato.class);
            candidatos.contarPorSituacaoNoEstudoCadastradosEntre(estudoId, periodo.inicio(), periodo.antesDe())
                    .forEach(linha -> contagem.put(linha.getSituacao(), linha.getTotal()));
            porSituacao = CandidatosDoPainel.de(contagem);
            incluidos = participacoes.contarIncluidosEntre(estudoId, periodo.dataInicial(), periodo.dataFinal());
        } else {
            porSituacao = painel.candidatos(estudoId);
            incluidos = porSituacao.incluido();
        }
        return funil(porSituacao, incluidos, criteriosDeInelegibilidade(estudoId, periodo));
    }

    /**
     * As etapas do funil pela fórmula por situação do painel (RQ-T150-02). {@code incluidos} é passado à parte porque,
     * com período, usa a data de inclusão e não a situação do candidato.
     */
    static Recrutamento funil(CandidatosDoPainel c, long incluidos, List<CriterioDeInelegibilidade> criterios) {
        long avaliados = c.elegivel() + c.naoElegivel() + c.consentido() + c.incluido();
        long elegiveis = c.elegivel() + c.consentido() + c.incluido();
        long comConsentimento = c.consentido() + c.incluido();
        return new Recrutamento(c.total(), avaliados, elegiveis, comConsentimento, incluidos, criterios);
    }

    /**
     * Critérios que reprovaram candidatos: só a avaliação vigente {@code REPROVADO}, contando cada critério que falhou
     * pela própria {@link RegraElegibilidade} (RQ-T151-07). Duas consultas: os critérios e as avaliações com respostas.
     */
    private List<CriterioDeInelegibilidade> criteriosDeInelegibilidade(UUID estudoId, Periodo periodo) {
        // Os critérios são lidos antes das avaliações; mesmo assim o unproxy garante o tipo concreto (inclusão ou
        // exclusão), de que a RegraElegibilidade depende, se a sessão já tiver um proxy da classe abstrata Criterio.
        List<Criterio> doEstudo = criterios.findByEstudoIdOrderByTituloAsc(estudoId).stream()
                .map(criterio -> (Criterio) Hibernate.unproxy(criterio)).toList();
        List<AvaliacaoElegibilidade> reprovadas = avaliacoes.reprovadasVigentesDoEstudo(estudoId, periodo.informado(),
                periodo.inicio(), periodo.antesDe());
        if (reprovadas.isEmpty()) {
            return List.of();
        }
        Map<UUID, Long> quantidades = new HashMap<>();
        for (AvaliacaoElegibilidade avaliacao : reprovadas) {
            Map<UUID, Boolean> aplica = new HashMap<>();
            for (RespostaAvaliacao resposta : avaliacao.getRespostas()) {
                aplica.put(resposta.getCriterio().getId(), resposta.isAplica());
            }
            RegraElegibilidade.avaliar(doEstudo, aplica).falhas()
                    .forEach(falha -> quantidades.merge(falha.getId(), 1L, Long::sum));
        }
        Map<UUID, Criterio> porId = doEstudo.stream().collect(Collectors.toMap(Criterio::getId, Function.identity()));
        return quantidades.entrySet().stream()
                .map(e -> new CriterioDeInelegibilidade(e.getKey(), porId.get(e.getKey()).getTitulo(),
                        porId.get(e.getKey()).getTipo(), e.getValue()))
                .sorted(ORDEM_DOS_CRITERIOS)
                .toList();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Acompanhamento
    // ---------------------------------------------------------------------------------------------------------------

    private Acompanhamento acompanhamento(UUID estudoId, Periodo periodo, LocalDateTime agora) {
        List<VisitaDoRelatorio> visitas = visitasPorVisitaPrevista(estudoId, periodo, agora);
        TotaisDeVisitas totais = periodo.informado() ? somar(visitas) : totaisDoPainel(painel.visitas(estudoId, agora));
        return new Acompanhamento(visitas, totais, taxaDeComparecimento(totais), retiradas(estudoId, periodo),
                pedidos(estudoId, periodo));
    }

    /** Uma linha para cada visita prevista, na ordem, mesmo sem nenhum agendamento (RQ-T151-06). */
    private List<VisitaDoRelatorio> visitasPorVisitaPrevista(UUID estudoId, Periodo periodo, LocalDateTime agora) {
        Map<UUID, ContagemPorVisitaPrevista> contagens = visitasAgendadas
                .contarParaORelatorio(estudoId, agora, periodo.informado(), periodo.inicio(), periodo.antesDe())
                .stream().collect(Collectors.toMap(ContagemPorVisitaPrevista::getVisitaPlanejadaId,
                        Function.identity()));
        Map<UUID, Long> naoAgendadas = new HashMap<>();
        for (VisitaNaoAgendada par : visitasAgendadas.listarNaoAgendadasDeAtivos(estudoId)) {
            // data sugerida: inclusão + dia previsto da visita (RQ-T150-04)
            LocalDate sugerida = par.getDataInclusao().plusDays(par.getDiaPrevisto());
            if (periodo.contem(sugerida)) {
                naoAgendadas.merge(par.getVisitaPlanejadaId(), 1L, Long::sum);
            }
        }
        List<VisitaDoRelatorio> linhas = new ArrayList<>();
        for (LinhaDoRelatorio visita : visitasPlanejadas.listarParaORelatorio(estudoId)) {
            ContagemPorVisitaPrevista c = contagens.get(visita.getId());
            linhas.add(new VisitaDoRelatorio(visita.getId(), visita.getNome(), visita.getOrdem(),
                    c == null ? 0 : valor(c.getRealizadas()), c == null ? 0 : valor(c.getAusentes()),
                    c == null ? 0 : valor(c.getCanceladas()), c == null ? 0 : valor(c.getPendentes()),
                    c == null ? 0 : valor(c.getAtrasadas()), naoAgendadas.getOrDefault(visita.getId(), 0L)));
        }
        return List.copyOf(linhas);
    }

    private static TotaisDeVisitas somar(List<VisitaDoRelatorio> visitas) {
        return new TotaisDeVisitas(
                visitas.stream().mapToLong(VisitaDoRelatorio::realizadas).sum(),
                visitas.stream().mapToLong(VisitaDoRelatorio::ausentes).sum(),
                visitas.stream().mapToLong(VisitaDoRelatorio::canceladas).sum(),
                visitas.stream().mapToLong(VisitaDoRelatorio::pendentes).sum(),
                visitas.stream().mapToLong(VisitaDoRelatorio::atrasadas).sum(),
                visitas.stream().mapToLong(VisitaDoRelatorio::naoAgendadas).sum());
    }

    private static TotaisDeVisitas totaisDoPainel(VisitasDoPainel v) {
        return new TotaisDeVisitas(v.realizadas(), v.ausentes(), v.canceladas(), v.pendentes(), v.atrasadas(),
                v.naoAgendadas());
    }

    /**
     * {@code round(100 × realizadas ÷ (realizadas + ausentes))}; nulo quando não há realizadas nem ausentes. Canceladas
     * não contam (RQ-T151-09).
     */
    static Integer taxaDeComparecimento(TotaisDeVisitas totais) {
        long base = totais.realizadas() + totais.ausentes();
        return base == 0 ? null : (int) Math.round(100.0 * totais.realizadas() / base);
    }

    private List<RetiradaDoRelatorio> retiradas(UUID estudoId, Periodo periodo) {
        return retiradas.listarDoEstudoParaORelatorio(estudoId, periodo.dataInicial(), periodo.dataFinal()).stream()
                .map(r -> new RetiradaDoRelatorio(r.getParticipanteCodigo(), r.getDataRetirada(), r.getMotivo(),
                        r.getSolicitante()))
                .toList();
    }

    private PedidosDoRelatorio pedidos(UUID estudoId, Periodo periodo) {
        Map<TipoSolicitacao, Map<SituacaoSolicitacao, Long>> contagem = new EnumMap<>(TipoSolicitacao.class);
        for (ContagemPorTipoESituacao linha : solicitacoes.contarPorTipoESituacaoNoEstudo(estudoId,
                periodo.informado(), periodo.inicio(), periodo.antesDe())) {
            contagem.computeIfAbsent(linha.getTipo(), tipo -> new EnumMap<>(SituacaoSolicitacao.class))
                    .put(linha.getSituacao(), linha.getTotal());
        }
        // sem período, as pendentes são exatamente as do painel
        PedidosDoPainel doPainel = periodo.informado() ? null : painel.pedidos(estudoId);
        return new PedidosDoRelatorio(
                situacoes(contagem.get(TipoSolicitacao.REAGENDAMENTO),
                        doPainel == null ? null : doPainel.reagendamentoPendentes()),
                situacoes(contagem.get(TipoSolicitacao.RETIRADA),
                        doPainel == null ? null : doPainel.retiradaPendentes()));
    }

    private static SituacoesDePedido situacoes(Map<SituacaoSolicitacao, Long> porSituacao, Long pendentesDoPainel) {
        Map<SituacaoSolicitacao, Long> mapa = porSituacao == null ? Map.of() : porSituacao;
        return new SituacoesDePedido(
                pendentesDoPainel != null ? pendentesDoPainel : mapa.getOrDefault(SituacaoSolicitacao.PENDENTE, 0L),
                mapa.getOrDefault(SituacaoSolicitacao.ATENDIDA, 0L),
                mapa.getOrDefault(SituacaoSolicitacao.RECUSADA, 0L));
    }

    // ---------------------------------------------------------------------------------------------------------------

    private String nomeDe(UUID usuarioId) {
        return usuarioId == null ? "—" : usuarios.findById(usuarioId).map(Usuario::getNome).orElse("—");
    }

    private static long valor(Long numero) {
        return numero == null ? 0 : numero;
    }

    /**
     * O período pedido, com limites já prontos para as consultas: {@code [inicio, antesDe)} em data e hora (o {@code ate}
     * inclui o dia inteiro) e {@code [dataInicial, dataFinal]} em data. Sem período valem limites que não filtram nada.
     */
    private record Periodo(LocalDate de, LocalDate ate) {

        boolean informado() {
            return de != null || ate != null;
        }

        LocalDate dataInicial() {
            return de == null ? DATA_INICIAL : de;
        }

        LocalDate dataFinal() {
            return ate == null ? DATA_FINAL : ate;
        }

        LocalDateTime inicio() {
            return dataInicial().atStartOfDay();
        }

        LocalDateTime antesDe() {
            return dataFinal().plusDays(1).atStartOfDay();
        }

        boolean contem(LocalDate data) {
            return !informado() || (!data.isBefore(dataInicial()) && !data.isAfter(dataFinal()));
        }
    }
}
