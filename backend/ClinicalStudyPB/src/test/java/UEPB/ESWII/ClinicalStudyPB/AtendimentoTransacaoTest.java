package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import UEPB.ESWII.ClinicalStudyPB.service.FechamentoDeSolicitacoes;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T134 (RF19, RQ-T134-04 a 06): testes de transação real (reversão quando o reagendamento falha) e de concorrência
 * (atender × recusar, múltiplos atendimentos simultâneos e atender × registrar desfecho) sobre o banco de verdade.
 *
 * <p>Não usa {@code @Transactional}: cada requisição HTTP roda em transação própria para que o rollback e os
 * bloqueios pessimistas ({@code participação → visita agendada → solicitação}) atuem de verdade, tanto em H2 quanto
 * no PostgreSQL do CI. Todos os registros criados são removidos no {@code @AfterEach} por
 * {@link CenarioSolicitacao#limpar()}.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class AtendimentoTransacaoTest {

    private record RespostaHttp(int status, String corpo) {
    }

    private record CenarioVisitaEPedido(UUID visitaId, UUID pedidoId, LocalDateTime dataOriginal,
            LocalDateTime confirmadaEm) {
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;

    private CenarioSolicitacao cenario;
    private String coordenador;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        coordenador = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    /**
     * Cria estudo em execução, participação (data_inclusao = hoje - 10), visita agendada com confirmação de presença
     * e um pedido pendente de reagendamento vinculado a ela.
     */
    private CenarioVisitaEPedido criarVisitaConfirmadaComPedido(int diaPrevisto, int tolerancia,
            LocalDateTime dataAgendada) {
        UUID estudoId = cenario.novoEstudo("EXECUCAO");
        Participacao part = cenario.novaParticipacao(estudoId);
        UUID planejadaId = UUID.randomUUID();
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'Retorno Transacao', ?, ?, 1)",
                planejadaId.toString(), estudoId.toString(), diaPrevisto, tolerancia);

        UUID visitaId = UUID.randomUUID();
        LocalDateTime agora = cenario.agora().withNano(0);
        LocalDateTime confirmadaEm = agora.minusHours(3);
        jdbc.update("INSERT INTO visitas_agendadas (id, participacao_id, visita_planejada_id, data_hora_agendada, "
                + "situacao, presenca_confirmada_em, versao, criado_por_id, criado_em, alterado_por_id, alterado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), ?, 'AGENDADA', ?, 0, "
                + "CAST(? AS UUID), ?, CAST(? AS UUID), ?)",
                visitaId.toString(), part.id().toString(), planejadaId.toString(),
                Timestamp.valueOf(dataAgendada), Timestamp.valueOf(confirmadaEm),
                cenario.coordenadorId().toString(), Timestamp.valueOf(agora),
                cenario.coordenadorId().toString(), Timestamp.valueOf(agora));

        UUID pedidoId = cenario.novaSolicitacao(part, "REAGENDAMENTO", visitaId, "PENDENTE");
        return new CenarioVisitaEPedido(visitaId, pedidoId, dataAgendada, confirmadaEm);
    }

    private RespostaHttp postJson(String url, String corpo) throws Exception {
        var resposta = mvc.perform(post(url)
                        .header("Authorization", coordenador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andReturn().getResponse();
        return new RespostaHttp(resposta.getStatus(), resposta.getContentAsString());
    }

    private List<RespostaHttp> dispararJuntas(List<Callable<RespostaHttp>> tarefas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tarefas.size());
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<RespostaHttp>> futuros = new ArrayList<>();
        try {
            for (Callable<RespostaHttp> tarefa : tarefas) {
                futuros.add(pool.submit(() -> {
                    largada.await();
                    return tarefa.call();
                }));
            }
            largada.countDown();
            List<RespostaHttp> respostas = new ArrayList<>();
            for (Future<RespostaHttp> futuro : futuros) {
                respostas.add(futuro.get(60, TimeUnit.SECONDS));
            }
            return respostas;
        } finally {
            pool.shutdownNow();
        }
    }

    private Map<String, Object> linhaDaSolicitacao(UUID pedidoId) {
        return jdbc.queryForMap("SELECT * FROM solicitacoes_participante WHERE id = CAST(? AS UUID)",
                pedidoId.toString());
    }

    private static LocalDateTime comoDataHora(Object valor) {
        if (valor == null) {
            return null;
        }
        return ((Timestamp) valor).toLocalDateTime();
    }

    // ---- RQ-T134-04: atomicidade e reversão ----

    @Test
    @DisplayName("RQ-T134-04: quando o reagendamento falha (fora da janela ou no passado), o pedido segue PENDENTE e a visita mantém data e confirmação")
    void reagendamentoInvalidoReverteTransacaoInteira() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        // data_inclusao = hoje - 10; diaPrevisto = 15, tolerancia = 3 => janela hoje + 2 a hoje + 8
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 30));
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(15, 3, dataOriginal);

        // Falha 409: fora da janela
        RespostaHttp foraDaJanela = postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                "{\"dataHora\":\"" + hoje.plusDays(20) + "T10:00\"}");
        assertThat(foraDaJanela.status()).isEqualTo(409);
        assertThat(foraDaJanela.corpo()).contains("DATA_FORA_DA_JANELA");

        // Falha 400: data no passado
        RespostaHttp passado = postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                "{\"dataHora\":\"" + hoje.minusDays(1) + "T10:00\"}");
        assertThat(passado.status()).isEqualTo(400);
        assertThat(passado.corpo()).contains("DATA_NO_PASSADO");

        // Banco intacto: pedido continua PENDENTE, visita mantém data original, confirmação e versão 0
        Map<String, Object> pedido = linhaDaSolicitacao(dados.pedidoId());
        assertThat(pedido.get("situacao")).isEqualTo("PENDENTE");
        assertThat(pedido.get("respondido_por_id")).isNull();
        assertThat(pedido.get("respondido_em")).isNull();

        Map<String, Object> visita = cenario.linhaDaVisita(dados.visitaId());
        assertThat(visita.get("situacao")).isEqualTo("AGENDADA");
        assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(dataOriginal);
        assertThat(comoDataHora(visita.get("presenca_confirmada_em"))).isEqualTo(dados.confirmadaEm());
        assertThat(((Number) visita.get("versao")).longValue()).isZero();
    }

    @Test
    @DisplayName("RQ-T134-04: atendimento válido persiste ATENDIDA, nova data e limpeza da confirmação na mesma transação")
    void atendimentoValidoComitaTudoAtomicamente() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 30));
        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(6), LocalTime.of(14, 0));
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(15, 3, dataOriginal);

        mvc.perform(post("/api/solicitacoes/{id}/atendimento", dados.pedidoId())
                        .header("Authorization", coordenador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dataHora\":\"" + hoje.plusDays(6) + "T14:00\"}"))
                .andExpect(status().isOk());

        Map<String, Object> pedido = linhaDaSolicitacao(dados.pedidoId());
        assertThat(pedido.get("situacao")).isEqualTo("ATENDIDA");
        assertThat(pedido.get("respondido_por_id")).isNotNull();
        assertThat(pedido.get("respondido_em")).isNotNull();

        Map<String, Object> visita = cenario.linhaDaVisita(dados.visitaId());
        assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(novaData);
        assertThat(visita.get("presenca_confirmada_em")).isNull();
    }

    // ---- RQ-T134-05: concorrência ----

    @Test
    @DisplayName("RQ-T134-05: atender e recusar o mesmo pedido ao mesmo tempo dá um 200 e um 409, sem estado misto")
    void atenderERecusarMesmoPedidoSimultaneamente() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0));
        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(6), LocalTime.of(15, 0));
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(15, 3, dataOriginal);

        List<RespostaHttp> respostas = dispararJuntas(List.of(
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(6) + "T15:00\"}"),
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/recusa",
                        "{\"resposta\":\"Sem disponibilidade nesta data\"}")));

        RespostaHttp respostaAtender = respostas.get(0);
        RespostaHttp respostaRecusar = respostas.get(1);

        assertThat(respostas).extracting(RespostaHttp::status).containsExactlyInAnyOrder(200, 409);
        assertThat(respostas).filteredOn(r -> r.status() == 409)
                .singleElement()
                .satisfies(r -> assertThat(r.corpo()).contains("SOLICITACAO_JA_RESPONDIDA"));

        Map<String, Object> pedido = linhaDaSolicitacao(dados.pedidoId());
        Map<String, Object> visita = cenario.linhaDaVisita(dados.visitaId());

        if (respostaAtender.status() == 200) {
            assertThat(respostaRecusar.status()).isEqualTo(409);
            assertThat(pedido.get("situacao")).isEqualTo("ATENDIDA");
            assertThat(pedido.get("resposta")).isNull();
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(novaData);
            assertThat(visita.get("presenca_confirmada_em")).isNull();
        } else {
            assertThat(respostaRecusar.status()).isEqualTo(200);
            assertThat(pedido.get("situacao")).isEqualTo("RECUSADA");
            assertThat(pedido.get("resposta")).isEqualTo("Sem disponibilidade nesta data");
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(dataOriginal);
            assertThat(comoDataHora(visita.get("presenca_confirmada_em"))).isEqualTo(dados.confirmadaEm());
        }
    }

    @Test
    @DisplayName("RQ-T134-05: quatro atendimentos simultâneos do mesmo pedido resultam em exatamente um 200 e três 409")
    void variosAtendimentosSimultaneosDoMesmoPedido() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(15, 3,
                LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0)));

        List<Callable<RespostaHttp>> tarefas = List.of(
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(5) + "T10:00\"}"),
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(6) + "T11:00\"}"),
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(7) + "T14:00\"}"),
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(8) + "T16:00\"}"));

        List<RespostaHttp> respostas = dispararJuntas(tarefas);

        assertThat(respostas).filteredOn(r -> r.status() == 200).hasSize(1);
        assertThat(respostas).filteredOn(r -> r.status() == 409)
                .hasSize(3)
                .allSatisfy(r -> assertThat(r.corpo()).contains("SOLICITACAO_JA_RESPONDIDA"));
        assertThat(linhaDaSolicitacao(dados.pedidoId()).get("situacao")).isEqualTo("ATENDIDA");
        assertThat(cenario.linhaDaVisita(dados.visitaId()).get("presenca_confirmada_em")).isNull();
    }

    @Test
    @DisplayName("RQ-T134-05: atender contra desfecho REALIZADA ao mesmo tempo não gera 500 nem estado misto")
    void atenderContraDesfechoRealizadaSimultaneamente() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        // data_inclusao = hoje - 10; diaPrevisto = 10, tolerancia = 5 => janela hoje - 5 a hoje + 5.
        // Visita agendada para hoje permite REALIZADA agora e reagendamento para hoje + 3.
        LocalDateTime dataOriginal = LocalDateTime.of(hoje, LocalTime.of(8, 0));
        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(3), LocalTime.of(10, 30));
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(10, 5, dataOriginal);

        List<RespostaHttp> respostas = dispararJuntas(List.of(
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(3) + "T10:30\"}"),
                () -> postJson("/api/visitas-agendadas/" + dados.visitaId() + "/desfecho",
                        "{\"tipo\":\"REALIZADA\",\"observacao\":\"Compareceu\"}")));

        RespostaHttp respostaAtender = respostas.get(0);
        RespostaHttp respostaDesfecho = respostas.get(1);

        assertThat(respostas).noneMatch(r -> r.status() >= 500);
        assertThat(respostas).extracting(RespostaHttp::status).containsExactlyInAnyOrder(200, 409);

        Map<String, Object> pedido = linhaDaSolicitacao(dados.pedidoId());
        Map<String, Object> visita = cenario.linhaDaVisita(dados.visitaId());

        if (respostaAtender.status() == 200) {
            // Atendimento venceu primeiro: reagendou para o futuro, então REALIZADA recebe 409 VISITA_AINDA_NAO_OCORREU
            assertThat(respostaDesfecho.status()).isEqualTo(409);
            assertThat(respostaDesfecho.corpo()).contains("VISITA_AINDA_NAO_OCORREU");
            assertThat(pedido.get("situacao")).isEqualTo("ATENDIDA");
            assertThat(visita.get("situacao")).isEqualTo("AGENDADA");
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(novaData);
            assertThat(visita.get("presenca_confirmada_em")).isNull();
        } else {
            // Desfecho venceu primeiro: marcou REALIZADA e recusou o pedido automaticamente
            assertThat(respostaDesfecho.status()).isEqualTo(200);
            assertThat(respostaAtender.status()).isEqualTo(409);
            assertThat(respostaAtender.corpo()).contains("SOLICITACAO_JA_RESPONDIDA");
            assertThat(visita.get("situacao")).isEqualTo("REALIZADA");
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(dataOriginal);
            assertThat(pedido.get("situacao")).isEqualTo("RECUSADA");
            assertThat(pedido.get("resposta")).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO);
        }
    }

    @Test
    @DisplayName("RQ-T134-05: atender contra desfecho CANCELADA ao mesmo tempo não gera 500 nem sobrescreve pedido já atendido")
    void atenderContraDesfechoCanceladaSimultaneamente() throws Exception {
        LocalDate hoje = LocalDate.now(clock);
        LocalDateTime dataOriginal = LocalDateTime.of(hoje.plusDays(4), LocalTime.of(9, 0));
        LocalDateTime novaData = LocalDateTime.of(hoje.plusDays(6), LocalTime.of(14, 0));
        CenarioVisitaEPedido dados = criarVisitaConfirmadaComPedido(15, 3, dataOriginal);

        List<RespostaHttp> respostas = dispararJuntas(List.of(
                () -> postJson("/api/solicitacoes/" + dados.pedidoId() + "/atendimento",
                        "{\"dataHora\":\"" + hoje.plusDays(6) + "T14:00\"}"),
                () -> postJson("/api/visitas-agendadas/" + dados.visitaId() + "/desfecho",
                        "{\"tipo\":\"CANCELADA\",\"motivo\":\"Cancelamento concorrente\"}")));

        RespostaHttp respostaAtender = respostas.get(0);
        RespostaHttp respostaCancelar = respostas.get(1);

        assertThat(respostas).noneMatch(r -> r.status() >= 500);
        assertThat(respostaCancelar.status()).isEqualTo(200);
        assertThat(respostaAtender.status()).isIn(200, 409);

        Map<String, Object> pedido = linhaDaSolicitacao(dados.pedidoId());
        Map<String, Object> visita = cenario.linhaDaVisita(dados.visitaId());
        assertThat(visita.get("situacao")).isEqualTo("CANCELADA");

        if (respostaAtender.status() == 200) {
            // Atendimento rodou primeiro e cancelamento em seguida: pedido permanece ATENDIDA com nova data
            assertThat(pedido.get("situacao")).isEqualTo("ATENDIDA");
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(novaData);
            assertThat(visita.get("presenca_confirmada_em")).isNull();
        } else {
            // Cancelamento rodou primeiro e recusou o pedido automaticamente; atendimento recebeu 409
            assertThat(respostaAtender.corpo()).contains("SOLICITACAO_JA_RESPONDIDA");
            assertThat(pedido.get("situacao")).isEqualTo("RECUSADA");
            assertThat(pedido.get("resposta")).isEqualTo(FechamentoDeSolicitacoes.RESPOSTA_DESFECHO);
            assertThat(comoDataHora(visita.get("data_hora_agendada"))).isEqualTo(dataOriginal);
        }
    }
}
