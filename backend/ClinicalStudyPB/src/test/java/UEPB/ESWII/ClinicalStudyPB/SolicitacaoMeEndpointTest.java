package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Conta;
import UEPB.ESWII.ClinicalStudyPB.support.CenarioSolicitacao.Participacao;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;
import jakarta.persistence.EntityManagerFactory;

/**
 * T125 (RQ-T125-01 a 12): fumaça, permissões e um 409 dos três endpoints do RF19 em {@code /api/me}, com banco e
 * tokens reais; e os selos da visita (campos novos de {@code MinhaVisitaResponse}) nas listas do app. A matriz
 * completa dos códigos por HTTP e a concorrência são da T127.
 *
 * <p>Sem {@code @Transactional}: as escritas do serviço são transações reais e o {@link CenarioSolicitacao} remove o
 * que criou a cada teste. Cada conta é nova, com senha conhecida, para entrar de verdade.</p>
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
class SolicitacaoMeEndpointTest {

    private static final String SENHA = "senha-de-teste";
    private static final String JSON_VAZIO = "{}";
    private static final Set<String> CAMPOS_DO_PEDIDO = Set.of("id", "tipo", "estudoId", "estudoTitulo",
            "visitaAgendadaId", "visitaNome", "dataHoraVisita", "motivo", "dataPreferida", "situacao", "resposta",
            "criadoEm", "respondidoEm");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Clock clock;
    @Autowired
    private PasswordEncoder codificador;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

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

    private static String confirmacao(UUID visitaId) {
        return "/api/me/visitas/" + visitaId + "/confirmacao";
    }

    private static String pedido(UUID visitaId) {
        return "/api/me/visitas/" + visitaId + "/pedidos-reagendamento";
    }

    private static String corpo(String motivo, String dataPreferida) {
        return "{\"motivo\":\"" + motivo + "\""
                + (dataPreferida == null ? "" : ",\"dataPreferida\":\"" + dataPreferida + "\"") + "}";
    }

    private String lerProximas() throws Exception {
        return enviar(mvc, "GET", "/api/me/visitas/proximas", token, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private Map<String, Object> visitaDasProximas(UUID id) throws Exception {
        java.util.List<Map<String, Object>> itens = JsonPath.read(lerProximas(), "$[?(@.id=='" + id + "')]");
        assertThat(itens).hasSize(1);
        return itens.get(0);
    }

    private LocalDate hoje() {
        return LocalDate.now(clock);
    }

    // ---- CT-01 / CT-19: confirmar ----

    @Test
    @DisplayName("T125 RQ-01/05 (CT-01, CT-19): confirmar devolve 200 com a visita, igual ao item de próximas")
    void confirmaPresenca() throws Exception {
        var resposta = enviar(mvc, "POST", confirmacao(visita), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(visita.toString()))
                .andExpect(jsonPath("$.situacao").value("AGENDADA"))
                .andExpect(jsonPath("$.presencaConfirmadaEm").isNotEmpty())
                .andExpect(jsonPath("$.podeConfirmar").value(false))
                .andExpect(jsonPath("$.podePedirReagendamento").value(true))
                .andExpect(jsonPath("$.pedidoPendente").value(nullValue()))
                .andExpect(jsonPath("$.retiradaPendente").value(false))
                .andReturn().getResponse().getContentAsString();

        assertThat(cenario.linhaDaVisita(visita).get("PRESENCA_CONFIRMADA_EM")).as("gravado no banco").isNotNull();
        Map<String, Object> daResposta = JsonPath.read(resposta, "$");
        assertThat(visitaDasProximas(visita)).as("a resposta não diverge do item da lista").isEqualTo(daResposta);
    }

    // ---- CT-02: pedir reagendamento ----

    @Test
    @DisplayName("T125 RQ-02 (CT-02): pedir devolve 201, PENDENTE, e não altera a visita")
    void pedeReagendamentoComDataPreferida() throws Exception {
        Map<String, Object> antes = cenario.linhaDaVisita(visita);
        String preferida = hoje().plusDays(6).toString();

        enviar(mvc, "POST", pedido(visita), token, corpo("Consulta no mesmo horario", preferida))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("REAGENDAMENTO"))
                .andExpect(jsonPath("$.situacao").value("PENDENTE"))
                .andExpect(jsonPath("$.estudoId").value(estudo.toString()))
                .andExpect(jsonPath("$.visitaAgendadaId").value(visita.toString()))
                .andExpect(jsonPath("$.visitaNome", startsWith("Visita T124")))
                .andExpect(jsonPath("$.dataHoraVisita").isNotEmpty())
                .andExpect(jsonPath("$.motivo").value("Consulta no mesmo horario"))
                .andExpect(jsonPath("$.dataPreferida").value(preferida))
                .andExpect(jsonPath("$.resposta").value(nullValue()))
                .andExpect(jsonPath("$.respondidoEm").value(nullValue()));

        assertThat(cenario.linhaDaVisita(visita)).as("a visita não muda").isEqualTo(antes);
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }

    @Test
    @DisplayName("T125 RQ-02 (CT-02): a data preferida é opcional e o motivo volta aparado")
    void pedeReagendamentoSemDataPreferida() throws Exception {
        enviar(mvc, "POST", pedido(visita), token, corpo("   Viagem de trabalho   ", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motivo").value("Viagem de trabalho"))
                .andExpect(jsonPath("$.dataPreferida").value(nullValue()));
    }

    // ---- CT-03 / CT-04: listar ----

    @Test
    @DisplayName("T125 RQ-03 (CT-03): os pedidos da conta, do mais recente para o mais antigo, e nada de outra conta")
    void listaOsPedidosDaConta() throws Exception {
        UUID outraVisita = cenario.novaVisita(participacao, 5);
        UUID antigo = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "RECUSADA");
        UUID recente = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", outraVisita, "PENDENTE");
        cenario.definirCriacao(antigo, cenario.agora().minusDays(2));
        cenario.definirCriacao(recente, cenario.agora().minusDays(1));
        Participacao alheia = cenario.novaParticipacao(estudo);
        cenario.novaSolicitacao(alheia, "REAGENDAMENTO", cenario.novaVisita(alheia, 4), "PENDENTE");

        enviar(mvc, "GET", "/api/me/pedidos", token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(recente.toString()))
                .andExpect(jsonPath("$[0].situacao").value("PENDENTE"))
                .andExpect(jsonPath("$[1].id").value(antigo.toString()))
                .andExpect(jsonPath("$[1].situacao").value("RECUSADA"))
                .andExpect(jsonPath("$[1].resposta").value("Sem horario"))
                .andExpect(jsonPath("$[1].respondidoEm").isNotEmpty());
    }

    @Test
    @DisplayName("T125 RQ-03 (CT-04): sem pedido, e conta sem participação, devolvem 200 com lista vazia")
    void listaVazia() throws Exception {
        enviar(mvc, "GET", "/api/me/pedidos", token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        Conta semParticipacao = cenario.novaConta(codificador.encode(SENHA));
        enviar(mvc, "GET", "/api/me/pedidos", TokenDeTeste.bearer(mvc, semParticipacao.email(), SENHA), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("T125 RQ-03 (CT-04): o pedido de retirada aparece na lista, sem dados da visita")
    void retiradaNaListaSemVisita() throws Exception {
        UUID retirada = cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");

        enviar(mvc, "GET", "/api/me/pedidos", token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(retirada.toString()))
                .andExpect(jsonPath("$[0].tipo").value("RETIRADA"))
                .andExpect(jsonPath("$[0].visitaAgendadaId").value(nullValue()))
                .andExpect(jsonPath("$[0].visitaNome").value(nullValue()))
                .andExpect(jsonPath("$[0].dataHoraVisita").value(nullValue()));
    }

    // ---- CT-05 / CT-06: segurança ----

    @ParameterizedTest(name = "T125 RQ-09 (CT-05): sem token, {0} devolve 401")
    @ValueSource(strings = {"CONFIRMACAO", "PEDIDO", "LISTA"})
    void semTokenDevolve401(String operacao) throws Exception {
        var resposta = chamar(operacao, null).andExpect(status().isUnauthorized());
        FormatoDeErro.semVazamento(resposta);
    }

    @ParameterizedTest(name = "T125 RQ-09 (CT-06): {0} em {1} devolve 403 ACESSO_NEGADO")
    @org.junit.jupiter.params.provider.CsvSource({
            "admin@clinicalstudy.test,CONFIRMACAO", "admin@clinicalstudy.test,PEDIDO", "admin@clinicalstudy.test,LISTA",
            "pesquisador@clinicalstudy.test,CONFIRMACAO", "pesquisador@clinicalstudy.test,PEDIDO",
            "pesquisador@clinicalstudy.test,LISTA", "coordenador@clinicalstudy.test,CONFIRMACAO",
            "coordenador@clinicalstudy.test,PEDIDO", "coordenador@clinicalstudy.test,LISTA"})
    void outrosPerfisDevolve403(String email, String operacao) throws Exception {
        FormatoDeErro.conferir(chamar(operacao, TokenDeTeste.bearer(mvc, email)), 403, "ACESSO_NEGADO");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).as("nada foi gravado").isZero();
        assertThat(cenario.linhaDaVisita(visita).get("PRESENCA_CONFIRMADA_EM")).isNull();
    }

    private org.springframework.test.web.servlet.ResultActions chamar(String operacao, String bearer)
            throws Exception {
        return switch (operacao) {
            case "CONFIRMACAO" -> enviar(mvc, "POST", confirmacao(visita), bearer, null);
            case "PEDIDO" -> enviar(mvc, "POST", pedido(visita), bearer, corpo("Motivo valido", null));
            default -> enviar(mvc, "GET", "/api/me/pedidos", bearer, null);
        };
    }

    // ---- CT-07: 404 ----

    @ParameterizedTest(name = "T125 RQ-09/12 (CT-07): {0} de visita alheia ou inexistente devolve o mesmo 404")
    @ValueSource(strings = {"CONFIRMACAO", "PEDIDO"})
    void visitaAlheiaOuInexistenteDevolve404(String operacao) throws Exception {
        Participacao alheia = cenario.novaParticipacao(estudo);
        UUID visitaAlheia = cenario.novaVisita(alheia, 4);

        for (UUID alvo : new UUID[] {visitaAlheia, UUID.randomUUID()}) {
            var chamada = operacao.equals("CONFIRMACAO")
                    ? enviar(mvc, "POST", confirmacao(alvo), token, null)
                    : enviar(mvc, "POST", pedido(alvo), token, corpo("Motivo valido", null));
            FormatoDeErro.conferir(chamada, 404, "RECURSO_NAO_ENCONTRADO");
        }
        assertThat(cenario.contarSolicitacoesDaVisita(visitaAlheia)).isZero();
        assertThat(cenario.linhaDaVisita(visitaAlheia).get("PRESENCA_CONFIRMADA_EM")).isNull();
    }

    // ---- CT-08 / CT-09: 409 ----

    @Test
    @DisplayName("T125 RQ-09 (CT-08): confirmar de novo devolve 409 PRESENCA_JA_CONFIRMADA")
    void confirmarDuasVezes() throws Exception {
        enviar(mvc, "POST", confirmacao(visita), token, null).andExpect(status().isOk());

        enviar(mvc, "POST", confirmacao(visita), token, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRESENCA_JA_CONFIRMADA"))
                .andExpect(jsonPath("$.erro").value("A presença nesta visita já foi confirmada."));
    }

    @Test
    @DisplayName("T125 RQ-09 (CT-09): pedir com um pedido pendente devolve 409 PEDIDO_REAGENDAMENTO_PENDENTE")
    void pedirDuasVezes() throws Exception {
        enviar(mvc, "POST", pedido(visita), token, corpo("Primeiro pedido", null)).andExpect(status().isCreated());

        enviar(mvc, "POST", pedido(visita), token, corpo("Segundo pedido", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PEDIDO_REAGENDAMENTO_PENDENTE"))
                .andExpect(jsonPath("$.erro").value("Já há um pedido de reagendamento pendente para esta visita."));
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isEqualTo(1);
    }

    /** Mensagens da regra (RegraSolicitacao), por código, para conferir o corpo do 409. */
    private static final Map<String, String> MENSAGEM_DO_CODIGO = Map.of(
            "VISITA_NAO_ESTA_AGENDADA", "A visita não está mais agendada.",
            "VISITA_JA_OCORREU", "A data e a hora desta visita já passaram.",
            "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", "O estudo não está em recrutamento ou execução.",
            "PARTICIPANTE_RETIRADO", "A sua participação neste estudo foi encerrada pela retirada.",
            "RETIRADA_PENDENTE", "Há um pedido de retirada pendente para esta participação.");

    /** Monta o impedimento e devolve a visita que o sofre. */
    private UUID prepararImpedimento(String impedimento) {
        LocalDateTime futuro = cenario.agora().plusDays(3);
        switch (impedimento) {
            case "REALIZADA", "AUSENTE", "CANCELADA":
                return cenario.novaVisita(participacao, futuro, impedimento);
            case "PASSADA":
                return cenario.novaVisita(participacao, cenario.agora().minusDays(1), "AGENDADA");
            case "ESTUDO_ENCERRADO":
                cenario.mudarStatusDoEstudo(estudo, "ENCERRADO");
                return visita;
            case "ESTUDO_PLANEJAMENTO":
                cenario.mudarStatusDoEstudo(estudo, "PLANEJAMENTO");
                return visita;
            case "RETIRADO":
                jdbc.update("UPDATE participacoes SET situacao = 'RETIRADO' WHERE id = CAST(? AS UUID)",
                        participacao.id().toString());
                return visita;
            case "RETIRADA_PENDENTE":
                cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");
                return visita;
            default:
                throw new IllegalArgumentException(impedimento);
        }
    }

    @ParameterizedTest(name = "T127 RQ-02 (CT-08): impedimento {0} devolve 409 {1} na confirmação e no pedido")
    @CsvSource({
            "REALIZADA,VISITA_NAO_ESTA_AGENDADA", "AUSENTE,VISITA_NAO_ESTA_AGENDADA",
            "CANCELADA,VISITA_NAO_ESTA_AGENDADA", "PASSADA,VISITA_JA_OCORREU",
            "ESTUDO_ENCERRADO,ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO",
            "ESTUDO_PLANEJAMENTO,ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO",
            "RETIRADO,PARTICIPANTE_RETIRADO", "RETIRADA_PENDENTE,RETIRADA_PENDENTE"})
    void impedimentoDevolve409PorCodigo(String impedimento, String codigo) throws Exception {
        UUID alvo = prepararImpedimento(impedimento);

        // formato único do erro: status, codigo, codigoRegra, mensagem e erro, sem campos de validação
        for (var chamada : new org.springframework.test.web.servlet.ResultActions[] {
                enviar(mvc, "POST", confirmacao(alvo), token, null),
                enviar(mvc, "POST", pedido(alvo), token, corpo("Motivo valido", null))}) {
            FormatoDeErro.conferir(chamada, 409, codigo);
            chamada.andExpect(jsonPath("$.erro").value(MENSAGEM_DO_CODIGO.get(codigo)))
                    .andExpect(jsonPath("$.mensagem").value(MENSAGEM_DO_CODIGO.get(codigo)));
        }
        assertThat(cenario.contarSolicitacoesDaVisita(alvo)).isZero();
        assertThat(cenario.linhaDaVisita(alvo).get("PRESENCA_CONFIRMADA_EM")).isNull();
    }

    // ---- CT-10 / CT-11: 400 ----

    @ParameterizedTest(name = "T125 RQ-04 (CT-10): motivo {0} devolve 400 MOTIVO_OBRIGATORIO")
    @ValueSource(strings = {"{}", "{\"motivo\":null}", "{\"motivo\":\"\"}", "{\"motivo\":\"    \"}",
            "{\"motivo\":\"abcd\"}", "{\"motivo\":\"  abcd  \"}"})
    void motivoAusenteOuCurto(String json) throws Exception {
        FormatoDeErro.conferir(enviar(mvc, "POST", pedido(visita), token, json), 400, "MOTIVO_OBRIGATORIO");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isZero();
    }

    @Test
    @DisplayName("T125 RQ-04 (CT-10): motivo com 501 caracteres devolve 400 VALIDACAO_CAMPOS, antes das demais regras")
    void motivoLongoDemais() throws Exception {
        enviar(mvc, "POST", pedido(visita), token, corpo("x".repeat(500), null)).andExpect(status().isCreated());

        // há um pedido pendente (409 se a regra fosse avaliada), mas o limite do corpo vem primeiro
        FormatoDeErro.conferir(enviar(mvc, "POST", pedido(visita), token, corpo("x".repeat(501), null)), 400,
                "VALIDACAO_CAMPOS");
    }

    @Test
    @DisplayName("T125 RQ-04 (CT-10): data preferida de ontem devolve 400 DATA_PREFERIDA_NO_PASSADO; hoje é aceita")
    void dataPreferidaNoPassado() throws Exception {
        FormatoDeErro.conferir(enviar(mvc, "POST", pedido(visita), token,
                corpo("Motivo valido", hoje().minusDays(1).toString())), 400, "DATA_PREFERIDA_NO_PASSADO");
        enviar(mvc, "POST", pedido(visita), token, corpo("Motivo valido", hoje().toString()))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("T125 RQ-02 (CT-11): corpo ausente ou com data fora do formato devolve 400 CORPO_INVALIDO")
    void corpoInvalido() throws Exception {
        FormatoDeErro.conferir(enviar(mvc, "POST", pedido(visita), token, null), 400, "CORPO_INVALIDO");
        FormatoDeErro.conferir(enviar(mvc, "POST", pedido(visita), token, corpo("Motivo valido", "amanha")), 400,
                "CORPO_INVALIDO");
        assertThat(cenario.contarSolicitacoesDaVisita(visita)).isZero();
    }

    // ---- CT-12 / CT-13: privacidade ----

    @Test
    @DisplayName("T125 RQ-12 (CT-12): id de participante no corpo ou na consulta é ignorado; vale a conta do token")
    void idDeParticipanteNaoEAceito() throws Exception {
        Participacao alheia = cenario.novaParticipacao(estudo);
        String json = "{\"motivo\":\"Motivo valido\",\"participacaoId\":\"" + alheia.id() + "\",\"usuarioId\":\""
                + alheia.conta().id() + "\"}";

        enviar(mvc, "POST", pedido(visita) + "?participacaoId=" + alheia.id(), token, json)
                .andExpect(status().isCreated());

        assertThat(cenario.contarSolicitacoesDaParticipacao(participacao.id())).isEqualTo(1);
        assertThat(cenario.contarSolicitacoesDaParticipacao(alheia.id())).isZero();
    }

    @Test
    @DisplayName("T125 (CT-13): a resposta do pedido tem só os campos do contrato, sem quem respondeu")
    void respostaSemDadoDeOutrem() throws Exception {
        UUID respondido = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "RECUSADA");
        String json = enviar(mvc, "GET", "/api/me/pedidos", token, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> item = JsonPath.read(json, "$[0]");
        assertThat(item.get("id")).isEqualTo(respondido.toString());
        assertThat(item.keySet()).isEqualTo(CAMPOS_DO_PEDIDO);
    }

    // ---- CT-14 a CT-17: selos nas listas do app ----

    @Test
    @DisplayName("T125 RQ-05 (CT-14): as próximas trazem confirmação, pedido pendente e o que seria aceito agora")
    void selosNasProximas() throws Exception {
        UUID confirmada = cenario.novaVisita(participacao, 2);
        UUID comPedido = cenario.novaVisita(participacao, 4);
        UUID livre = visita;
        enviar(mvc, "POST", confirmacao(confirmada), token, null).andExpect(status().isOk());
        enviar(mvc, "POST", pedido(comPedido), token, corpo("Motivo valido", null)).andExpect(status().isCreated());

        Map<String, Object> a = visitaDasProximas(confirmada);
        assertThat(a.get("presencaConfirmadaEm")).isNotNull();
        assertThat(a).containsEntry("podeConfirmar", false).containsEntry("podePedirReagendamento", true)
                .containsEntry("retiradaPendente", false);
        assertThat(a.get("pedidoPendente")).isNull();

        Map<String, Object> b = visitaDasProximas(comPedido);
        assertThat(b).containsEntry("podeConfirmar", true).containsEntry("podePedirReagendamento", false);
        assertThat(JsonPath.<Map<String, Object>>read(b, "$.pedidoPendente")).containsKeys("id", "motivo",
                "dataPreferida", "criadoEm").containsEntry("motivo", "Motivo valido");

        Map<String, Object> c = visitaDasProximas(livre);
        assertThat(c).containsEntry("podeConfirmar", true).containsEntry("podePedirReagendamento", true);
        assertThat(c.get("presencaConfirmadaEm")).isNull();
        assertThat(c.get("pedidoPendente")).isNull();
    }

    @Test
    @DisplayName("T125 RQ-05 (CT-14): com retirada pendente, os selos escondem as ações e o POST dá RETIRADA_PENDENTE")
    void retiradaPendenteEscondeAsAcoes() throws Exception {
        cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");

        Map<String, Object> item = visitaDasProximas(visita);
        assertThat(item).containsEntry("retiradaPendente", true).containsEntry("podeConfirmar", false)
                .containsEntry("podePedirReagendamento", false);

        // os selos e o 409 vêm da mesma regra: o botão escondido é a ação que o servidor recusaria
        enviar(mvc, "POST", confirmacao(visita), token, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RETIRADA_PENDENTE"));
        enviar(mvc, "POST", pedido(visita), token, corpo("Motivo valido", null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RETIRADA_PENDENTE"));
    }

    @Test
    @DisplayName("T125 RQ-08 (CT-15): no histórico os dois booleanos são false e não há pedido pendente")
    void historicoSemAcoes() throws Exception {
        cenario.novaVisita(participacao, LocalDateTime.of(hoje().minusDays(5), java.time.LocalTime.of(9, 0)),
                "REALIZADA");
        cenario.novaSolicitacao(participacao, "RETIRADA", null, "PENDENTE");

        enviar(mvc, "GET", "/api/me/visitas/historico", token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].podeConfirmar").value(false))
                .andExpect(jsonPath("$.conteudo[0].podePedirReagendamento").value(false))
                .andExpect(jsonPath("$.conteudo[0].pedidoPendente").value(nullValue()))
                .andExpect(jsonPath("$.conteudo[0].presencaConfirmadaEm").value(nullValue()))
                .andExpect(jsonPath("$.conteudo[0].retiradaPendente").value(true));
    }

    @Test
    @DisplayName("T125 RQ-07 (CT-16): o número de consultas das próximas não cresce com o número de visitas")
    void consultasNaoCrescemComAsVisitas() throws Exception {
        long comUma = consultasParaListar(1);

        for (int visitas : new int[] {10, 12}) {
            assertThat(consultasParaListar(visitas)).as("consultas com %d visitas (e pedidos) contra 1", visitas)
                    .isEqualTo(comUma);
        }
    }

    private long consultasParaListar(int visitas) throws Exception {
        Conta nova = cenario.novaConta(codificador.encode(SENHA));
        Participacao p = cenario.novaParticipacao(estudo, nova, "ATIVO");
        for (int i = 0; i < visitas; i++) {
            UUID v = cenario.novaVisita(p, i + 1);
            if (i % 2 == 0) {
                cenario.novaSolicitacao(p, "REAGENDAMENTO", v, "PENDENTE");
            }
        }
        String bearer = TokenDeTeste.bearer(mvc, nova.email(), SENHA);
        enviar(mvc, "GET", "/api/me/visitas/proximas", bearer, null).andExpect(status().isOk()); // aquece
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();
        enviar(mvc, "GET", "/api/me/visitas/proximas", bearer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(visitas)));
        return estatisticas.getPrepareStatementCount();
    }

    @Test
    @DisplayName("T125 RQ-07 (CT-17): duas pendentes na mesma visita (o banco não impede) não derrubam a lista")
    void pendentesDuplicadasUsamAMaisRecente() throws Exception {
        UUID antiga = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");
        UUID recente = cenario.novaSolicitacao(participacao, "REAGENDAMENTO", visita, "PENDENTE");
        cenario.definirCriacao(antiga, cenario.agora().minusDays(2));
        cenario.definirCriacao(recente, cenario.agora().minusDays(1));

        Map<String, Object> item = visitaDasProximas(visita);

        assertThat(JsonPath.<String>read(item, "$.pedidoPendente.id")).isEqualTo(recente.toString());
        assertThat(item).containsEntry("podePedirReagendamento", false);
    }
}
