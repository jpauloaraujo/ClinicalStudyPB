package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import UEPB.ESWII.ClinicalStudyPB.controller.dto.AtendimentoRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ContagemPendentesResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.EfetivacaoRetiradaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PaginaResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PainelEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.PedidoRetiradaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RecusaRequest;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.RelatorioEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.ResumoDoEstudoResponse;
import UEPB.ESWII.ClinicalStudyPB.controller.dto.SolicitacaoResponse;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoCandidato;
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
                    Set.of("401", "403", "404", "409"), codigosDaVisitaSeguidosDe("PRESENCA_JA_CONFIRMADA"), null),
            new Operacao("POST /api/me/visitas/{visitaAgendadaId}/pedidos-reagendamento", "201",
                    "MinhaSolicitacaoResponse", "PedidoReagendamentoRequest", Set.of("400", "401", "403", "404", "409"),
                    codigosDaVisitaSeguidosDe("PEDIDO_REAGENDAMENTO_PENDENTE", "MOTIVO_OBRIGATORIO",
                            "DATA_PREFERIDA_NO_PASSADO"),
                    null),
            new Operacao("GET /api/me/pedidos", "200", "MinhaSolicitacaoResponse[]", null, Set.of("401", "403"),
                    List.of(), null),
            // PBI-27 (T129; publicados na T131)
            new Operacao("GET /api/estudos/{estudoId}/solicitacoes", "200", "PaginaResponseSolicitacaoResponse", null,
                    Set.of("400", "401", "403", "404"), List.of("PARAMETRO_INVALIDO"), null),
            new Operacao("GET /api/estudos/{estudoId}/solicitacoes/pendentes", "200", "ContagemPendentesResponse",
                    null, Set.of("401", "403", "404"), List.of(), null),
            new Operacao("POST /api/solicitacoes/{solicitacaoId}/atendimento", "200", "SolicitacaoResponse",
                    "AtendimentoRequest", Set.of("400", "401", "403", "404", "409"),
                    List.of("TIPO_DE_SOLICITACAO_INCOMPATIVEL", "SOLICITACAO_JA_RESPONDIDA",
                            "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO", "PARTICIPANTE_RETIRADO",
                            "VISITA_NAO_ESTA_AGENDADA", "DATA_NO_PASSADO", "DATA_FORA_DA_JANELA"),
                    null),
            new Operacao("POST /api/solicitacoes/{solicitacaoId}/recusa", "200", "SolicitacaoResponse", "RecusaRequest",
                    Set.of("400", "401", "403", "404", "409"),
                    List.of("RETIRADA_NAO_PODE_SER_RECUSADA", "SOLICITACAO_JA_RESPONDIDA", "RESPOSTA_OBRIGATORIA"),
                    null),
            // PBI-28 (T136; publicados na T137 e na T138)
            new Operacao("POST /api/me/estudos/{estudoId}/pedido-retirada", "201", "MinhaSolicitacaoResponse",
                    "PedidoRetiradaRequest", Set.of("400", "401", "403", "404", "409"),
                    List.of("ESTUDO_ENCERRADO", "PARTICIPANTE_JA_RETIRADO", "PEDIDO_RETIRADA_PENDENTE",
                            "CIENCIA_OBRIGATORIA"),
                    null),
            new Operacao("POST /api/solicitacoes/{solicitacaoId}/retirada", "201", "RetiradaResponse",
                    "EfetivacaoRetiradaRequest", Set.of("400", "401", "403", "404", "409"),
                    List.of("TIPO_DE_SOLICITACAO_INCOMPATIVEL", "SOLICITACAO_JA_RESPONDIDA",
                            "PARTICIPANTE_JA_RETIRADO", "ESTUDO_ENCERRADO", "MOTIVO_OBRIGATORIO",
                            "DATA_RETIRADA_FUTURA"),
                    null),
            // PBI-29 (T143; publicados na T145)
            new Operacao("GET /api/estudos/{estudoId}/painel", "200", "PainelEstudoResponse", null,
                    Set.of("400", "401", "403", "404"), List.of(), null),
            new Operacao("GET /api/paineis/estudos", "200", "ResumoDoEstudoResponse[]", null, Set.of("401", "403"),
                    List.of(), null),
            // PBI-30 (T150; publicados na T153)
            new Operacao("GET /api/estudos/{estudoId}/relatorio", "200", "RelatorioEstudoResponse", null,
                    Set.of("400", "401", "403", "404"), List.of("PARAMETRO_INVALIDO", "RECURSO_NAO_ENCONTRADO"), "T153"),
            new Operacao("GET /api/estudos/{estudoId}/relatorio/recrutamento.csv", "200", "string", null,
                    Set.of("400", "401", "403", "404"), List.of("PARAMETRO_INVALIDO", "RECURSO_NAO_ENCONTRADO"), "T153"),
            new Operacao("GET /api/estudos/{estudoId}/relatorio/acompanhamento.csv", "200", "string", null,
                    Set.of("400", "401", "403", "404"), List.of("PARAMETRO_INVALIDO", "RECURSO_NAO_ENCONTRADO"), "T153"));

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

    private static Set<String> camposDoRecord(Class<? extends Record> tipo) {
        return Arrays.stream(tipo.getRecordComponents()).map(RecordComponent::getName)
                .collect(Collectors.toCollection(TreeSet::new));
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

        Map<String, Object> sucesso = CONTRATO.resposta(esperada.assinatura(), esperada.sucesso());
        if (esperada.schema().equals("string")) {
            // exportação CSV (T150): o corpo é texto, não JSON
            assertThat(mapa(mapa(sucesso.get("content")).get("text/csv")).get("schema")).isEqualTo(
                    Map.of("type", "string", "example", mapa(mapa(mapa(sucesso.get("content")).get("text/csv"))
                            .get("schema")).get("example")));
            return;
        }
        Map<String, Object> schema = mapa(json(sucesso).get("schema"));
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
    @DisplayName("T129 RQ-01/08: a listagem das solicitações declara filtros e paginação")
    void listagemDoEstudoDeclaraFiltrosEPaginacao() {
        List<?> parametros = (List<?>) CONTRATO.operacao("GET /api/estudos/{estudoId}/solicitacoes").get("parameters");
        Map<String, Map<String, Object>> porNome = parametros.stream()
                .map(p -> CONTRATO.resolver(mapa(p)))
                .collect(Collectors.toMap(p -> (String) p.get("name"), p -> p));

        assertThat(porNome.keySet()).containsExactlyInAnyOrder("estudoId", "tipo", "situacao", "pagina", "tamanho");
        assertThat(mapa(porNome.get("tipo").get("schema"))).containsEntry("$ref", referencia("TipoSolicitacao"));
        assertThat(mapa(porNome.get("situacao").get("schema"))).containsEntry("$ref",
                referencia("SituacaoSolicitacao"));
        assertThat(mapa(porNome.get("pagina").get("schema"))).containsEntry("default", 0).containsEntry("minimum", 0);
        assertThat(mapa(porNome.get("tamanho").get("schema"))).containsEntry("default", 20)
                .containsEntry("minimum", 1).containsEntry("maximum", 100);
    }

    @Test
    @DisplayName("T129 RQ-03: SolicitacaoResponse soma SolicitacaoBase e os campos da web, batendo com o record")
    void solicitacaoResponseDaWeb() {
        Map<String, Map<String, Object>> campos = CONTRATO.campos("SolicitacaoResponse");

        assertThat(campos.keySet()).containsExactlyInAnyOrderElementsOf(camposDoRecord(SolicitacaoResponse.class));
        assertThat(campos).doesNotContainKey("estudoTitulo");
        assertThat(CONTRATO.obrigatorios("SolicitacaoResponse")).containsExactlyInAnyOrder(
                "id", "tipo", "estudoId", "participacaoId", "participanteCodigo", "participanteNome", "situacao",
                "criadoEm");
        assertThat(campos.entrySet())
                .filteredOn(campo -> Boolean.TRUE.equals(campo.getValue().get("nullable")))
                .extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("visitaAgendadaId", "visitaNome", "dataHoraVisita", "dataHoraAtual",
                        "janelaInicio", "janelaFim", "motivo", "dataPreferida", "resposta", "respondidoPor",
                        "respondidoEm");
        assertThat(mapa(CONTRATO.schema("SolicitacaoResponse").get("example")).keySet())
                .containsExactlyInAnyOrderElementsOf(campos.keySet());
    }

    @Test
    @DisplayName("T129 RQ-01/06: PaginaResponseSolicitacaoResponse e ContagemPendentesResponse batem com os records")
    void paginaEContagemDasSolicitacoes() {
        Map<String, Map<String, Object>> pagina = CONTRATO.campos("PaginaResponseSolicitacaoResponse");
        assertThat(pagina.keySet()).containsExactlyInAnyOrderElementsOf(camposDoRecord(PaginaResponse.class));
        assertThat(CONTRATO.obrigatorios("PaginaResponseSolicitacaoResponse"))
                .containsExactlyInAnyOrderElementsOf(camposDoRecord(PaginaResponse.class));
        assertThat(mapa(pagina.get("conteudo").get("items")))
                .containsEntry("$ref", referencia("SolicitacaoResponse"));

        Map<String, Map<String, Object>> contagem = CONTRATO.campos("ContagemPendentesResponse");
        assertThat(contagem.keySet())
                .containsExactlyInAnyOrderElementsOf(camposDoRecord(ContagemPendentesResponse.class));
        assertThat(CONTRATO.obrigatorios("ContagemPendentesResponse"))
                .containsExactlyInAnyOrder("total", "reagendamento", "retirada");
        assertThat(mapa(CONTRATO.schema("ContagemPendentesResponse").get("example")).keySet())
                .containsExactlyInAnyOrder("total", "reagendamento", "retirada");
    }

    @Test
    @DisplayName("T129 RQ-02: AtendimentoRequest e RecusaRequest batem com os records e limites")
    void corposDeAtendimentoERecusa() {
        Map<String, Map<String, Object>> atendimento = CONTRATO.campos("AtendimentoRequest");
        assertThat(atendimento.keySet()).containsExactlyInAnyOrderElementsOf(camposDoRecord(AtendimentoRequest.class));
        assertThat(CONTRATO.obrigatorios("AtendimentoRequest")).containsExactly("dataHora");
        assertThat(atendimento.get("dataHora")).containsEntry("format", "date-time");
        assertThat(mapa(CONTRATO.schema("AtendimentoRequest").get("example")).keySet()).containsExactly("dataHora");

        Map<String, Map<String, Object>> recusa = CONTRATO.campos("RecusaRequest");
        assertThat(recusa.keySet()).containsExactlyInAnyOrderElementsOf(camposDoRecord(RecusaRequest.class));
        assertThat(CONTRATO.obrigatorios("RecusaRequest")).containsExactly("resposta");
        assertThat(recusa.get("resposta")).containsEntry("minLength", 5).containsEntry("maxLength", 500);
        assertThat(mapa(CONTRATO.schema("RecusaRequest").get("example")).keySet()).containsExactly("resposta");
    }

    @Test
    @DisplayName("T150 RQ-09: o contrato soma 14 operações; as 11 primeiras estão publicadas e as 3 do relatório esperam a T153")
    void contratoSoma14OperacoesComAsDoRelatorioPendentes() throws Exception {
        assertThat(CATALOGO).hasSize(14);
        assertThat(CATALOGO).filteredOn(o -> o.pendenteAte() != null).extracting(Operacao::assinatura)
                .containsExactlyInAnyOrder("GET /api/estudos/{estudoId}/relatorio",
                        "GET /api/estudos/{estudoId}/relatorio/recrutamento.csv",
                        "GET /api/estudos/{estudoId}/relatorio/acompanhamento.csv")
                .allSatisfy(assinatura -> assertThat(CATALOGO).filteredOn(o -> o.assinatura().equals(assinatura))
                        .extracting(Operacao::pendenteAte).containsExactly("T153"));
        assertThat(ContratoOpenApi.operacoesDaApi(mockMvc))
                .contains("GET /api/estudos/{estudoId}/painel", "GET /api/paineis/estudos");
    }

    @Test
    @DisplayName("T143 RQ-09: PainelEstudoResponse e os quatro blocos batem com os records, todos os campos obrigatórios")
    void painelDoEstudoBateComOsRecords() {
        Map<String, Class<? extends Record>> schemas = Map.of(
                "PainelEstudoResponse", PainelEstudoResponse.class,
                "CandidatosDoPainel", PainelEstudoResponse.CandidatosDoPainel.class,
                "ParticipantesDoPainel", PainelEstudoResponse.ParticipantesDoPainel.class,
                "VisitasDoPainel", PainelEstudoResponse.VisitasDoPainel.class,
                "PedidosDoPainel", PainelEstudoResponse.PedidosDoPainel.class);
        schemas.forEach((schema, record) -> {
            assertThat(CONTRATO.campos(schema).keySet()).as(schema).containsExactlyElementsOf(
                    Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toList());
            assertThat(CONTRATO.obrigatorios(schema)).as("obrigatórios de " + schema)
                    .containsExactlyInAnyOrderElementsOf(camposDoRecord(record));
            assertThat(mapa(CONTRATO.schema(schema).get("example")).keySet()).as("exemplo de " + schema)
                    .containsExactlyInAnyOrderElementsOf(camposDoRecord(record));
        });
        assertThat(mapa(CONTRATO.campos("PainelEstudoResponse").get("status")).get("$ref"))
                .isEqualTo("./openapi-sprint2.yaml#/components/schemas/StatusEstudo");
        assertThat(mapa(CONTRATO.campos("PainelEstudoResponse").get("candidatos")).get("$ref"))
                .isEqualTo(referencia("CandidatosDoPainel"));
    }

    /** {@code EM_AVALIACAO} vira {@code emAvaliacao}: o nome do campo do painel para cada situação. */
    private static String camelCase(Enum<?> valor) {
        String[] partes = valor.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder nome = new StringBuilder(partes[0]);
        for (int i = 1; i < partes.length; i++) {
            nome.append(Character.toUpperCase(partes[i].charAt(0))).append(partes[i].substring(1));
        }
        return nome.toString();
    }

    @Test
    @DisplayName("T143 RQ-01: os candidatos do painel têm uma contagem para cada situação de SituacaoCandidato")
    void candidatosDoPainelTemAsSeisSituacoes() {
        Set<String> situacoes = Arrays.stream(SituacaoCandidato.values())
                .map(ContratoOpenApiSprint4Test::camelCase)
                .collect(Collectors.toCollection(TreeSet::new));
        Set<String> campos = new TreeSet<>(CONTRATO.campos("CandidatosDoPainel").keySet());
        campos.remove("total");

        assertThat(campos).isEqualTo(situacoes);
    }

    @Test
    @DisplayName("T143 RQ-01/02/03/04/05: o exemplo do painel é o do estudo de demonstração e respeita as fórmulas")
    void exemploDoPainelRespeitaAsFormulas() {
        Map<String, Object> exemplo = mapa(CONTRATO.schema("PainelEstudoResponse").get("example"));
        Map<String, Object> candidatos = mapa(exemplo.get("candidatos"));
        Map<String, Object> participantes = mapa(exemplo.get("participantes"));
        Map<String, Object> visitas = mapa(exemplo.get("visitas"));

        long somaDasSituacoes = candidatos.entrySet().stream().filter(e -> !e.getKey().equals("total"))
                .mapToLong(e -> ((Number) e.getValue()).longValue()).sum();
        assertThat(somaDasSituacoes).isEqualTo(((Number) candidatos.get("total")).longValue());
        assertThat(participantes).containsEntry("ativos", 4).containsEntry("retirados", 1).containsEntry("limite", 8)
                .containsEntry("vagasRestantes", 3);
        assertThat(visitas).containsEntry("realizadas", 1).containsEntry("pendentes", 5).containsEntry("atrasadas", 1)
                .containsEntry("naoAgendadas", 5).containsEntry("ausentes", 0).containsEntry("canceladas", 1)
                .containsEntry("presencasConfirmadasProximos7Dias", 0);
        assertThat(mapa(exemplo.get("pedidos"))).containsEntry("reagendamentoPendentes", 2)
                .containsEntry("retiradaPendentes", 1);

        assertThat(PainelEstudoResponse.ParticipantesDoPainel.de(4, 1, 8).vagasRestantes()).isEqualTo(3);
        assertThat(PainelEstudoResponse.ParticipantesDoPainel.de(5, 2, 6).vagasRestantes()).isZero();
        assertThat(PainelEstudoResponse.CandidatosDoPainel.de(Map.of(SituacaoCandidato.INCLUIDO, 5L,
                SituacaoCandidato.NAO_ELEGIVEL, 2L)).total()).isEqualTo(7);
    }

    @Test
    @DisplayName("T143 RQ-06/09: ResumoDoEstudoResponse bate com o record e a lista documenta a ordem")
    void resumoDosEstudosBateComORecord() {
        assertThat(CONTRATO.campos("ResumoDoEstudoResponse").keySet()).containsExactlyElementsOf(
                Arrays.stream(ResumoDoEstudoResponse.class.getRecordComponents()).map(RecordComponent::getName)
                        .toList());
        assertThat(CONTRATO.obrigatorios("ResumoDoEstudoResponse"))
                .containsExactlyInAnyOrderElementsOf(camposDoRecord(ResumoDoEstudoResponse.class));
        assertThat(mapa(CONTRATO.schema("ResumoDoEstudoResponse").get("example")).keySet())
                .containsExactlyInAnyOrderElementsOf(camposDoRecord(ResumoDoEstudoResponse.class));
        assertThat((String) CONTRATO.operacao("GET /api/paineis/estudos").get("description"))
                .contains("visitasAtrasadas + pedidosPendentes").contains("decrescente").contains("título");
        assertThat((String) CONTRATO.operacao("GET /api/estudos/{estudoId}/painel").get("description"))
                .contains("geradoEm").contains("RECURSO_NAO_ENCONTRADO");
    }

    @Test
    @DisplayName("T136 RQ-07: PedidoRetiradaRequest tem ciência obrigatória, motivo opcional de até 500 e exemplo")
    void pedidoDeRetirada() {
        Map<String, Map<String, Object>> campos = CONTRATO.campos("PedidoRetiradaRequest");

        // T137: o schema bate com o record que a API recebe (nomes e ordem)
        assertThat(campos.keySet()).containsExactlyElementsOf(
                Arrays.stream(PedidoRetiradaRequest.class.getRecordComponents()).map(RecordComponent::getName).toList());
        assertThat(campos.keySet()).containsExactly("cienteDosEfeitos", "motivo");
        assertThat(CONTRATO.obrigatorios("PedidoRetiradaRequest")).containsExactly("cienteDosEfeitos");
        assertThat(campos.get("cienteDosEfeitos")).containsEntry("type", "boolean");
        assertThat(campos.get("motivo")).containsEntry("maxLength", 500).containsEntry("nullable", true)
                .doesNotContainKey("minLength");
        assertThat(mapa(CONTRATO.schema("PedidoRetiradaRequest").get("example")).keySet())
                .containsExactly("cienteDosEfeitos", "motivo");
    }

    @Test
    @DisplayName("T136 RQ-07: EfetivacaoRetiradaRequest não aceita solicitante e exige motivo e data da retirada")
    void efetivacaoDaRetirada() {
        Map<String, Map<String, Object>> campos = CONTRATO.campos("EfetivacaoRetiradaRequest");

        assertThat(campos.keySet()).containsExactly("motivo", "dataRetirada");
        assertThat(CONTRATO.obrigatorios("EfetivacaoRetiradaRequest")).containsExactlyInAnyOrder("motivo", "dataRetirada");
        assertThat(campos.get("motivo")).containsEntry("minLength", 5).containsEntry("maxLength", 500);
        assertThat(campos.get("dataRetirada")).containsEntry("format", "date");
        assertThat(mapa(CONTRATO.schema("EfetivacaoRetiradaRequest").get("example")).keySet())
                .containsExactly("motivo", "dataRetirada");
    }

    @Test
    @DisplayName("T136 RQ-07: a efetivação responde com o RetiradaResponse da Sprint 3 e só o coordenador a usa")
    void efetivacaoResponde201ComARetiradaDaSprint3() {
        Map<String, Object> operacao = CONTRATO.operacao("POST /api/solicitacoes/{solicitacaoId}/retirada");

        assertThat((String) mapa(json(CONTRATO.resposta("POST /api/solicitacoes/{solicitacaoId}/retirada", "201"))
                .get("schema")).get("$ref")).isEqualTo("./openapi-sprint3.yaml#/components/schemas/RetiradaResponse");
        assertThat((String) operacao.get("description")).contains("PARTICIPANTE").contains("COORDENADOR")
                .contains("participante retirado").contains("retirada do estudo");
        assertThat((String) CONTRATO.operacao("POST /api/me/estudos/{estudoId}/pedido-retirada").get("description"))
                .contains("não muda a participação nem as visitas").contains("opcional");
    }

    @Test
    @DisplayName("T137 RQ-06: o pedido de retirada está publicado na API, com o Swagger igual ao contrato")
    void pedidoDeRetiradaPublicadoNaApi() throws Exception {
        assertThat(ContratoOpenApi.operacoesDaApi(mockMvc)).contains("POST /api/me/estudos/{estudoId}/pedido-retirada");
    }

    @Test
    @DisplayName("T138 RQ-10: a efetivação da retirada está publicada na API, com o Swagger igual ao contrato")
    void efetivacaoDaRetiradaPublicadaNaApi() throws Exception {
        assertThat(ContratoOpenApi.operacoesDaApi(mockMvc)).contains("POST /api/solicitacoes/{solicitacaoId}/retirada");
    }

    @Test
    @DisplayName("T138 RQ-02/03: o schema EfetivacaoRetiradaRequest bate com o record da API, que não tem solicitante")
    void efetivacaoDaRetiradaBateComORecord() {
        assertThat(CONTRATO.campos("EfetivacaoRetiradaRequest").keySet()).containsExactlyElementsOf(
                Arrays.stream(EfetivacaoRetiradaRequest.class.getRecordComponents()).map(RecordComponent::getName)
                        .toList());
        assertThat(EfetivacaoRetiradaRequest.class.getRecordComponents()).extracting(RecordComponent::getName)
                .doesNotContain("solicitante");
    }

    @Test
    @DisplayName("T131 RQ-07: as quatro operações do atendimento estão publicadas na API")
    void operacoesDoAtendimentoPublicadasNaApi() throws Exception {
        Set<String> daT131 = Set.of(
                "GET /api/estudos/{estudoId}/solicitacoes",
                "GET /api/estudos/{estudoId}/solicitacoes/pendentes",
                "POST /api/solicitacoes/{solicitacaoId}/atendimento",
                "POST /api/solicitacoes/{solicitacaoId}/recusa");
        assertThat(ContratoOpenApi.operacoesDaApi(mockMvc)).containsAll(daT131);
    }

    @Test
    @DisplayName("T150 RQ-01/02/03/07: RelatorioEstudoResponse e os blocos batem com os records, na ordem, com exemplo")
    void relatorioBateComOsRecords() {
        Map<String, Class<? extends Record>> schemas = new java.util.LinkedHashMap<>();
        schemas.put("RelatorioEstudoResponse", RelatorioEstudoResponse.class);
        schemas.put("CabecalhoDoRelatorio", RelatorioEstudoResponse.Cabecalho.class);
        schemas.put("RecrutamentoDoRelatorio", RelatorioEstudoResponse.Recrutamento.class);
        schemas.put("CriterioDeInelegibilidade", RelatorioEstudoResponse.CriterioDeInelegibilidade.class);
        schemas.put("AcompanhamentoDoRelatorio", RelatorioEstudoResponse.Acompanhamento.class);
        schemas.put("VisitaDoRelatorio", RelatorioEstudoResponse.VisitaDoRelatorio.class);
        schemas.put("TotaisDeVisitasDoRelatorio", RelatorioEstudoResponse.TotaisDeVisitas.class);
        schemas.put("RetiradaDoRelatorio", RelatorioEstudoResponse.RetiradaDoRelatorio.class);
        schemas.put("PedidosDoRelatorio", RelatorioEstudoResponse.PedidosDoRelatorio.class);
        schemas.put("SituacoesDePedidoDoRelatorio", RelatorioEstudoResponse.SituacoesDePedido.class);
        schemas.forEach((schema, record) -> {
            assertThat(CONTRATO.campos(schema).keySet()).as(schema).containsExactlyElementsOf(
                    Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toList());
            assertThat(CONTRATO.obrigatorios(schema)).as("obrigatórios de " + schema)
                    .containsExactlyInAnyOrderElementsOf(camposDoRecord(record));
            assertThat(mapa(CONTRATO.schema(schema).get("example")).keySet()).as("exemplo de " + schema)
                    .containsExactlyInAnyOrderElementsOf(camposDoRecord(record));
        });
    }

    @Test
    @DisplayName("T150 RQ-01/04/05: o cabeçalho tem período nulo sem filtro, aviso fixo e o exemplo do estudo de demonstração")
    void cabecalhoDoRelatorio() {
        Map<String, Map<String, Object>> campos = CONTRATO.campos("CabecalhoDoRelatorio");
        assertThat(campos.get("periodoDe")).containsEntry("format", "date").containsEntry("nullable", true);
        assertThat(campos.get("periodoAte")).containsEntry("format", "date").containsEntry("nullable", true);
        assertThat(campos.get("geradoEm")).containsEntry("format", "date-time");
        assertThat(mapa(CONTRATO.schema("CabecalhoDoRelatorio").get("example")))
                .containsEntry("aviso", RelatorioEstudoResponse.AVISO_DADOS_FICTICIOS)
                .containsEntry("periodoDe", null).containsEntry("periodoAte", null);
        assertThat(mapa(CONTRATO.campos("CabecalhoDoRelatorio").get("status")).get("$ref"))
                .isEqualTo("./openapi-sprint2.yaml#/components/schemas/StatusEstudo");
    }

    @Test
    @DisplayName("T150 RQ-02/03: o exemplo do relatório respeita as fórmulas do funil, os totais e a taxa")
    void exemploDoRelatorioRespeitaAsFormulas() {
        Map<String, Object> exemplo = mapa(CONTRATO.schema("RelatorioEstudoResponse").get("example"));
        Map<String, Object> recrutamento = mapa(exemplo.get("recrutamento"));
        long[] funil = Stream.of("cadastrados", "avaliados", "elegiveis", "comConsentimento", "incluidos")
                .mapToLong(campo -> ((Number) recrutamento.get(campo)).longValue()).toArray();
        // sem período o funil é decrescente
        for (int i = 1; i < funil.length; i++) {
            assertThat(funil[i]).isLessThanOrEqualTo(funil[i - 1]);
        }

        Map<String, Object> acompanhamento = mapa(exemplo.get("acompanhamento"));
        Map<String, Object> totais = mapa(acompanhamento.get("totais"));
        long realizadas = ((Number) totais.get("realizadas")).longValue();
        long ausentes = ((Number) totais.get("ausentes")).longValue();
        assertThat(acompanhamento.get("taxaComparecimento"))
                .isEqualTo((int) Math.round(100.0 * realizadas / (realizadas + ausentes)));
        // os totais do exemplo são os visitas.* do painel de demonstração
        Map<String, Object> painel = mapa(mapa(CONTRATO.schema("PainelEstudoResponse").get("example")).get("visitas"));
        totais.forEach((campo, valor) -> assertThat(valor).as(campo).isEqualTo(painel.get(campo)));
    }

    @Test
    @DisplayName("T150 RQ-07: nenhum schema do relatório tem campo de nome de participante")
    void relatorioNaoTemNomeDeParticipante() {
        Set<String> campos = new TreeSet<>();
        for (String schema : List.of("RelatorioEstudoResponse", "CabecalhoDoRelatorio", "RecrutamentoDoRelatorio",
                "CriterioDeInelegibilidade", "AcompanhamentoDoRelatorio", "VisitaDoRelatorio",
                "TotaisDeVisitasDoRelatorio", "RetiradaDoRelatorio", "PedidosDoRelatorio",
                "SituacoesDePedidoDoRelatorio")) {
            campos.addAll(CONTRATO.campos(schema).keySet());
        }
        // "nome" sozinho é o nome da visita prevista; nome de pessoa é "participanteNome" ou "nomeFicticio"
        assertThat(campos).contains("participanteCodigo").doesNotContain("participanteNome", "nomeFicticio");
        assertThat(CONTRATO.campos("RetiradaDoRelatorio").keySet())
                .containsExactly("participanteCodigo", "dataRetirada", "motivo", "solicitante");
    }

    @Test
    @DisplayName("T150 RQ-04/06/09: as três operações do relatório têm de, ate e id; os CSV declaram text/csv e o nome do arquivo")
    void operacoesDoRelatorio() {
        for (String assinatura : List.of("GET /api/estudos/{estudoId}/relatorio",
                "GET /api/estudos/{estudoId}/relatorio/recrutamento.csv",
                "GET /api/estudos/{estudoId}/relatorio/acompanhamento.csv")) {
            List<?> parametros = (List<?>) CONTRATO.operacao(assinatura).get("parameters");
            Map<String, Map<String, Object>> porNome = parametros.stream().map(p -> CONTRATO.resolver(mapa(p)))
                    .collect(Collectors.toMap(p -> (String) p.get("name"), p -> p));
            assertThat(porNome.keySet()).as(assinatura).containsExactlyInAnyOrder("estudoId", "de", "ate");
            assertThat(porNome.get("de")).containsEntry("required", false);
            assertThat(porNome.get("ate")).containsEntry("required", false);
            assertThat(mapa(porNome.get("de").get("schema"))).containsEntry("format", "date");
            assertThat(mapa(porNome.get("ate").get("schema"))).containsEntry("format", "date");
            assertThat((String) CONTRATO.operacao(assinatura).get("description")).contains("`de`").contains("`ate`")
                    .contains("conteudo-do-relatorio.md").contains("nunca traz o nome do participante");
        }
        for (String csv : List.of("recrutamento", "acompanhamento")) {
            String assinatura = "GET /api/estudos/{estudoId}/relatorio/" + csv + ".csv";
            Map<String, Object> sucesso = CONTRATO.resposta(assinatura, "200");
            assertThat(mapa(sucesso.get("content"))).containsOnlyKeys("text/csv");
            assertThat(mapa(mapa(sucesso.get("headers")).get("Content-Disposition")).get("description").toString())
                    .contains("relatorio-" + csv + "-");
            // o erro das rotas CSV continua em JSON
            assertThat(mapa(mapa(CONTRATO.resposta(assinatura, "404").get("content"))).containsKey("application/json"))
                    .isTrue();
        }
        assertThat((String) CONTRATO.operacao("GET /api/estudos/{estudoId}/relatorio/recrutamento.csv")
                .get("description")).contains("seção; item; quantidade").contains("BOM");
        assertThat((String) CONTRATO.operacao("GET /api/estudos/{estudoId}/relatorio/acompanhamento.csv")
                .get("description")).contains("visita; realizadas; ausentes; canceladas; pendentes; atrasadas; não agendadas");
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
