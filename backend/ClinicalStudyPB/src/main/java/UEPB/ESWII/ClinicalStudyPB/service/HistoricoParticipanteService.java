package UEPB.ESWII.ClinicalStudyPB.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.ParticipanteDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.PedidoRetiradaDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.ResultadoDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.ResumoDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.RetiradaDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.SolicitacaoDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.HistoricoParticipanteResponse.VisitaDoHistorico;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoNoHistorico;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Candidato;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.ResultadoAtividade;
import UEPB.ESWII.ClinicalStudyPB.domain.model.RetiradaParticipacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaPlanejada;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.ResultadoAtividadeRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.RetiradaParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaPlanejadaRepository;

/**
 * Consulta agregada do histórico de um participante (RF15, regra 5; T96).
 *
 * <p>Junta as <b>visitas previstas</b> do estudo, os <b>agendamentos</b> da participação e os <b>resultados</b> das
 * atividades e devolve uma linha para cada visita prevista, inclusive as ainda não agendadas
 * ({@link SituacaoNoHistorico#NAO_AGENDADA}), ordenadas pelo dia previsto. O resumo é calculado aqui, no servidor.</p>
 *
 * <p><b>Sem N+1:</b> além de carregar a participação (com o candidato), são apenas 4 consultas por requisição,
 * qualquer que seja o número de visitas: previstas do estudo, agendamentos da participação, resultados da
 * participação e solicitações da participação (T133, RQ-T133-03). A junção é em memória, por id da visita prevista
 * e da visita agendada. O pedido de retirada pendente (T140, RQ-T140-05) sai dessas mesmas solicitações: nenhuma
 * consulta a mais.</p>
 *
 * <p><b>Somente leitura:</b> este serviço não grava nada e funciona com o estudo em qualquer estado. A permissão por
 * perfil (pesquisador e coordenador) é do controller.</p>
 */
@Service
@Transactional(readOnly = true)
public class HistoricoParticipanteService {

