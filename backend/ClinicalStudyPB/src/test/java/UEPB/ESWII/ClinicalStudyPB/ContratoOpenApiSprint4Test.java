package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import UEPB.ESWII.ClinicalStudyPB.support.ContratoOpenApi;

/**
 * T123: contrato da Sprint 4 ({@code docs/api/openapi-sprint4.yaml}). As expectativas ficam no {@link #CATALOGO}; os
 * testes percorrem o catálogo.
 *
 * <p><b>Como um PBI estende o contrato:</b>
 * <ol>
 * <li>acrescente no YAML só os caminhos e schemas da própria fatia, reutilizando {@code Erro}, as respostas e os enums;
 * <li>acrescente uma entrada no catálogo, com {@code pendenteAte} igual à task que publica o endpoint;
 * <li>na task do endpoint, troque {@code pendenteAte} por {@code null} (o teste das pendências cobra) e compare os
 * schemas novos com os records usando {@link ContratoOpenApi#campos(String)};
 * <li>rode {@code npm run api:tipos} na web e no app.
 * </ol>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ContratoOpenApiSprint4Test {

    private static final Path DOCS_API = Path.of("..", "..", "docs", "api");
    private static final ContratoOpenApi CONTRATO = new ContratoOpenApi(DOCS_API.resolve("openapi-sprint4.yaml"));

    /** Regex dos caminhos da Sprint 4 (convenções, seção 2). Já cobre os 14 endpoints da sprint. */
    private static final Pattern SPRINT4 = Pattern.compile(
            "^/api/(solicitacoes/.*|paineis/.*|me/(pedidos|visitas/\\{visitaAgendadaId}/.*|estudos/\\{estudoId}/pedido-retirada)"
                    + "|estudos/\\{estudoId}/(solicitacoes(/.*)?|painel|relatorio(/.*)?))$");

    /**
     * O que se espera de uma operação do contrato.
     *
     * @param assinatura    {@code "MÉTODO /caminho"}
     * @param sucesso       código HTTP de sucesso
     * @param schema        schema do corpo de sucesso; com sufixo {@code []}, uma lista dele
     * @param corpo         schema do corpo da requisição; {@code null} quando a operação não tem corpo
     * @param erros         códigos HTTP de erro, e só eles
     * @param codigosNaOrdem códigos de regra, na ordem em que o serviço os verifica
     * @param pendenteAte   task que publica o endpoint; {@code null} quando a API já o publica
     */
    record Operacao(String assinatura, String sucesso, String schema, String corpo, Set<String> erros,
            List<String> codigosNaOrdem, String pendenteAte) {

        @Override
        public String toString() {
            return assinatura;
        }
    }

    /** Verificações comuns à confirmação e ao pedido de reagendamento (regras 1 e 2). */
    private static final List<String> CODIGOS_DA_VISITA = List.of("VISITA_NAO_ESTA_AGENDADA", "VISITA_JA_OCORREU",
            "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", "PARTICIPANTE_RETIRADO", "RETIRADA_PENDENTE");

    private static List<String> codigosDaVisitaSeguidosDe(String... proximos) {
        return Stream.concat(CODIGOS_DA_VISITA.stream(), Stream.of(proximos)).toList();
    }

    static final List<Operacao> CATALOGO = List.of(
            // PBI-26 (T123)
            new Operacao("POST /api/me/visitas/{visitaAgendadaId}/confirmacao", "200", "MinhaVisitaResponse", null,
                    Set.of("401", "403", "404", "409"), codigosDaVisitaSeguidosDe("PRESENCA_JA_CONFIRMADA"), "T125"),
            new Operacao("POST /api/me/visitas/{visitaAgendadaId}/pedidos-reagendamento", "201",
                    "MinhaSolicitacaoResponse", "PedidoReagendamentoRequest", Set.of("400", "401", "403", "404", "409"),
                    codigosDaVisitaSeguidosDe("PEDIDO_REAGENDAMENTO_PENDENTE", "MOTIVO_OBRIGATORIO",
                            "DATA_PREFERIDA_NO_PASSADO"),
                    "T125"),
            new Operacao("GET /api/me/pedidos", "200", "MinhaSolicitacaoResponse[]", null, Set.of("401", "403"),
                    List.of(), "T125"));

    @Autowired
    private MockMvc mockMvc;

    private static Set<String> assinaturas(Stream<Operacao> operacoes) {
        return operacoes.map(Operacao::assinatura).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String caminhoDe(String assinatura) {
        return assinatura.substring(assinatura.indexOf(' ') + 1);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    /** O conteúdo {@code application/json} de um corpo de requisição ou de resposta. */
    private static Map<String, Object> json(Map<String, Object> corpo) {
        return mapa(mapa(corpo.get("content")).get("application/json"));
    }

    private static String referencia(String schema) {
        return "#/components/schemas/" + schema;
    }

    @Test
    @DisplayName("T123 RQ-09 (CT-01): o contrato tem exatamente as operações do catálogo")
    void contratoTemExatamenteAsOperacoesDoCatalogo() {
        assertThat(CONTRATO.operacoes()).isEqualTo(assinaturas(CATALOGO.stream()));
    }

    @Test
    @DisplayName("T123 RQ-08/09 (CT-02): todo caminho do contrato é da Sprint 4 e não é capturado pela Sprint 3")
    void caminhosDoContratoSaoSoDaSprint4() {
        assertThat(CONTRATO.operacoes()).isNotEmpty().allSatisfy(operacao -> {
            assertThat(SPRINT4.matcher(caminhoDe(operacao)).matches()).as(operacao + " no regex da Sprint 4").isTrue();
            assertThat(ContratoOpenApiSprint3Test.SPRINT3.matcher(caminhoDe(operacao)).matches())
                    .as(operacao + " no regex da Sprint 3").isFalse();
        });
    }

    @ParameterizedTest(name = "T123 RQ-02/03/04/09 (CT-03): {0} declara as respostas e o schema de sucesso previstos")
    @FieldSource("CATALOGO")
    void operacaoDeclaraAsRespostas(Operacao esperada) {
        Set<String> todas = new TreeSet<>(esperada.erros());
        todas.add(esperada.sucesso());
        assertThat(CONTRATO.respostas(esperada.assinatura())).isEqualTo(todas).contains("401", "403");

        Map<String, Object> schema = mapa(json(CONTRATO.resposta(esperada.assinatura(), esperada.sucesso()))
                .get("schema"));
        if (esperada.schema().endsWith("[]")) {
            assertThat(schema.get("type")).isEqualTo("array");
            schema = mapa(schema.get("items"));
        }
        // a referência pode apontar para outro arquivo (MinhaVisitaResponse mora no contrato da Sprint 3)
        assertThat((String) schema.get("$ref")).endsWith(referencia(esperada.schema().replace("[]", "")));
    }

    @ParameterizedTest(name = "T123 RQ-06 (CT-04): {0} documenta os códigos na ordem e exemplifica cada erro")
    @FieldSource("CATALOGO")
    void operacaoDocumentaOsCodigosEOsExemplos(Operacao esperada) {
        String descricao = (String) CONTRATO.operacao(esperada.assinatura()).get("description");
        assertThat(descricao).as("descrição de " + esperada).isNotBlank();
        int anterior = -1;
        for (String codigo : esperada.codigosNaOrdem()) {
            // entre crases: RETIRADA_PENDENTE não se confunde com um código que o contenha
            int posicao = descricao.indexOf("`" + codigo + "`");
            assertThat(posicao).as(codigo + " descrito, e depois do código anterior").isGreaterThan(anterior);
            anterior = posicao;
        }
        for (String erro : esperada.erros()) {
            Map<String, Object> exemplo = mapa(json(CONTRATO.resposta(esperada.assinatura(), erro)).get("example"));
            assertThat(exemplo).as("exemplo do " + erro).isNotNull().containsKey("erro");
            if (erro.equals("409")) {
                assertThat(esperada.codigosNaOrdem()).as("codigo do exemplo do 409").contains((String) exemplo.get("codigo"));
            }
        }
    }

    @Test
    @DisplayName("T123 RQ-01/02 (CT-05): toda referência do contrato resolve, inclusive a do contrato da Sprint 3")
    void referenciasResolvem() {
        assertThat(CONTRATO.referenciasQuebradas()).isEmpty();
    }

    @Test
    @DisplayName("T123 RQ-01 (CT-06): OpenAPI 3 com bearerAuth e o mesmo schema de erro da Sprint 3")
    void formatoGeralEErroIguaisAosDaSprint3() {
        assertThat((String) CONTRATO.raiz().get("openapi")).startsWith("3.");
        assertThat(CONTRATO.raiz().get("security")).isEqualTo(List.of(Map.of("bearerAuth", List.of())));
        assertThat(mapa(mapa(CONTRATO.raiz().get("components")).get("securitySchemes"))).containsKey("bearerAuth");

        ContratoOpenApi sprint3 = new ContratoOpenApi(DOCS_API.resolve("openapi-sprint3.yaml"));
        assertThat(CONTRATO.schema("Erro")).isEqualTo(sprint3.schema("Erro"));
    }

    @Test
    @DisplayName("T123 RQ-05 (CT-07): PedidoReagendamentoRequest com campos, limites e exemplo")
    void pedidoDeReagendamento() {
        Map<String, Map<String, Object>> campos = CONTRATO.campos("PedidoReagendamentoRequest");

        assertThat(campos.keySet()).containsExactly("motivo", "dataPreferida");
        assertThat(CONTRATO.obrigatorios("PedidoReagendamentoRequest")).containsExactly("motivo");
        assertThat(campos.get("motivo")).containsEntry("minLength", 5).containsEntry("maxLength", 500);
        assertThat(campos.get("dataPreferida")).containsEntry("format", "date").containsEntry("nullable", true);
        assertThat(mapa(CONTRATO.schema("PedidoReagendamentoRequest").get("example")).keySet())
                .containsExactly("motivo", "dataPreferida");
    }

    @Test
    @DisplayName("T123 RQ-05 (CT-07): MinhaSolicitacaoResponse soma SolicitacaoBase e o título do estudo")
    void respostaDoPedido() {
        String[] campos = {"id", "tipo", "estudoId", "estudoTitulo", "visitaAgendadaId", "visitaNome",
                "dataHoraVisita", "motivo", "dataPreferida", "situacao", "resposta", "criadoEm", "respondidoEm"};

        assertThat(CONTRATO.campos("MinhaSolicitacaoResponse").keySet()).containsExactlyInAnyOrder(campos);
        assertThat(CONTRATO.obrigatorios("MinhaSolicitacaoResponse"))
                .containsExactlyInAnyOrder("id", "tipo", "estudoId", "estudoTitulo", "situacao", "criadoEm");
        assertThat(CONTRATO.campos("MinhaSolicitacaoResponse").entrySet())
                .filteredOn(campo -> Boolean.TRUE.equals(campo.getValue().get("nullable")))
                .extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("visitaAgendadaId", "visitaNome", "dataHoraVisita", "motivo",
                        "dataPreferida", "resposta", "respondidoEm");
        assertThat(CONTRATO.campos("MinhaSolicitacaoResponse").get("motivo")).containsEntry("maxLength", 500);
        assertThat(CONTRATO.campos("MinhaSolicitacaoResponse").get("resposta")).containsEntry("maxLength", 500);
        // a base é o que a web reaproveita na T129: não pode trazer o campo que é só do app
        assertThat(CONTRATO.campos("SolicitacaoBase")).doesNotContainKey("estudoTitulo");
        assertThat(mapa(CONTRATO.schema("MinhaSolicitacaoResponse").get("example")).keySet())
                .containsExactlyInAnyOrder(campos);
        assertThat(CONTRATO.schema("TipoSolicitacao").get("enum")).isEqualTo(List.of("REAGENDAMENTO", "RETIRADA"));
        assertThat(CONTRATO.schema("SituacaoSolicitacao").get("enum"))
                .isEqualTo(List.of("PENDENTE", "ATENDIDA", "RECUSADA"));
    }

    @ParameterizedTest(name = "T123 RQ-02/03/04 (CT-08): {0} tem o corpo previsto e não recebe id de participante")
    @FieldSource("CATALOGO")
    void corpoEParametrosDaOperacao(Operacao esperada) {
        Map<String, Object> operacao = CONTRATO.operacao(esperada.assinatura());
        if (esperada.corpo() == null) {
            assertThat(operacao).doesNotContainKey("requestBody");
        } else {
            Map<String, Object> corpo = mapa(operacao.get("requestBody"));
            assertThat(corpo).containsEntry("required", true);
            assertThat(mapa(json(corpo).get("schema")).get("$ref")).isEqualTo(referencia(esperada.corpo()));
        }
        List<?> parametros = operacao.get("parameters") instanceof List<?> lista ? lista : List.of();
        assertThat(parametros).extracting(p -> CONTRATO.resolver(mapa(p)).get("name"))
                .doesNotContain("participanteId", "participacaoId", "usuarioId");
    }

    @Test
    @DisplayName("T123 RQ-04: a lista dos pedidos documenta a ordem dos mais recentes primeiro")
    void listaDosPedidosDocumentaAOrdem() {
        assertThat((String) CONTRATO.operacao("GET /api/me/pedidos").get("description"))
                .contains("mais recentes primeiro");
    }

    @Test
    @DisplayName("T123 RQ-09 (CT-09): todo endpoint da Sprint 4 que a API publicar está no contrato")
    void apiNaoTemEndpointDaSprint4ForaDoContrato() throws Exception {
        Set<String> faltandoNoContrato = ContratoOpenApi.operacoesDaApi(mockMvc).stream()
                .filter(operacao -> SPRINT4.matcher(caminhoDe(operacao)).matches())
                .collect(Collectors.toCollection(TreeSet::new));
        faltandoNoContrato.removeAll(CONTRATO.operacoes());

        assertThat(faltandoNoContrato).as("operações da API que o contrato não descreve").isEmpty();
    }

    @Disabled("T125")
    @Test
    @DisplayName("T123 RQ-09 (CT-10): o contrato não promete endpoint inexistente")
    void contratoNaoPrometeEndpointInexistente() throws Exception {
        Set<String> faltandoNaApi = assinaturas(CATALOGO.stream().filter(o -> o.pendenteAte() == null));
        faltandoNaApi.removeAll(ContratoOpenApi.operacoesDaApi(mockMvc));

        assertThat(faltandoNaApi).as("operações do contrato que a API não tem").isEmpty();
    }

    @Test
    @DisplayName("T123 (CT-11): operação marcada como pendente ainda não existe na API")
    void pendenciasAindaNaoForamPublicadas() throws Exception {
        Set<String> publicadas = assinaturas(CATALOGO.stream().filter(o -> o.pendenteAte() != null));
        publicadas.retainAll(ContratoOpenApi.operacoesDaApi(mockMvc));

        assertThat(publicadas).as("já publicadas: troque pendenteAte por null no catálogo").isEmpty();
    }
}
