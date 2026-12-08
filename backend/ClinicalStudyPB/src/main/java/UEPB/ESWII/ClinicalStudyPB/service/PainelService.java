package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.CandidatosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.ParticipantesDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.PedidosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse.VisitasDoPainel;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ResumoDoEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoCandidato;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoParticipacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.repository.CandidatoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository.DadosDoPainel;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository.ContagemDoPainel;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository;

/**
 * Serviço de leitura do painel do estudo e da visão geral dos estudos (RF21, T144). As definições de cada número estão
 * em {@code docs/sprint4/indicadores-do-painel.md} (T143).
 *
 * <p>Todas as contagens são feitas no banco, com {@code GROUP BY} e {@code CASE}, sem carregar entidades, e em número
 * fixo de consultas: 6 para o painel de um estudo e 4 para a visão geral, qualquer que seja a quantidade de estudos,
 * participantes ou visitas. Cada resposta usa um único instante {@code agora}, lido do {@link Clock} da aplicação.</p>
 *
 * <p><b>Reaproveitamento (relatório do PBI-30, T151):</b> os métodos por bloco ({@link #candidatos}, {@link #participantes},
 * {@link #visitas} e {@link #pedidos}) e as sobrecargas que recebem {@code agora} devolvem exatamente os números do
 * painel, para o relatório não reescrever as fórmulas. Eles não conferem se o estudo existe: quem chama confere antes
 * (por exemplo, com {@link #doEstudo(UUID, LocalDateTime)}).</p>
 */
@Service
@Transactional(readOnly = true)
public class PainelService {

