package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.SolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Estudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Usuario;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.repository.EstudoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.ParticipacaoRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.SolicitacaoParticipanteRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.UsuarioRepository;
import UEPB.ESWII.ClinicalStudyPB.repository.VisitaAgendadaRepository;
import UEPB.ESWII.ClinicalStudyPB.service.AgendamentoService;
import UEPB.ESWII.ClinicalStudyPB.service.AtendimentoSolicitacaoService;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService;
import UEPB.ESWII.ClinicalStudyPB.service.DesfechoVisitaService.ComandoDesfecho;
import UEPB.ESWII.ClinicalStudyPB.service.EstudoTransicaoService;
import UEPB.ESWII.ClinicalStudyPB.service.FechamentoDeSolicitacoes;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;

/**
 * T130 (RF19, regra 3): testes integrados (sem {@code @Transactional} na classe, com limpeza no {@code @AfterEach})
 * comprovando as consultas JPQL com bloqueio, {@code Propagation.MANDATORY}, limpeza da confirmação no reagendamento
 * direto e por atendimento, rollback atômico e fechamentos automáticos no desfecho e no encerramento do estudo.
 */
@SpringBootTest
class FechamentoDeSolicitacoesTest {

    @Autowired
    private AtendimentoSolicitacaoService atendimentoService;
    @Autowired
    private FechamentoDeSolicitacoes fechamento;
    @Autowired
    private AgendamentoService agendamentoService;
    @Autowired
    private DesfechoVisitaService desfechoService;
    @Autowired
    private EstudoTransicaoService transicaoService;
    @Autowired
    private SolicitacaoParticipanteRepository solicitacoes;
    @Autowired
    private VisitaAgendadaRepository visitas;
    @Autowired
    private ParticipacaoRepository participacoes;
    @Autowired
    private EstudoRepository estudos;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private TransactionTemplate tx;

    private CenarioSolicitacao cenario;
    private UUID pesquisadorId;

