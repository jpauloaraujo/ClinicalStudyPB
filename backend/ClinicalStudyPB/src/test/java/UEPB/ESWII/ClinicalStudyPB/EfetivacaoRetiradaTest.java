package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.service.FechamentoDeSolicitacoes;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T138 (RF20, regra 5; RQ-T138-01 a 09): a efetivação da retirada pelo coordenador em {@code POST
 * /api/solicitacoes/{solicitacaoId}/retirada} e o fechamento dos pedidos também na retirada direta do RF16, com banco
 * e tokens reais.
 *
 * <p>Sem {@code @Transactional}: cada requisição roda em transação própria, para o rollback e os bloqueios atuarem
 * de verdade. O {@link CenarioSolicitacao} remove o que criou a cada teste.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class EfetivacaoRetiradaTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private TransactionTemplate tx;

    @MockitoSpyBean
    private FechamentoDeSolicitacoes fechamento;

    private CenarioSolicitacao cenario;
    private CenarioSolicitacao.Participacao participacao;
    private UUID estudo;
    private UUID visita;
    private UUID pedidoRetirada;
    private UUID pedidoReagendamento;
    private String coordenador;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudo = cenario.novoEstudo("EXECUCAO");
        participacao = cenario.novaParticipacao(estudo);
        visita = cenario.novaVisita(participacao, 3);
        pedidoReagendamento = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");
        pedidoRetirada = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
        coordenador = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
    }

    @AfterEach
    void limpar() {
        reset(fechamento);
        cenario.limpar();
    }

    // ---- utilitários ----

    private static String corpo(String motivo, LocalDate data) {
        return "{\"motivo\":\"" + motivo + "\",\"dataRetirada\":\"" + data + "\"}";
    }

    private LocalDate hoje() {
        return LocalDate.now(clock);
    }

    private ResultActions efetivar(UUID solicitacaoId, String token, String json) throws Exception {
        return enviar(mvc, "POST", "/api/solicitacoes/" + solicitacaoId + "/retirada", token, json);
    }

    private ResultActions efetivar(String json) throws Exception {
        return efetivar(pedidoRetirada, coordenador, json);
    }

    private Map<String, Object> solicitacao(UUID id) {
        return jdbc.queryForMap("SELECT situacao, resposta, respondido_em, respondido_por_id "
                + "FROM solicitacoes_participante WHERE id = CAST(? AS UUID)", id.toString());
    }

    private String situacaoDaParticipacao() {
        return jdbc.queryForObject("SELECT situacao FROM participacoes WHERE id = CAST(? AS UUID)", String.class,
                participacao.id().toString());
    }

    private String situacaoDaVisita() {
        return (String) cenario.linhaDaVisita(visita).get("situacao");
    }

    private int retiradasRegistradas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM retiradas_participacao WHERE participacao_id = CAST(? AS UUID)",
                Integer.class, participacao.id().toString());
    }

    private void nadaFoiGravado() {
        assertThat(solicitacao(pedidoRetirada).get("situacao")).isEqualTo("PENDENTE");
        assertThat(solicitacao(pedidoReagendamento).get("situacao")).isEqualTo("PENDENTE");
        assertThat(situacaoDaParticipacao()).isEqualTo("ATIVO");
        assertThat(situacaoDaVisita()).isEqualTo("AGENDADA");
        assertThat(retiradasRegistradas()).isZero();
    }

    // ---- RQ-01, 02, 04, 05, 08: efetivação completa ----

    @Test
    @DisplayName("T138 RQ-01/04/05/08: efetiva em uma transação: pedido ATENDIDA, RETIRADO, visita cancelada e reagendamento recusado")
    void efetivacaoCompleta() throws Exception {
        UUID coordenadorId = cenario.coordenadorId();

        efetivar(corpo("  Mudança de cidade  ", hoje()))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Location", org.hamcrest.Matchers.endsWith(
                                "/api/participacoes/" + participacao.id() + "/retirada")))
                .andExpect(jsonPath("$.participacaoId").value(participacao.id().toString()))
                .andExpect(jsonPath("$.motivo").value("Mudança de cidade"))
                .andExpect(jsonPath("$.solicitante").value("PARTICIPANTE"))
                .andExpect(jsonPath("$.dataRetirada").value(hoje().toString()))
                .andExpect(jsonPath("$.visitasCanceladas").value(1));

        Map<String, Object> retirada = solicitacao(pedidoRetirada);
        assertThat(retirada.get("situacao")).isEqualTo("ATENDIDA");
        assertThat(retirada.get("resposta")).isNull();
        assertThat(retirada.get("respondido_em")).isNotNull();
        assertThat(retirada.get("respondido_por_id").toString()).isEqualTo(coordenadorId.toString());

        Map<String, Object> reagendamento = solicitacao(pedidoReagendamento);
        assertThat(reagendamento.get("situacao")).isEqualTo("RECUSADA");
        assertThat(reagendamento.get("resposta")).isEqualTo("participante retirado");
        assertThat(reagendamento.get("respondido_por_id").toString()).isEqualTo(coordenadorId.toString());

        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        Map<String, Object> linhaDaVisita = cenario.linhaDaVisita(visita);
        assertThat(linhaDaVisita.get("situacao")).isEqualTo("CANCELADA");
        assertThat(linhaDaVisita.get("motivo")).isEqualTo("retirada do estudo");
        assertThat(jdbc.queryForObject("SELECT solicitante FROM retiradas_participacao WHERE participacao_id = "
                + "CAST(? AS UUID)", String.class, participacao.id().toString())).isEqualTo("PARTICIPANTE");
    }

    @Test
    @DisplayName("T138 RQ-02: o solicitante do corpo é ignorado: a retirada é sempre PARTICIPANTE")
    void solicitanteDoCorpoEhIgnorado() throws Exception {
        efetivar("{\"motivo\":\"Mudança de cidade\",\"dataRetirada\":\"" + hoje() + "\",\"solicitante\":\"COORDENACAO\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.solicitante").value("PARTICIPANTE"));

        assertThat(jdbc.queryForObject("SELECT solicitante FROM retiradas_participacao WHERE participacao_id = "
                + "CAST(? AS UUID)", String.class, participacao.id().toString())).isEqualTo("PARTICIPANTE");
    }

    @Test
    @DisplayName("T138 RQ-05: a vaga continua ocupada e as visitas já finalizadas ficam como estavam")
    void visitasFinalizadasEVagaIntactas() throws Exception {
        UUID realizada = cenario.novaVisita(participacao, hoje().minusDays(2).atTime(9, 0), "REALIZADA");

        efetivar(corpo("Mudança de cidade", hoje())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.visitasCanceladas").value(1));

        assertThat(cenario.linhaDaVisita(realizada).get("situacao")).isEqualTo("REALIZADA");
        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
    }

    // ---- RQ-04 e 06: retirada direta (RF16) com pedido ----

    @ParameterizedTest(name = "T138 RQ-04/06: a retirada direta do RF16, pelo solicitante {0}, atende o pedido de retirada e recusa o reagendamento")
    @ValueSource(strings = {"PARTICIPANTE", "PESQUISADOR", "COORDENACAO"})
    void retiradaDiretaFechaOsPedidos(String solicitante) throws Exception {
        enviar(mvc, "POST", "/api/participacoes/" + participacao.id() + "/retirada", coordenador,
                "{\"motivo\":\"Mudança de cidade\",\"solicitante\":\"" + solicitante + "\",\"dataRetirada\":\""
                        + hoje() + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.solicitante").value(solicitante));

        assertThat(solicitacao(pedidoRetirada).get("situacao")).isEqualTo("ATENDIDA");
        assertThat(solicitacao(pedidoReagendamento).get("situacao")).isEqualTo("RECUSADA");
        assertThat(solicitacao(pedidoReagendamento).get("resposta")).isEqualTo("participante retirado");
        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        assertThat(situacaoDaVisita()).isEqualTo("CANCELADA");
    }

    @Test
    @DisplayName("T138 critério de aceite: a retirada direta sem nenhum pedido continua funcionando (RF16)")
    void retiradaDiretaSemPedido() throws Exception {
        jdbc.update("DELETE FROM solicitacoes_participante WHERE participacao_id = CAST(? AS UUID)",
                participacao.id().toString());

        enviar(mvc, "POST", "/api/participacoes/" + participacao.id() + "/retirada", coordenador,
                "{\"motivo\":\"Mudança de cidade\",\"solicitante\":\"COORDENACAO\",\"dataRetirada\":\"" + hoje() + "\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.visitasCanceladas").value(1));

        assertThat(situacaoDaParticipacao()).isEqualTo("RETIRADO");
        assertThat(cenario.contarSolicitacoesDaParticipacao(participacao.id())).isZero();
    }

    @Test
    @DisplayName("T138 RQ-04: só fecha os pedidos da participação que saiu, não os de outra")
    void naoFechaPedidosDeOutraParticipacao() throws Exception {
        CenarioSolicitacao.Participacao outra = cenario.novaParticipacao(estudo);
        UUID visitaDaOutra = cenario.novaVisita(outra, 4);
        UUID reagendamentoDaOutra = cenario.novaSolicitacao(outra, "REAGENDAMENTO", visitaDaOutra, "PENDENTE");
        UUID retiradaDaOutra = cenario.novaSolicitacao(outra, "RETIRADA", null, "PENDENTE");

        efetivar(corpo("Mudança de cidade", hoje())).andExpect(status().isCreated());

        assertThat(solicitacao(reagendamentoDaOutra).get("situacao")).isEqualTo("PENDENTE");
        assertThat(solicitacao(retiradaDaOutra).get("situacao")).isEqualTo("PENDENTE");
        assertThat(cenario.linhaDaVisita(visitaDaOutra).get("situacao")).isEqualTo("AGENDADA");
    }

    // ---- RQ-03: validações do corpo (RF16) ----

    @Test
    @DisplayName("T138 RQ-03: dataRetirada ausente responde 400 VALIDACAO_CAMPOS e não grava nada")
    void dataAusente() throws Exception {
        FormatoDeErro.conferir(efetivar("{\"motivo\":\"Mudança de cidade\"}"), 400, "VALIDACAO_CAMPOS");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-03: motivo acima de 500 caracteres responde 400 VALIDACAO_CAMPOS")
    void motivoLongoDemais() throws Exception {
        FormatoDeErro.conferir(efetivar(corpo("m".repeat(501), hoje())), 400, "VALIDACAO_CAMPOS");
        nadaFoiGravado();
    }

    @ParameterizedTest(name = "T138 RQ-03: motivo \"{0}\" responde 400 MOTIVO_OBRIGATORIO e não grava nada")
    @ValueSource(strings = {"", "    ", "abcd", "  abcd  "})
    void motivoCurtoOuEmBranco(String motivo) throws Exception {
        FormatoDeErro.conferir(efetivar(corpo(motivo, hoje())), 400, "MOTIVO_OBRIGATORIO");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-03: motivo ausente responde 400 MOTIVO_OBRIGATORIO (não há valor padrão no servidor)")
    void motivoAusente() throws Exception {
        FormatoDeErro.conferir(efetivar("{\"dataRetirada\":\"" + hoje() + "\"}"), 400, "MOTIVO_OBRIGATORIO");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-03: data no futuro responde 400 DATA_RETIRADA_FUTURA e não grava nada")
    void dataFutura() throws Exception {
        FormatoDeErro.conferir(efetivar(corpo("Mudança de cidade", hoje().plusDays(1))), 400, "DATA_RETIRADA_FUTURA");
        nadaFoiGravado();
    }

    @ParameterizedTest(name = "T138: corpo \"{0}\" responde 400 CORPO_INVALIDO")
    @ValueSource(strings = {"{", "[]", "{\"motivo\":\"Mudança\",\"dataRetirada\":\"ontem\"}"})
    void corpoMalformado(String json) throws Exception {
        FormatoDeErro.conferir(efetivar(json), 400, "CORPO_INVALIDO");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138: sem corpo, responde 400 CORPO_INVALIDO")
    void semCorpo() throws Exception {
        FormatoDeErro.conferir(efetivar(null), 400, "CORPO_INVALIDO");
        nadaFoiGravado();
    }

    // ---- RQ-01 e 07: regras de negócio (409) e 404 ----

    @Test
    @DisplayName("T138 RQ-01: solicitação inexistente responde 404 RECURSO_NAO_ENCONTRADO")
    void inexistente() throws Exception {
        FormatoDeErro.conferir(efetivar(UUID.randomUUID(), coordenador, corpo("Mudança de cidade", hoje())), 404,
                "RECURSO_NAO_ENCONTRADO");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-01: pedido de reagendamento não pode ser efetivado como retirada (409 TIPO_DE_SOLICITACAO_INCOMPATIVEL)")
    void reagendamentoNaoSeEfetiva() throws Exception {
        FormatoDeErro.conferir(efetivar(pedidoReagendamento, coordenador, corpo("Mudança de cidade", hoje())), 409,
                "TIPO_DE_SOLICITACAO_INCOMPATIVEL");
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-01: pedido já atendido responde 409 SOLICITACAO_JA_RESPONDIDA, e a segunda efetivação não repete nada")
    void jaRespondido() throws Exception {
        efetivar(corpo("Mudança de cidade", hoje())).andExpect(status().isCreated());

        FormatoDeErro.conferir(efetivar(corpo("Mudança de cidade", hoje())), 409, "SOLICITACAO_JA_RESPONDIDA");
        assertThat(retiradasRegistradas()).isEqualTo(1);
    }

    @Test
    @DisplayName("T138 RQ-01: pedido que a retirada direta já atendeu responde 409 SOLICITACAO_JA_RESPONDIDA")
    void jaAtendidoPelaRetiradaDireta() throws Exception {
        enviar(mvc, "POST", "/api/participacoes/" + participacao.id() + "/retirada", coordenador,
                "{\"motivo\":\"Mudança de cidade\",\"solicitante\":\"COORDENACAO\",\"dataRetirada\":\"" + hoje() + "\"}")
                .andExpect(status().isCreated());

        FormatoDeErro.conferir(efetivar(corpo("Mudança de cidade", hoje())), 409, "SOLICITACAO_JA_RESPONDIDA");
        assertThat(retiradasRegistradas()).isEqualTo(1);
    }

    @Test
    @DisplayName("T138 RQ-01: estudo encerrado responde 409 ESTUDO_ENCERRADO e o pedido segue pendente")
    void estudoEncerrado() throws Exception {
        cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");

        FormatoDeErro.conferir(efetivar(corpo("Mudança de cidade", hoje())), 409, "ESTUDO_ENCERRADO");
        assertThat(solicitacao(pedidoRetirada).get("situacao")).isEqualTo("PENDENTE");
        assertThat(situacaoDaParticipacao()).isEqualTo("ATIVO");
        assertThat(retiradasRegistradas()).isZero();
    }

    @Test
    @DisplayName("T138 RQ-01: se o participante já saiu, o pedido que sobrou responde 409 PARTICIPANTE_JA_RETIRADO")
    void participanteJaRetirado() throws Exception {
        jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                participacao.id().toString());

        FormatoDeErro.conferir(efetivar(corpo("Mudança de cidade", hoje())), 409, "PARTICIPANTE_JA_RETIRADO");
        assertThat(solicitacao(pedidoRetirada).get("situacao")).isEqualTo("PENDENTE");
    }

    @Test
    @DisplayName("T138 RQ-07: o pedido de retirada não pode ser recusado (409 RETIRADA_NAO_PODE_SER_RECUSADA)")
    void retiradaNaoSeRecusa() throws Exception {
        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/solicitacoes/" + pedidoRetirada + "/recusa", coordenador,
                "{\"resposta\":\"Não é possível\"}"), 409, "RETIRADA_NAO_PODE_SER_RECUSADA");
        assertThat(solicitacao(pedidoRetirada).get("situacao")).isEqualTo("PENDENTE");
    }

    // ---- RQ-08: permissões ----

    @ParameterizedTest(name = "T138 RQ-08: o perfil {0} recebe 403 e nada é gravado")
    @ValueSource(strings = {TokenDeTeste.PESQUISADOR, TokenDeTeste.ADMIN, TokenDeTeste.PARTICIPANTE})
    void somenteOCoordenador(String email) throws Exception {
        String token = TokenDeTeste.bearer(mvc, email);

        efetivar(pedidoRetirada, token, corpo("Mudança de cidade", hoje())).andExpect(status().isForbidden());
        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-08: sem token responde 401")
    void semToken() throws Exception {
        efetivar(pedidoRetirada, null, corpo("Mudança de cidade", hoje())).andExpect(status().isUnauthorized());
        nadaFoiGravado();
    }

    // ---- RQ-09: atomicidade ----

    @Test
    @DisplayName("T138 RQ-09: se o fechamento dos reagendamentos falhar, nada é gravado (participação, visitas e pedidos)")
    void falhaNoMeioDesfazTudo() throws Exception {
        // o bean é transacional (MANDATORY): o stub precisa ser feito dentro de uma transação
        tx.executeWithoutResult(status -> doThrow(new IllegalStateException("Falha simulada ao recusar os reagendamentos"))
                .when(fechamento).recusarReagendamentosDaParticipacao(any(Participacao.class), any(), any()));

        assertThatThrownBy(() -> efetivar(corpo("Mudança de cidade", hoje())))
                .hasRootCauseInstanceOf(IllegalStateException.class);

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T141 RQ-04: se o fechamento do próprio pedido falhar na efetivação, a retirada e o cancelamento das visitas são desfeitos")
    void falhaAoAtenderOPedidoDesfazTudo() throws Exception {
        tx.executeWithoutResult(status -> doThrow(new IllegalStateException("Falha simulada ao atender o pedido"))
                .when(fechamento).atenderPedidoDeRetirada(any(Participacao.class), any(), any()));

        assertThatThrownBy(() -> efetivar(corpo("Mudança de cidade", hoje())))
                .hasRootCauseInstanceOf(IllegalStateException.class);

        nadaFoiGravado();
    }

    @Test
    @DisplayName("T138 RQ-09: na retirada direta, uma falha no fechamento também desfaz a retirada e o cancelamento das visitas")
    void falhaNaRetiradaDiretaDesfazTudo() throws Exception {
        tx.executeWithoutResult(status -> doThrow(new IllegalStateException("Falha simulada ao atender o pedido de retirada"))
                .when(fechamento).atenderPedidoDeRetirada(any(Participacao.class), any(), any()));

        assertThatThrownBy(() -> enviar(mvc, "POST", "/api/participacoes/" + participacao.id() + "/retirada",
                coordenador, "{\"motivo\":\"Mudança de cidade\",\"solicitante\":\"COORDENACAO\",\"dataRetirada\":\""
                        + hoje() + "\"}"))
                .hasRootCauseInstanceOf(IllegalStateException.class);

        nadaFoiGravado();
    }
}