    /** Ordem da visão geral: mais pendências primeiro e, no empate, título (sem diferenciar maiúsculas) e id. */
    static final Comparator<ResumoDoEstudoResponse> ORDEM_DA_VISAO_GERAL = Comparator
            .comparingLong((ResumoDoEstudoResponse r) -> r.visitasAtrasadas() + r.pedidosPendentes()).reversed()
            .thenComparing(ResumoDoEstudoResponse::titulo, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(ResumoDoEstudoResponse::estudoId);

    private final EstudoRepository estudos;
    private final CandidatoRepository candidatos;
    private final ParticipacaoRepository participacoes;
    private final VisitaPlanejadaRepository visitasPlanejadas;
    private final VisitaAgendadaRepository visitasAgendadas;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final Clock clock;

    public PainelService(EstudoRepository estudos, CandidatoRepository candidatos, ParticipacaoRepository participacoes,
            VisitaPlanejadaRepository visitasPlanejadas, VisitaAgendadaRepository visitasAgendadas,
            SolicitacaoParticipanteRepository solicitacoes, Clock clock) {
        this.estudos = estudos;
        this.candidatos = candidatos;
        this.participacoes = participacoes;
        this.visitasPlanejadas = visitasPlanejadas;
        this.visitasAgendadas = visitasAgendadas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    /** O "agora" do painel: hora local do centro, no fuso do {@link Clock} da aplicação. */
    public LocalDateTime agora() {
        return LocalDateTime.now(clock);
    }

    /**
     * Painel de um estudo, com o instante atual.
     *
     * @throws RecursoNaoEncontradoException 404 quando o estudo não existe
     */
    public PainelEstudoResponse doEstudo(UUID estudoId) {
        return doEstudo(estudoId, agora());
    }

    /**
     * Painel de um estudo calculado para o instante {@code agora} (6 consultas).
     *
     * @throws RecursoNaoEncontradoException 404 quando o estudo não existe
     */
    public PainelEstudoResponse doEstudo(UUID estudoId, LocalDateTime agora) {
        DadosDoPainel estudo = estudos.buscarDadosDoPainel(estudoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudo não encontrado: " + estudoId));
        ParticipantesDoPainel participantes = participantes(estudoId, limiteDe(estudo));
        return new PainelEstudoResponse(estudo.getId(), estudo.getTitulo(), estudo.getStatus(), geradoEm(agora),
                candidatos(estudoId),
                participantes,
                visitas(estudoId, agora, participantes.ativos()),
                pedidos(estudoId));
    }

    /**
     * Uma linha por estudo cadastrado, ordenada por {@code visitasAtrasadas + pedidosPendentes} decrescente e depois
     * pelo título, com o instante atual.
     */
    public List<ResumoDoEstudoResponse> resumoDosEstudos() {
        return resumoDosEstudos(agora());
    }

    /** Visão geral calculada para o instante {@code agora} (4 consultas, qualquer que seja o número de estudos). */
    public List<ResumoDoEstudoResponse> resumoDosEstudos(LocalDateTime agora) {
        List<DadosDoPainel> todos = estudos.listarDadosDoPainel();
        if (todos.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = todos.stream().map(DadosDoPainel::getId).toList();

        Map<UUID, Long> incluidos = new HashMap<>();
        participacoes.contarPorEstudoESituacao(ids)
                .forEach(linha -> incluidos.merge(linha.getEstudoId(), linha.getTotal(), Long::sum));
        Map<UUID, ContagemDoPainel> visitas = contagensDeVisitas(ids, agora);
        Map<UUID, Long> pedidosPendentes = new HashMap<>();
        solicitacoes.contarPorEstudoETipo(ids, SituacaoSolicitacao.PENDENTE)
                .forEach(linha -> pedidosPendentes.merge(linha.getEstudoId(), linha.getTotal(), Long::sum));

        return todos.stream()
                .map(estudo -> {
                    ContagemDoPainel contagem = visitas.get(estudo.getId());
                    return new ResumoDoEstudoResponse(estudo.getId(), estudo.getTitulo(), estudo.getStatus(),
                            incluidos.getOrDefault(estudo.getId(), 0L), limiteDe(estudo),
                            contagem == null ? 0 : valor(contagem.getAtrasadas()),
                            pedidosPendentes.getOrDefault(estudo.getId(), 0L));
                })
                .sorted(ORDEM_DA_VISAO_GERAL)
                .toList();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Blocos do painel, reaproveitados pelo relatório (T151). Não conferem a existência do estudo.
    // ---------------------------------------------------------------------------------------------------------------

    /** Candidatos do estudo por situação; o total é a soma das seis (1 consulta). */
    public CandidatosDoPainel candidatos(UUID estudoId) {
        Map<SituacaoCandidato, Long> porSituacao = new EnumMap<>(SituacaoCandidato.class);
        candidatos.contarPorSituacaoNoEstudo(estudoId)
                .forEach(linha -> porSituacao.put(linha.getSituacao(), linha.getTotal()));
        return CandidatosDoPainel.de(porSituacao);
    }

    /** Participantes ativos e retirados e vagas restantes para o {@code limite} do estudo (1 consulta). */
    public ParticipantesDoPainel participantes(UUID estudoId, int limite) {
        long ativos = 0;
        long retirados = 0;
        for (var linha : participacoes.contarPorEstudoESituacao(List.of(estudoId))) {
            if (linha.getSituacao() == SituacaoParticipacao.ATIVO) {
                ativos = linha.getTotal();
            } else if (linha.getSituacao() == SituacaoParticipacao.RETIRADO) {
                retirados = linha.getTotal();
            }
        }
        return ParticipantesDoPainel.de(ativos, retirados, limite);
    }

    /** Visitas do estudo para o instante {@code agora} (3 consultas: participações, visitas previstas e visitas). */
    public VisitasDoPainel visitas(UUID estudoId, LocalDateTime agora) {
        return visitas(estudoId, agora, participantes(estudoId, 0).ativos());
    }

    /** Pedidos {@code PENDENTE} do estudo por tipo (1 consulta). */
    public PedidosDoPainel pedidos(UUID estudoId) {
        long reagendamento = 0;
        long retirada = 0;
        for (var linha : solicitacoes.contarPorEstudoETipo(List.of(estudoId), SituacaoSolicitacao.PENDENTE)) {
            if (linha.getTipo() == TipoSolicitacao.REAGENDAMENTO) {
                reagendamento = linha.getTotal();
            } else if (linha.getTipo() == TipoSolicitacao.RETIRADA) {
                retirada = linha.getTotal();
            }
        }
        return new PedidosDoPainel(reagendamento, retirada);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Visitas com os ativos já contados (2 consultas: visitas previstas e visitas). */
    private VisitasDoPainel visitas(UUID estudoId, LocalDateTime agora, long ativos) {
        long previstas = visitasPlanejadas.contarDoEstudo(estudoId);
        ContagemDoPainel contagem = contagensDeVisitas(List.of(estudoId), agora).get(estudoId);
        if (contagem == null) {
            return new VisitasDoPainel(0, 0, 0, naoAgendadas(ativos, previstas, 0), 0, 0, 0);
        }
        return new VisitasDoPainel(
                valor(contagem.getRealizadas()),
                valor(contagem.getPendentes()),
                valor(contagem.getAtrasadas()),
                naoAgendadas(ativos, previstas, valor(contagem.getAgendamentosDeAtivos())),
                valor(contagem.getAusentes()),
                valor(contagem.getCanceladas()),
                valor(contagem.getConfirmadasProximos7Dias()));
    }

    /**
     * Contagens de visitas por estudo. A janela das presenças confirmadas vai de {@code agora} até o fim do 7º dia a
     * partir de hoje, ou seja, até o início (exclusivo) do dia {@code hoje + 8}.
     */
    private Map<UUID, ContagemDoPainel> contagensDeVisitas(Collection<UUID> estudoIds, LocalDateTime agora) {
        LocalDateTime fimDaJanela = agora.toLocalDate().plusDays(8).atStartOfDay();
        return visitasAgendadas.contarParaOPainel(estudoIds, agora, fimDaJanela).stream()
                .collect(Collectors.toMap(ContagemDoPainel::getEstudoId, Function.identity()));
    }

    /** {@code ativos × previstas − agendamentos de ativos}, nunca negativo (RQ-T144-03). */
    static long naoAgendadas(long ativos, long previstas, long agendamentosDeAtivos) {
        return Math.max(0, ativos * previstas - agendamentosDeAtivos);
    }

    private OffsetDateTime geradoEm(LocalDateTime agora) {
        return agora.atZone(clock.getZone()).toOffsetDateTime();
    }

    private static int limiteDe(DadosDoPainel estudo) {
        return estudo.getLimiteParticipantes() == null ? 0 : estudo.getLimiteParticipantes();
    }

    private static long valor(Long numero) {
        return numero == null ? 0 : numero;
    }
}
