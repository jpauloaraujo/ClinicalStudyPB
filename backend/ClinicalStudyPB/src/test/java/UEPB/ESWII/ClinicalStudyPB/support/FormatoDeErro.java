package UEPB.ESWII.ClinicalStudyPB.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * Confere o formato único de erro da API (Sprint 2, {@code ApiExceptionHandler}): {@code status}, {@code codigo},
 * {@code codigoRegra}, {@code mensagem}, {@code erro} e {@code errosCampo}, sem vazar pilha, nome de classe nem SQL
 * (T127). Um ponto só para todos os testes de endpoint do RF19 (e das próximas sprints).
 */
public final class FormatoDeErro {

    private static final String[] VAZAMENTOS = {"Exception", "org.springframework", "org.hibernate", "jakarta.",
            "java.lang", "SELECT ", "INSERT ", "at UEPB."};

    private FormatoDeErro() {
    }

    /** Erro de regra ou de validação, com o código esperado. */
    public static void conferir(ResultActions resposta, int status, String codigo) throws Exception {
        resposta.andExpect(status().is(status))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.codigoRegra").value(codigo))
                .andExpect(jsonPath("$.mensagem").isNotEmpty())
                .andExpect(jsonPath("$.erro").isNotEmpty())
                .andExpect(jsonPath("$.errosCampo").isArray())
                .andExpect(jsonPath("$").value(not(hasKey("trace"))));
        semVazamento(resposta);
    }

    /** O corpo (se houver) não traz pilha, classe de exceção nem SQL. O 401 do Spring Security pode vir sem corpo. */
    public static void semVazamento(ResultActions resposta) throws Exception {
        String corpo = resposta.andReturn().getResponse().getContentAsString();
        for (String marca : VAZAMENTOS) {
            assertThat(corpo).as("o corpo do erro não pode conter '%s'", marca).doesNotContain(marca);
        }
    }

    /** Lê o código do corpo de uma resposta já feita; nulo se não há corpo JSON. */
    public static String codigoDe(ResultActions resposta) throws Exception {
        String corpo = resposta.andReturn().getResponse().getContentAsString();
        return corpo.isBlank() ? null : JsonPath.read(corpo, "$.codigo");
    }
}