    private static final Comparator<ResultadoDoHistorico> POR_NOME_DA_ATIVIDADE = Comparator
            .comparing(ResultadoDoHistorico::nome, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(ResultadoDoHistorico::nome);

    private final ParticipacaoRepository participacoes;
    private final VisitaPlanejadaRepository visitasPlanejadas;
    private final VisitaAgendadaRepository visitasAgendadas;
    private final ResultadoAtividadeRepository resultados;
    private final RetiradaParticipacaoRepository retiradas;
    private final SolicitacaoParticipanteRepository solicitacoes;
    private final Clock clock;

    public HistoricoParticipanteService(ParticipacaoRepository participacoes,
            VisitaPlanejadaRepository visitasPlanejadas, VisitaAgendadaRepository visitasAgendadas,
            ResultadoAtividadeRepository resultados, RetiradaParticipacaoRepository retiradas,
            SolicitacaoParticipanteRepository solicitacoes, Clock clock) {
        this.participacoes = participacoes;
        this.visitasPlanejadas = visitasPlanejadas;
        this.visitasAgendadas = visitasAgendadas;
        this.resultados = resultados;
        this.retiradas = retiradas;
        this.solicitacoes = solicitacoes;
        this.clock = clock;
    }

    /**
     * Histórico completo da participação.
     *
     * @throws RecursoNaoEncontradoException se a participação não existe (404)
     */
    public HistoricoParticipanteResponse historico(UUID participacaoId) {
        Participacao participacao = participacoes.buscarComCandidato(participacaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Participação não encontrada."));
        UUID estudoId = participacao.getEstudo().getId();

        // As 4 consultas do histórico (RQ-T96-01 + RQ-T133-03); a junção é em memória, sem consulta por visita.
        List<VisitaPlanejada> previstas = visitasPlanejadas.findByEstudoIdOrderByDiaPrevistoAscOrdemAsc(estudoId);
        Map<UUID, VisitaAgendada> agendamentoPorVisita = new HashMap<>();
        for (VisitaAgendada agendada : visitasAgendadas.listarComVisitaPlanejada(participacaoId)) {
            agendamentoPorVisita.put(agendada.getVisitaPlanejada().getId(), agendada);
        }
        Map<UUID, List<ResultadoDoHistorico>> resultadoPorAgendamento = new HashMap<>();
        for (ResultadoAtividade resultado : resultados.listarDaParticipacaoComAtividade(participacaoId)) {
            resultadoPorAgendamento.computeIfAbsent(resultado.getVisitaAgendada().getId(), id -> new ArrayList<>())
                    .add(paraResultado(resultado));
        }
        List<SolicitacaoParticipante> solicitacoesDaParticipacao = solicitacoes
                .listarDaParticipacaoEmOrdemCronologica(participacaoId);
        Map<UUID, List<SolicitacaoDoHistorico>> solicitacoesPorAgendamento = new HashMap<>();
        for (SolicitacaoParticipante solicitacao : solicitacoesDaParticipacao) {
            if (solicitacao.getVisitaAgendada() != null) {
                solicitacoesPorAgendamento
                        .computeIfAbsent(solicitacao.getVisitaAgendada().getId(), id -> new ArrayList<>())
                        .add(paraSolicitacao(solicitacao));
            }
        }

        List<VisitaDoHistorico> visitas = previstas.stream()
                .map(prevista -> paraVisita(prevista, participacao, agendamentoPorVisita.get(prevista.getId()),
                        resultadoPorAgendamento, solicitacoesPorAgendamento))
                .toList();

        // T104 (RQ-T104-09): só consulta a tabela de retiradas quando a participação já está retirada, mantendo o
        // histórico de participantes ativos em no máximo 5 consultas (sem N+1).
        RetiradaDoHistorico retirada = participacao.estaRetirada()
                ? retiradas.findByParticipacaoId(participacaoId).map(HistoricoParticipanteService::paraRetirada)
                        .orElse(null)
                : null;
        PedidoRetiradaDoHistorico pedidoRetirada = pedidoDeRetiradaPendente(solicitacoesDaParticipacao);
        return new HistoricoParticipanteResponse(paraParticipante(participacao, retirada, pedidoRetirada),
                ResumoDoHistorico.de(visitas), visitas);
    }

    private static ParticipanteDoHistorico paraParticipante(Participacao participacao, RetiradaDoHistorico retirada,
            PedidoRetiradaDoHistorico pedidoRetirada) {
        Candidato candidato = participacao.getCandidato();
        return new ParticipanteDoHistorico(participacao.getId(), candidato.getId(), candidato.getCodigo(),
                candidato.getNomeFicticio(), participacao.getDataInclusao(), participacao.getSituacao(), retirada,
                pedidoRetirada);
    }

    /** O pedido de retirada {@code PENDENTE} da participação (há no máximo um, regra 4), ou nulo. */
    private PedidoRetiradaDoHistorico pedidoDeRetiradaPendente(List<SolicitacaoParticipante> solicitacoesDaParticipacao) {
        return solicitacoesDaParticipacao.stream()
                .filter(s -> s.getTipo() == TipoSolicitacao.RETIRADA && s.getSituacao() == SituacaoSolicitacao.PENDENTE)
                .findFirst()
                .map(s -> new PedidoRetiradaDoHistorico(s.getId(), s.getMotivo(), comFuso(s.getCriadoEm())))
                .orElse(null);
    }

    private static RetiradaDoHistorico paraRetirada(RetiradaParticipacao retirada) {
        return new RetiradaDoHistorico(retirada.getDataRetirada(), retirada.getMotivo(), retirada.getSolicitante());
    }

    private VisitaDoHistorico paraVisita(VisitaPlanejada prevista, Participacao participacao,
            VisitaAgendada agendada, Map<UUID, List<ResultadoDoHistorico>> resultadoPorAgendamento,
            Map<UUID, List<SolicitacaoDoHistorico>> solicitacoesPorAgendamento) {
        var dataSugerida = participacao.getDataInclusao().plusDays(prevista.getDiaPrevisto());
        if (agendada == null) {
            return new VisitaDoHistorico(prevista.getId(), prevista.getNome(), prevista.getOrdem(),
                    prevista.getDiaPrevisto(), prevista.getTolerancia(), dataSugerida,
                    SituacaoNoHistorico.NAO_AGENDADA, null, null, null, null, null, List.of(), null, List.of());
        }
        List<ResultadoDoHistorico> doAgendamento = new ArrayList<>(
                resultadoPorAgendamento.getOrDefault(agendada.getId(), List.of()));
        doAgendamento.sort(POR_NOME_DA_ATIVIDADE);
        List<SolicitacaoDoHistorico> pedidosDaVisita = solicitacoesPorAgendamento.getOrDefault(agendada.getId(),
                List.of());
        return new VisitaDoHistorico(prevista.getId(), prevista.getNome(), prevista.getOrdem(),
                prevista.getDiaPrevisto(), prevista.getTolerancia(), dataSugerida,
                SituacaoNoHistorico.de(agendada.getSituacao()), agendada.getId(),
                comFuso(agendada.getDataHoraAgendada()), comFuso(agendada.getDataHoraRealizada()),
                agendada.getMotivo(), agendada.getObservacao(), List.copyOf(doAgendamento),
                comFuso(agendada.getPresencaConfirmadaEm()), List.copyOf(pedidosDaVisita));
    }

    private SolicitacaoDoHistorico paraSolicitacao(SolicitacaoParticipante solicitacao) {
        return new SolicitacaoDoHistorico(solicitacao.getId(), solicitacao.getTipo(), solicitacao.getSituacao(),
                solicitacao.getMotivo(), solicitacao.getResposta(), comFuso(solicitacao.getCriadoEm()),
                comFuso(solicitacao.getRespondidoEm()));
    }

    private static ResultadoDoHistorico paraResultado(ResultadoAtividade resultado) {
        return new ResultadoDoHistorico(resultado.getAcao().getId(), resultado.getAcao().getNome(),
                resultado.getValor(), resultado.getUnidade(), resultado.getObservacao());
    }

    /** Data e hora locais do banco viram data e hora com o fuso do centro de pesquisa (ISO 8601 na resposta). */
    private OffsetDateTime comFuso(LocalDateTime dataHora) {
        return dataHora == null ? null : dataHora.atZone(clock.getZone()).toOffsetDateTime();
    }
}
