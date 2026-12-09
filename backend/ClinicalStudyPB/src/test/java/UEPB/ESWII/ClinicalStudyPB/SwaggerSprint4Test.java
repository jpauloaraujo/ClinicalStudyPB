package UEPB.ESWII.ClinicalStudyPB;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Iterator;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import UEPB.ESWII.ClinicalStudyPB.ContratoOpenApiSprint4Test.Operacao;

/**
 * T125 (RQ-T125-10): o que a aplicação publica em {@code /v3/api-docs} (o Swagger, escrito pelas anotações do
 * controller) bate com o catálogo do contrato da Sprint 4 ({@code openapi-sprint4.yaml}). O {@code
 * ContratoOpenApiSprint4Test} compara o YAML com o catálogo e os caminhos com a API; faltava comparar as
 * <b>respostas documentadas no código</b> com o YAML. Sem as {@code @ApiResponses}, o Swagger só mostraria o 200.
 *
 * <p>Um PBI novo acrescenta a operação ao catálogo e este teste a cobre sem mudança.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class SwaggerSprint4Test {

    @Autowired
    private MockMvc mockMvc;

    private static JsonNode documento;

    @BeforeAll
    static void lerOSwagger(@Autowired MockMvc mockMvc) throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        documento = new ObjectMapper().readTree(json);
    }

    /**
     * Apenas as operações já publicadas pela API ({@code pendenteAte == null}). As operações futuras do contrato
     * entram aqui automaticamente assim que a task do controller remove a marca {@code pendenteAte}.
     */
    private static final java.util.List<Operacao> CATALOGO = ContratoOpenApiSprint4Test.CATALOGO.stream()
            .filter(operacao -> operacao.pendenteAte() == null)
            .toList();

    private static JsonNode operacao(Operacao esperada) {
        String[] partes = esperada.assinatura().split(" ", 2);
        return documento.get("paths").get(partes[1]).get(partes[0].toLowerCase());
    }

    private static Set<String> nomes(Iterator<String> iterador) {
        Set<String> nomes = new TreeSet<>();
        iterador.forEachRemaining(nomes::add);
        return nomes;
    }

    @ParameterizedTest(name = "T125 RQ-10 (CT-20): Swagger de {0} declara as mesmas respostas do contrato")
    @FieldSource("CATALOGO")
    void respostasDoSwaggerSaoAsDoContrato(Operacao esperada) {
        Set<String> doContrato = new TreeSet<>(esperada.erros());
        doContrato.add(esperada.sucesso());

        assertThat(nomes(operacao(esperada).get("responses").fieldNames())).isEqualTo(doContrato);
    }

    @ParameterizedTest(name = "T125 RQ-10 (CT-20): Swagger de {0} devolve o schema de sucesso do contrato")
    @FieldSource("CATALOGO")
    void schemaDeSucessoDoSwagger(Operacao esperada) {
        JsonNode conteudo = operacao(esperada).get("responses").get(esperada.sucesso()).get("content");
        if ("string".equals(esperada.schema())) {
            // T153: as exportações CSV devolvem um arquivo de texto, sem $ref (operações 13 e 14)
            assertThat(conteudo.get("text/csv").get("schema").get("type").asText()).isEqualTo("string");
            return;
        }
        JsonNode schema = conteudo.get("*/*").get("schema");
        boolean lista = esperada.schema().endsWith("[]");
        JsonNode alvo = lista ? schema.get("items") : schema;

        assertThat(schema.has("type") ? schema.get("type").asText() : "").isEqualTo(lista ? "array" : "");
        assertThat(alvo.get("$ref").asText()).endsWith("/" + esperada.schema().replace("[]", ""));
    }

    @ParameterizedTest(name = "T125 RQ-10 (CT-20): Swagger de {0} descreve os códigos de regra na ordem do contrato")
    @FieldSource("CATALOGO")
    void descricaoDoSwaggerTemOsCodigosNaOrdem(Operacao esperada) {
        String descricao = operacao(esperada).get("description").asText();
        int anterior = -1;
        for (String codigo : esperada.codigosNaOrdem()) {
            int posicao = descricao.indexOf("`" + codigo + "`");
            assertThat(posicao).as(codigo + " na descrição do Swagger, depois do código anterior")
                    .isGreaterThan(anterior);
            anterior = posicao;
        }
    }

    @ParameterizedTest(name = "T125 RQ-10 (CT-20): Swagger de {0} não recebe id de participante")
    @FieldSource("CATALOGO")
    void swaggerNaoRecebeIdDeParticipante(Operacao esperada) {
        JsonNode parametros = operacao(esperada).get("parameters");
        if (parametros != null) {
            parametros.forEach(p -> assertThat(p.get("name").asText())
                    .doesNotContain("participanteId", "participacaoId", "usuarioId"));
        }
    }
}