    @BeforeEach
    void preparar() {
        cenario = new CenarioSolicitacao(jdbc, clock);
        pesquisadorId = jdbc.queryForObject("SELECT id FROM usuarios WHERE email = 'pesquisador@clinicalstudy.test'",
                UUID.class);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    /** Insere visita prevista com janela centrada em {@code hoje + diasParaCentro} (±tolerância) e agenda a visita. */
    private UUID inserirVisitaComJanelaValida(CenarioSolicitacao.Participacao part, int diasParaCentro, int tolerancia,
            LocalDateTime dataHora) {
        // CenarioSolicitacao fixa data_inclusao = hoje - 10
        int diaPrevisto = 10 + diasParaCentro;
        UUID planejadaId = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, 1)", planejadaId.toString(),
                part.estudoId().toString(), "Retorno T130 " + planejadaId.toString().substring(0, 6), diaPrevisto,
                tolerancia);
        UUID visitaId = UUID.randomUUID();
        Timestamp agora = Timestamp.valueOf(cenario.agora());
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, versao, criado_por_id, criado_em, alterado_por_id, alterado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, 'AGENDADA', 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)", visitaId.toString(), part.id().toString(),
                planejadaId.toString(), Timestamp.valueOf(dataHora), cenario.coordenadorId().toString(), agora,
                cenario.coordenadorId().toString(), agora);
        return visitaId;
    }

    @Test
    @DisplayName("T130 RQ-01/03/04: atender reagenda, limpa confirmação e marca ATENDIDA; erro fora da janela desfaz tudo")
    void atenderAtomicoEReversaoForaDaJanela() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        LocalDate hoje = LocalDate.now(clock);
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0));
        UUID visitaId = inserirVisitaComJanelaValida(part, 5, 3, dataOriginal);
        Timestamp confirmadaEm = Timestamp.valueOf(cenario.agora().minusHours(2));
        jdbc.update("UPDATE visitas_agendadas SET presenca_confirmada_em = ? WHERE id = CAST(? AS UUID)",
                confirmadaEm, visitaId.toString());
        UUID pedidoId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");

        // Tentativa fora da janela (hoje + 20, janela vai até hoje + 8): nada muda
        LocalDateTime foraDaJanela = LocalDateTime.of(hoje.plusDays(20), LocalTime.of(10, 0));
        assertThatThrownBy(() -> atendimentoService.atender(pedidoId, foraDaJanela, cenario.coordenadorId()))
                .isInstanceOfSatisfying(ConflitoRegraException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("DATA_FORA_DA_JANELA"));

        assertThat(solicitacoes.findById(pedidoId).orElseThrow().getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        VisitaAgendada visitaAposFalha = visitas.findById(visitaId).orElseThrow();
        assertThat(visitaAposFalha.getDataHoraAgendada()).isEqualTo(dataOriginal);
        assertThat(visitaAposFalha.presencaConfirmada()).isTrue();

        // Atendimento dentro da janela: reagenda, limpa confirmação e marca ATENDIDA
        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(6), LocalTime.of(14, 0));
        SolicitacaoParticipante atendida = atendimentoService.atender(pedidoId, novaData, cenario.coordenadorId());

        // Montar SolicitacaoResponse fora da transação prova que as associações foram inicializadas
        SolicitacaoResponse dto = SolicitacaoResponse.de(atendida, clock);
        assertThat(dto.situacao()).isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(dto.respondidoPor()).isNotBlank();
        assertThat(dto.dataHoraAtual()).isEqualTo(novaData.atZone(clock.getZone()).toOffsetDateTime());

        VisitaAgendada visitaAposSucesso = visitas.findById(visitaId).orElseThrow();
        assertThat(visitaAposSucesso.getDataHoraAgendada()).isEqualTo(novaData);
        assertThat(visitaAposSucesso.presencaConfirmada()).isFalse();
    }

    @Test
    @DisplayName("T130 RQ-04/05: reagendamento direto (RF12) limpa a confirmação, mas mantém o pedido pendente")
    void reagendamentoDiretoLimpaConfirmacaoEMantemPedidoPendente() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        LocalDate hoje = LocalDate.now(clock);
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0));
        UUID visitaId = inserirVisitaComJanelaValida(part, 5, 3, dataOriginal);
        jdbc.update("UPDATE visitas_agendadas SET presenca_confirmada_em = ? WHERE id = CAST(? AS UUID)",
                Timestamp.valueOf(cenario.agora().minusHours(1)), visitaId.toString());
        UUID pedidoId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");

        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(7), LocalTime.of(11, 0));
        agendamentoService.reagendar(visitaId, novaData, cenario.coordenadorId());

        VisitaAgendada atualizada = visitas.findById(visitaId).orElseThrow();
        assertThat(atualizada.getDataHoraAgendada()).isEqualTo(novaData);
        assertThat(atualizada.presencaConfirmada()).isFalse();
        assertThat(solicitacoes.findById(pedidoId).orElseThrow().getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
    }

    @ParameterizedTest
    @EnumSource(TipoDesfecho.class)
    @DisplayName("T130 RQ-08: desfecho ({0}) recusa automaticamente o pedido pendente com RESPOSTA_DESFECHO")
    void desfechoRecusaPedidoPendente(TipoDesfecho tipo) {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        LocalDateTime dataVisita = LocalDateTime.of(LocalDate.now(clock).minusDays(1), LocalTime.of(9, 0));
        UUID visitaId = inserirVisitaComJanelaValida(part, -1, 3, dataVisita);
        UUID pedidoId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");

        String motivo = tipo == TipoDesfecho.CANCELADA ? "Visita cancelada pelo centro" : null;
        desfechoService.registrar(visitaId, new ComandoDesfecho(tipo, null, motivo, null), cenario.coordenadorId());

        SolicitacaoParticipante fechado = solicitacoes.findById(pedidoId).orElseThrow();
        assertThat(fechado.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(fechado.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO);
        assertThat(fechado.getRespondidoEm()).isNotNull();
    }

    @Test
    @DisplayName("T130 RQ-10 (ajuste 7): encerrar estudo recusa reagendamentos pendentes, mas mantém pedido de retirada pendente")
    void encerrarEstudoRecusaSoReagendamentosPendentes() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part1 = cenario.novaParticipacao(estudoId);
        var part2 = cenario.novaParticipacao(estudoId);
        UUID visita1 = cenario.novaVisita(part1, 5);
        UUID visita2 = cenario.novaVisita(part2, 6);

        UUID reagPendente = cenario.novaSolicitacao(part1, "REAGENDAMENTO", visita1, "PENDENTE");
        UUID reagJaAtendida = cenario.novaSolicitacao(part2, "REAGENDAMENTO", visita2, "ATENDIDA");
        UUID retiradaPendente = cenario.novaSolicitacao(part2, "RETIRADA", null, "PENDENTE");

        transicaoService.avancar(estudoId, StatusEstudo.ENCERRADO, pesquisadorId);

        SolicitacaoParticipante reagFechado = solicitacoes.findById(reagPendente).orElseThrow();
        assertThat(reagFechado.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(reagFechado.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_ESTUDO_ENCERRADO);
        assertThat(reagFechado.getRespondidoEm()).isNotNull();

        assertThat(solicitacoes.findById(reagJaAtendida).orElseThrow().getSituacao())
                .isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(solicitacoes.findById(retiradaPendente).orElseThrow().getSituacao())
                .isEqualTo(SituacaoSolicitacao.PENDENTE);

        // Limpa histórico de transição criado por transicaoService antes do cenario.limpar() apagar o estudo
        jdbc.update("DELETE FROM historico_status_estudo WHERE estudo_id = CAST(? AS UUID)", estudoId.toString());
    }

    @Test
    @DisplayName("T138 RQ-04/06: atenderPedidoDeRetirada exige transação, atende só o pedido de retirada pendente e não toca o reagendamento")
    void atenderPedidoDeRetiradaSoAtendeARetirada() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        UUID visitaId = cenario.novaVisita(part, 5);
        UUID reagId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");
        UUID retiradaId = cenario.novaSolicitacao(part, "RETIRADA", null, "PENDENTE");
        UUID retiradaAntigaId = cenario.novaSolicitacao(part, "RETIRADA", null, "ATENDIDA");

        Participacao participacao = participacoes.findById(part.id()).orElseThrow();
        Usuario autor = usuarios.findById(cenario.coordenadorId()).orElseThrow();
        LocalDateTime agora = cenario.agora();

        assertThatThrownBy(() -> fechamento.atenderPedidoDeRetirada(participacao, autor, agora))
                .isInstanceOf(IllegalTransactionStateException.class);

        Integer atendidos = tx.execute(status -> fechamento.atenderPedidoDeRetirada(participacao, autor, agora));
        assertThat(atendidos).isEqualTo(1);

        SolicitacaoParticipante retirada = solicitacoes.findById(retiradaId).orElseThrow();
        assertThat(retirada.getSituacao()).isEqualTo(SituacaoSolicitacao.ATENDIDA);
        assertThat(retirada.getRespondidoPor().getId()).isEqualTo(autor.getId());
        assertThat(retirada.getRespondidoEm()).isNotNull();
        assertThat(retirada.getResposta()).isNull();
        assertThat(solicitacoes.findById(reagId).orElseThrow().getSituacao()).isEqualTo(SituacaoSolicitacao.PENDENTE);
        assertThat(solicitacoes.findById(retiradaAntigaId).orElseThrow().getSituacao())
                .isEqualTo(SituacaoSolicitacao.ATENDIDA);

        // sem pedido pendente, não faz nada
        Integer semPedido = tx.execute(status -> fechamento.atenderPedidoDeRetirada(participacao, autor, agora));
        assertThat(semPedido).isZero();
    }

    @Test
    @DisplayName("T130 RQ-09/11: FechamentoDeSolicitacoes exige transação ativa (MANDATORY) e fecha reagendamentos da participação")
    void fechamentoExigeTransacaoEFechaDaParticipacao() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        UUID visitaId = cenario.novaVisita(part, 5);
        UUID reagId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");
        UUID retiradaId = cenario.novaSolicitacao(part, "RETIRADA", null, "PENDENTE");

        Participacao participacao = participacoes.findById(part.id()).orElseThrow();
        VisitaAgendada visita = visitas.findById(visitaId).orElseThrow();
        Estudo estudo = estudos.findById(estudoId).orElseThrow();
        Usuario autor = usuarios.findById(cenario.coordenadorId()).orElseThrow();
        LocalDateTime agora = cenario.agora();

        // Sem transação ativa: Propagation.MANDATORY deve lançar IllegalTransactionStateException
        assertThatThrownBy(() -> fechamento.recusarPendentesDaVisita(visita, autor, agora))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> fechamento.recusarReagendamentosDaParticipacao(participacao, autor, agora))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> fechamento.recusarReagendamentosDoEstudo(estudo, autor, agora))
                .isInstanceOf(IllegalTransactionStateException.class);

        // Dentro de uma transação: recusa apenas os reagendamentos da participação, preservando a retirada
        Integer fechados = tx.execute(status -> fechamento.recusarReagendamentosDaParticipacao(participacao, autor,
                agora));
        assertThat(fechados).isEqualTo(1);

        SolicitacaoParticipante reag = solicitacoes.findById(reagId).orElseThrow();
        assertThat(reag.getSituacao()).isEqualTo(SituacaoSolicitacao.RECUSADA);
        assertThat(reag.getResposta()).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_RETIRADA);
        assertThat(solicitacoes.findById(retiradaId).orElseThrow().getSituacao())
                .isEqualTo(SituacaoSolicitacao.PENDENTE);
    }

    @Test
    @DisplayName("T130 RQ-01/06: projeção identificadores funciona para REAGENDAMENTO e RETIRADA (visita nula)")
    void projecaoIdentificadoresParaAmbosOsTipos() {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        var part = cenario.novaParticipacao(estudoId);
        UUID visitaId = cenario.novaVisita(part, 5);
        UUID reagId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");
        UUID retId = cenario.novaSolicitacao(part, "RETIRADA", null, "PENDENTE");

        var idsReag = solicitacoes.identificadores(reagId).orElseThrow();
        assertThat(idsReag.getParticipacaoId()).isEqualTo(part.id());
        assertThat(idsReag.getVisitaAgendadaId()).isEqualTo(visitaId);
        assertThat(idsReag.getTipo()).isEqualTo(TipoSolicitacao.REAGENDAMENTO);

        var idsRet = solicitacoes.identificadores(retId).orElseThrow();
        assertThat(idsRet.getParticipacaoId()).isEqualTo(part.id());
        assertThat(idsRet.getVisitaAgendadaId()).isNull();
        assertThat(idsRet.getTipo()).isEqualTo(TipoSolicitacao.RETIRADA);
    }
}
