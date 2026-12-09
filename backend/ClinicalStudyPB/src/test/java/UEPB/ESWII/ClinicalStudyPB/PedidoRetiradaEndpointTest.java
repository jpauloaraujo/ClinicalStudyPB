package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Conta;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T137 (RQ-T137-01 a 07): fumaça, permissões e erros do pedido de retirada em {@code POST
 * /api/me/estudos/{estudoId}/pedido-retirada}, e o pedido pendente no detalhe do estudo, com banco e tokens reais.
 * As regras em si (ordem dos códigos, motivo, bloqueio do RF19) são da T136 e já têm teste próprio; aqui se confere
 * que chegam pelo HTTP com o formato único de erro.
 *
 * <p>Sem {@code @Transactional}: as escritas do serviço são transações reais e o {@link CenarioSolicitacao} remove o
 * que criou a cada teste.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class PedidoRetiradaEndpointTest {

    private static final String SENHA = "senha-de-teste";
    private static final String CIENTE = "{\"cienteDosEfeitos\":true}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PasswordEncoder codificador;

    private CenarioSolicitacao cenario;
    private UUID estudo;
    private Conta conta;
    private Participacao participacao;
    private UUID visita;
    private String token;

    @BeforeEach
    void preparar() throws Exception {
        cenario = new CenarioSolicitacao(jdbc, clock);
        estudo = cenario.novoEstudo("EXECUCAO");
        conta = cenario.novaConta(codificador.encode(SENHA));
        participacao = cenario.novaParticipacao(estudo, conta, "ATIVO");
        visita = cenario.novaVisita(participacao, 3);
        token = TokenDeTeste.bearer(mvc, conta.email(), SENHA);
    }

    @AfterEach
    void limpar() {
        cenario.limpar();
    }

    // ---- utilitários ----

    private static String caminho(UUID estudoId) {
        return "/api/me/estudos/" + estudoId + "/pedido-retirada";
    }

    private static String corpo(Object ciente, String motivo) {
        return "{\"cienteDosEfeitos\":" + ciente + (motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"") + "}";
    }

    private ResultActions pedir(String json) throws Exception {
        return enviar(mvc, "POST", caminho(estudo), token, json);
    }

    private List<Map<String, Object>> pedidosDeRetirada() {
        return jdbc.queryForList("SELECT tipo, situacao, visita_agendada_id, motivo FROM solicitacoes_participante "
                + "WHERE participacao_id = CAST(? AS UUID) AND tipo = 'RETIRADA'", participacao.id().toString());
    }

    private String situacaoDaParticipacao() {
        return jdbc.queryForObject("SELECT situacao FROM participacoes WHERE id = CAST(? AS UUID)", String.class,
                participacao.id().toString());
    }

    // ---- RQ-01: 201 ----

    @Test
    @DisplayName("T137 RQ-01: o pedido devolve 201 PENDENTE, sem visita, e não muda a participação nem as visitas")
    void pedeARetirada() throws Exception {
        Map<String, Object> visitaAntes = cenario.linhaDaVisita(visita);

        pedir(corpo(true, "  Mudança de cidade  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.tipo").value("RETIRADA"))
                .andExpect(jsonPath("$.situacao").value("PENDENTE"))
                .andExpect(jsonPath("$.estudoId").value(estudo.toString()))
                .andExpect(jsonPath("$.estudoTitulo").isNotEmpty())
                .andExpect(jsonPath("$.visitaAgendadaId").value(nullValue()))
                .andExpect(jsonPath("$.visitaNome").value(nullValue()))
                .andExpect(jsonPath("$.dataHoraVisita").value(nullValue()))
                .andExpect(jsonPath("$.motivo").value("Mudança de cidade"))
                .andExpect(jsonPath("$.resposta").value(nullValue()))
                .andExpect(jsonPath("$.criadoEm").isNotEmpty())
                .andExpect(jsonPath("$.respondidoEm").value(nullValue()));

        assertThat(pedidosDeRetirada()).singleElement().satisfies(linha -> {
            assertThat(linha.get("situacao")).isEqualTo("PENDENTE");
            assertThat(linha.get("visita_agendada_id")).isNull();
        });
        assertThat(situacaoDaParticipacao()).isEqualTo("ATIVO");
        assertThat(cenario.linhaDaVisita(visita)).isEqualTo(visitaAntes);
    }

    @Test
    @DisplayName("T137 RQ-01: o motivo é opcional (sem o campo, em branco ou nulo vira nulo)")
    void motivoOpcional() throws Exception {
        pedir(CIENTE).andExpect(status().isCreated()).andExpect(jsonPath("$.motivo").value(nullValue()));
    }

    @Test
    @DisplayName("T137 RQ-02/Cuidados: o id da participação enviado no corpo é ignorado: o pedido é sempre da conta do token")
    void idDeParticipacaoNoCorpoEhIgnorado() throws Exception {
        Participacao outra = cenario.novaParticipacao(cenario.novoEstudo("EXECUCAO"));

        pedir("{\"cienteDosEfeitos\":true,\"participacaoId\":\"" + outra.id() + "\"}").andExpect(status().isCreated());

        assertThat(pedidosDeRetirada()).hasSize(1);
        assertThat(cenario.contarSolicitacoesDaParticipacao(outra.id())).isZero();
    }

    // ---- RQ-04: lista de pedidos ----

    @Test
    @DisplayName("T137 RQ-04: o pedido de retirada aparece em GET /api/me/pedidos, ao lado do reagendamento")
    void apareceEmMeusPedidos() throws Exception {
        enviar(mvc, "POST", "/api/me/visitas/" + visita + "/pedidos-reagendamento", token,
                "{\"motivo\":\"Consulta no mesmo horario\"}").andExpect(status().isCreated());
        String idDaRetirada = JsonPath.read(pedir(corpo(true, "Mudança de cidade"))
                .andReturn().getResponse().getContentAsString(), "$.id");

        String lista = enviar(mvc, "GET", "/api/me/pedidos", token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2))).andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> retiradas = JsonPath.read(lista, "$[?(@.tipo=='RETIRADA')]");
        assertThat(retiradas).singleElement().satisfies(item -> {
            assertThat(item.get("id")).isEqualTo(idDaRetirada);
            assertThat(item.get("visitaAgendadaId")).isNull();
            assertThat(item.get("situacao")).isEqualTo("PENDENTE");
        });
    }

    // ---- RQ-03: detalhe do estudo ----

    @Test
    @DisplayName("T137 RQ-03: o detalhe mostra podeSolicitarRetirada e, depois do pedido, o pedido pendente (só id e data)")
    void detalheAntesEDepoisDoPedido() throws Exception {
        enviar(mvc, "GET", "/api/me/estudos/" + estudo, token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeSolicitarRetirada").value(true))
                .andExpect(jsonPath("$.pedidoRetiradaPendente").value(nullValue()))
                .andExpect(jsonPath("$.retirada").value(nullValue()));

        String id = JsonPath.read(pedir(corpo(true, "Motivo que o detalhe não repete")).andReturn().getResponse()
                .getContentAsString(), "$.id");

        enviar(mvc, "GET", "/api/me/estudos/" + estudo, token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeSolicitarRetirada").value(false))
                .andExpect(jsonPath("$.pedidoRetiradaPendente.id").value(id))
                .andExpect(jsonPath("$.pedidoRetiradaPendente.criadoEm").isNotEmpty())
                .andExpect(jsonPath("$.pedidoRetiradaPendente.motivo").doesNotExist())
                .andExpect(jsonPath("$.situacaoParticipacao").value("ATIVO"));
    }

    @Test
    @DisplayName("T137 RQ-03: estudo encerrado e participação retirada não oferecem o botão, sem pedido pendente")
    void detalheSemOBotao() throws Exception {
        cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");
        enviar(mvc, "GET", "/api/me/estudos/" + estudo, token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeSolicitarRetirada").value(false))
                .andExpect(jsonPath("$.pedidoRetiradaPendente").value(nullValue()));
        cenario.mudarStatusDoEstudo(estudo, "EXECUCAO");

        jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                participacao.id().toString());
        enviar(mvc, "GET", "/api/me/estudos/" + estudo, token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacaoParticipacao").value("RETIRADO"))
                .andExpect(jsonPath("$.podeSolicitarRetirada").value(false));
    }

    @Test
    @DisplayName("T137 RQ-03: pedido de retirada já atendido ou de reagendamento não conta como pedido pendente")
    void soOPedidoDeRetiradaPendenteConta() throws Exception {
        cenario.novaSolicitacao(participacao, "RETIRADA", null, "ATENDIDA");
        cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");

        enviar(mvc, "GET", "/api/me/estudos/" + estudo, token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.pedidoRetiradaPendente").value(nullValue()))
                .andExpect(jsonPath("$.podeSolicitarRetirada").value(true));
    }

    // ---- RQ-05: erros no formato único ----

    @Test
    @DisplayName("T137 RQ-05: o segundo pedido dá 409 PEDIDO_RETIRADA_PENDENTE e o RF19 passa a dar 409 RETIRADA_PENDENTE")
    void segundoPedidoEBloqueioDoRf19() throws Exception {
        pedir(CIENTE).andExpect(status().isCreated());

        FormatoDeErro.conferir(pedir(CIENTE), 409, "PEDIDO_RETIRADA_PENDENTE");
        assertThat(pedidosDeRetirada()).hasSize(1);

        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + visita + "/confirmacao", token, null), 409,
                "RETIRADA_PENDENTE");
        enviar(mvc, "GET", "/api/me/visitas/proximas", token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].podeConfirmar").value(false))
                .andExpect(jsonPath("$[0].podePedirReagendamento").value(false))
                .andExpect(jsonPath("$[0].retiradaPendente").value(true));
    }

    @Test
    @DisplayName("T141 RQ-01: com o pedido pendente, o pedido de reagendamento (RF19) também dá 409 RETIRADA_PENDENTE e nada é criado")
    void reagendamentoBloqueadoComRetiradaPendente() throws Exception {
        pedir(CIENTE).andExpect(status().isCreated());

        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + visita + "/pedidos-reagendamento", token,
                "{\"motivo\":\"Compromisso de trabalho\"}"), 409, "RETIRADA_PENDENTE");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isZero();
    }

    @Test
    @DisplayName("T137 RQ-05: estudo encerrado dá 409 ESTUDO_ENCERRADO e participação retirada dá 409 PARTICIPANTE_JA_RETIRADO")
    void conflitosDeEstudoEDeParticipacao() throws Exception {
        cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");
        FormatoDeErro.conferir(pedir(CIENTE), 409, "ESTUDO_ENCERRADO");
        cenario.mudarStatusDoEstudo(estudo, "EXECUCAO");

        jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                participacao.id().toString());
        FormatoDeErro.conferir(pedir(CIENTE), 409, "PARTICIPANTE_JA_RETIRADO");

        assertThat(pedidosDeRetirada()).isEmpty();
    }

    @ParameterizedTest(name = "T137 RQ-05: corpo {0} dá 400 CIENCIA_OBRIGATORIA e não grava")
    @ValueSource(strings = {"{}", "{\"cienteDosEfeitos\":false}", "{\"cienteDosEfeitos\":null}",
            "{\"motivo\":\"Mudança de cidade\"}"})
    void semCienciaDa400(String json) throws Exception {
        FormatoDeErro.conferir(pedir(json), 400, "CIENCIA_OBRIGATORIA");

        assertThat(pedidosDeRetirada()).isEmpty();
    }

    @Test
    @DisplayName("T137 RQ-05: motivo com 501 caracteres dá 400 VALIDACAO_CAMPOS apontando o campo, e 500 passa")
    void motivoAcimaDoLimite() throws Exception {
        FormatoDeErro.conferir(pedir(corpo(true, "m".repeat(501))), 400, "VALIDACAO_CAMPOS");
        assertThat(pedidosDeRetirada()).isEmpty();

        pedir(corpo(true, "m".repeat(500))).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("T137 RQ-05: corpo malformado ou ausente dá 400 CORPO_INVALIDO; o id do estudo malformado dá 400")
    void corpoInvalido() throws Exception {
        FormatoDeErro.conferir(pedir("{\"cienteDosEfeitos\":"), 400, "CORPO_INVALIDO");
        FormatoDeErro.conferir(pedir("{\"cienteDosEfeitos\":\"talvez\"}"), 400, "CORPO_INVALIDO");
        FormatoDeErro.conferir(pedir(null), 400, "CORPO_INVALIDO");
        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/estudos/nao-e-uuid/pedido-retirada", token, CIENTE), 400,
                "PARAMETRO_INVALIDO");
    }

    // ---- RQ-02: 404 ----

    @Test
    @DisplayName("T137 RQ-02: estudo de outra conta, de conta sem participação e inexistente dão o mesmo 404")
    void estudoDeOutraContaDa404() throws Exception {
        UUID estudoDeOutra = cenario.novoEstudo("EXECUCAO");
        Participacao deOutra = cenario.novaParticipacao(estudoDeOutra);

        String corpoDeOutra = enviar(mvc, "POST", caminho(estudoDeOutra), token, CIENTE).andReturn().getResponse()
                .getContentAsString();
        String corpoInexistente = enviar(mvc, "POST", caminho(UUID.randomUUID()), token, CIENTE).andReturn()
                .getResponse().getContentAsString();
        FormatoDeErro.conferir(enviar(mvc, "POST", caminho(estudoDeOutra), token, CIENTE), 404,
                "RECURSO_NAO_ENCONTRADO");
        // conta de participante que não participa de nenhum estudo
        Conta semParticipacao = cenario.novaConta(codificador.encode(SENHA));
        String tokenSemParticipacao = TokenDeTeste.bearer(mvc, semParticipacao.email(), SENHA);
        FormatoDeErro.conferir(enviar(mvc, "POST", caminho(estudo), tokenSemParticipacao, CIENTE), 404,
                "RECURSO_NAO_ENCONTRADO");

        assertThat(corpoDeOutra.replaceAll("[0-9a-f-]{36}", "ID")).as("não revela que o estudo existe")
                .isEqualTo(corpoInexistente.replaceAll("[0-9a-f-]{36}", "ID"));
        assertThat(cenario.contarSolicitacoesDaParticipacao(deOutra.id())).isZero();
        assertThat(pedidosDeRetirada()).isEmpty();
    }

    // ---- autorização ----

    @ParameterizedTest(name = "T137 RQ-01: {0} recebe 403 ACESSO_NEGADO no pedido de retirada")
    @ValueSource(strings = {TokenDeTeste.ADMIN, TokenDeTeste.PESQUISADOR, TokenDeTeste.COORDENADOR})
    void outrosPerfisDevolve403(String email) throws Exception {
        FormatoDeErro.conferir(enviar(mvc, "POST", caminho(estudo), TokenDeTeste.bearer(mvc, email), CIENTE), 403,
                "ACESSO_NEGADO");

        assertThat(pedidosDeRetirada()).isEmpty();
    }

    @Test
    @DisplayName("T137 RQ-01: sem token devolve 401")
    void semTokenDevolve401() throws Exception {
        FormatoDeErro.semVazamento(enviar(mvc, "POST", caminho(estudo), null, CIENTE).andExpect(status().isUnauthorized()));
    }
}
