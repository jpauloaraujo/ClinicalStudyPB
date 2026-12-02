package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.juntas;
import static UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.ler;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import UEPB.ESWII.ClinicalStudyPB.support.AcaoDoParticipante;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Conta;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.DisparoSimultaneo.RespostaHttp;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T127 (RQ-T127-03): o participante B não confirma, não pede e não lista nada do participante A, com duas contas
 * reais no mesmo estudo. Sem {@code @Transactional}; o cenário remove o que criou.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SolicitacaoIsolamentoEndpointTest {

    private static final String SENHA = "senha-de-teste";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PasswordEncoder codificador;

    private CenarioSolicitacao cenario;
    private Participacao participacaoA;
    private Participacao participacaoB;
    private UUID visitaConfirmadaDeA;
    private UUID visitaComPedidoDeA;
    private UUID visitaDeB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        UUID estudo = cenario.novoEstudo("EXECUCAO");
        Conta contaA = cenario.novaConta(codificador.encode(SENHA));
        Conta contaB = cenario.novaConta(codificador.encode(SENHA));
        participacaoA = cenario.novaParticipacao(estudo, contaA, "ATIVO");
        participacaoB = cenario.novaParticipacao(estudo, contaB, "ATIVO");
        tokenA = TokenDeTeste.bearer(mvc, contaA.email(), SENHA);
        tokenB = TokenDeTeste.bearer(mvc, contaB.email(), SENHA);

        visitaConfirmadaDeA = cenario.novaVisita(participacaoA, 3);
        enviar(mvc, "POST", "/api/me/visitas/" + visitaConfirmadaDeA + "/confirmacao", tokenA, null)
                .andExpect(status().isOk());
        visitaComPedidoDeA = cenario.novaVisita(participacaoA, 4);
        cenario.novaSolicitacao(participacaoA, "REAGENDAMENTO", visitaComPedidoDeA, "PENDENTE");
        visitaDeB = cenario.novaVisita(participacaoB, 5);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    private Map<String, Object> estadoDeA() {
        return Map.of("confirmada", String.valueOf(cenario.linhaDaVisita(visitaConfirmadaDeA)),
                "pedidos", cenario.contarSolicitacoesDaParticipacao(participacaoA.id()),
                "outra", String.valueOf(cenario.linhaDaVisita(visitaComPedidoDeA)));
    }

    // ---- CT-06 ----

    @ParameterizedTest(name = "T127 RQ-03 (CT-06): B tenta {0} na visita de A e recebe o mesmo 404 do id inexistente")
    @EnumSource(AcaoDoParticipante.class)
    void outroParticipanteNaoAgeNaVisitaDeA(AcaoDoParticipante acao) throws Exception {
        Map<String, Object> antes = estadoDeA();
        String mensagemDoInexistente = JsonPath.read(
                acao.enviar(mvc, tokenB, UUID.randomUUID()).andExpect(status().isNotFound()).andReturn()
                        .getResponse().getContentAsString(), "$.mensagem");

        for (UUID alvo : List.of(visitaConfirmadaDeA, visitaComPedidoDeA)) {
            var resposta = acao.enviar(mvc, tokenB, alvo);
            FormatoDeErro.conferir(resposta, 404, "RECURSO_NAO_ENCONTRADO");
            String mensagem = JsonPath.read(resposta.andReturn().getResponse().getContentAsString(), "$.mensagem");
            assertThat(mensagem.replaceAll("[0-9a-f-]{36}", "ID")).as("não revela que a visita existe")
                    .isEqualTo(mensagemDoInexistente.replaceAll("[0-9a-f-]{36}", "ID"));
        }
        assertThat(estadoDeA()).as("nada de A mudou").isEqualTo(antes);
        assertThat(cenario.contarSolicitacoesDaParticipacao(participacaoB.id())).isZero();
    }

    // ---- CT-07 ----

    @Test
    @DisplayName("T127 RQ-03 (CT-07): B não lista os pedidos de A; A e B veem só os seus")
    void listaDePedidosEPrivada() throws Exception {
        enviar(mvc, "POST", "/api/me/visitas/" + visitaDeB + "/pedidos-reagendamento", tokenB,
                "{\"motivo\":\"Pedido do participante B\"}").andExpect(status().isCreated());

        String listaB = enviar(mvc, "GET", "/api/me/pedidos", tokenB, null).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        String listaA = enviar(mvc, "GET", "/api/me/pedidos", tokenA, null).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(listaB, "$[*].visitaAgendadaId")).containsExactly(visitaDeB.toString());
        assertThat(listaB).doesNotContain(visitaComPedidoDeA.toString(), "Motivo do cenario T124");
        assertThat(JsonPath.<List<String>>read(listaA, "$[*].visitaAgendadaId"))
                .containsExactly(visitaComPedidoDeA.toString());
        assertThat(listaA).doesNotContain(visitaDeB.toString(), "Pedido do participante B");
    }

    // ---- CT-08 ----

    @Test
    @DisplayName("T127 RQ-03 (CT-08): B não vê as visitas nem os selos de A nas próximas e no histórico")
    void listasDeVisitasSaoPrivadas() throws Exception {
        String proximasB = enviar(mvc, "GET", "/api/me/visitas/proximas", tokenB, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String historicoB = enviar(mvc, "GET", "/api/me/visitas/historico", tokenB, null).andReturn().getResponse()
                .getContentAsString();

        assertThat(JsonPath.<List<String>>read(proximasB, "$[*].id")).containsExactly(visitaDeB.toString());
        assertThat(proximasB).doesNotContain(visitaConfirmadaDeA.toString(), visitaComPedidoDeA.toString());
        assertThat(JsonPath.<List<Object>>read(proximasB, "$[*].pedidoPendente")).containsOnlyNulls();
        assertThat(JsonPath.<List<Object>>read(proximasB, "$[*].presencaConfirmadaEm")).containsOnlyNulls();
        assertThat(historicoB).doesNotContain(visitaConfirmadaDeA.toString(), visitaComPedidoDeA.toString());

        // e A continua vendo o que é seu, com os selos
        String proximasA = enviar(mvc, "GET", "/api/me/visitas/proximas", tokenA, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(proximasA,
                "$[?(@.id=='" + visitaConfirmadaDeA + "')].presencaConfirmadaEm")).singleElement().isNotNull();
        assertThat(JsonPath.<List<Object>>read(proximasA, "$[?(@.id=='" + visitaComPedidoDeA + "')].pedidoPendente"))
                .singleElement().isNotNull();
    }

    // ---- CT-09 ----

    @ParameterizedTest(name = "T127 RQ-03 (CT-09): {0} de A e de B ao mesmo tempo, cada um na sua visita, têm sucesso")
    @EnumSource(AcaoDoParticipante.class)
    void doisParticipantesNaoSeBloqueiam(AcaoDoParticipante acao) throws Exception {
        UUID novaDeA = cenario.novaVisita(participacaoA, 6);

        List<RespostaHttp> respostas = juntas(2,
                i -> () -> ler(acao.enviar(mvc, i == 0 ? tokenA : tokenB, i == 0 ? novaDeA : visitaDeB)));

        assertThat(respostas).extracting(RespostaHttp::status).containsOnly(acao.statusDeSucesso());
    }

    // ---- CT-10 ----

    @Test
    @DisplayName("T127 RQ-03 (CT-10): id de A no corpo e na consulta, com o token de B, não escapa da conta de B")
    void idDeAComTokenDeBEIgnorado() throws Exception {
        String json = "{\"motivo\":\"Motivo valido\",\"participacaoId\":\"" + participacaoA.id()
                + "\",\"usuarioId\":\"" + participacaoA.conta().id() + "\"}";

        enviar(mvc, "POST", "/api/me/visitas/" + visitaDeB + "/pedidos-reagendamento?participacaoId="
                + participacaoA.id(), tokenB, json).andExpect(status().isCreated());

        assertThat(cenario.contarSolicitacoesDaParticipacao(participacaoB.id())).isEqualTo(1);
        assertThat(cenario.contarSolicitacoesDaParticipacao(participacaoA.id())).as("A não ganhou pedido").isEqualTo(1);

        enviar(mvc, "POST", "/api/me/visitas/" + visitaComPedidoDeA + "/pedidos-reagendamento?participacaoId="
                + participacaoB.id(), tokenB, json).andExpect(status().isNotFound());
        assertThat(cenario.contarSolicitacoesDaVisita(visitaComPedidoDeA)).isEqualTo(1);
    }
}
