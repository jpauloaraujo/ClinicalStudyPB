package UEPB.ESWII.ClinicalStudyPB;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T153 (RF22): os três endpoints do relatório com o banco e tokens reais — 200 para pesquisador e coordenador (JSON e CSV
 * com BOM, tipo e nome do arquivo), 401 sem token, 403 para administrador e participante, 404 para estudo inexistente e
 * 400 para id malformado, data malformada ou período invertido, sempre em JSON (mesmo nas rotas CSV). Os números ficam
 * no {@code RelatorioServiceTest} (T151) e as colunas no {@code ExportadorCsvTest} (T152).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RelatorioEndpointTest {

    private static final String RELATORIO = "/api/estudos/%s/relatorio";
    private static final String RECRUTAMENTO = "/api/estudos/%s/relatorio/recrutamento.csv";
    private static final String ACOMPANHAMENTO = "/api/estudos/%s/relatorio/acompanhamento.csv";
    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private String pesquisador;
    private String coordenador;
    private UUID estudo;

    @BeforeEach
    void preparar() throws Exception {
        pesquisador = TokenDeTeste.bearer(mvc, TokenDeTeste.PESQUISADOR);
        coordenador = TokenDeTeste.bearer(mvc, TokenDeTeste.COORDENADOR);
        estudo = UUID.randomUUID();
        jdbc.update("INSERT INTO estudos (id, titulo, objetivo, responsavel_id, data_inicio, data_fim, "
                + "limite_participantes, status) SELECT CAST(? AS UUID), ?, 'Testar o relatorio.', id, DATE '2026-11-01', "
                + "DATE '2027-05-01', 6, 'EXECUCAO' FROM usuarios WHERE email = ?", estudo.toString(),
                "Relatorio T153 " + estudo, TokenDeTeste.PESQUISADOR);
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'Triagem', 0, 3, 1)", UUID.randomUUID().toString(),
                estudo.toString());
        UUID candidato = UUID.randomUUID();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao, criado_em) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'CAND-T153', 'Pessoa Segredo (Ficticia)', "
                + "DATE '1990-01-01', 'INCLUIDO', CURRENT_TIMESTAMP)", candidato.toString(), estudo.toString());
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id) "
                + "SELECT CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), CURRENT_DATE, id FROM usuarios "
                + "WHERE email = ?", UUID.randomUUID().toString(), candidato.toString(), estudo.toString(),
                TokenDeTeste.COORDENADOR);
    }

    private static String url(String modelo, Object id) {
        return modelo.formatted(id);
    }

    private ResultActions pedir(String url, String token) throws Exception {
        var requisicao = get(url);
        if (token != null) {
            requisicao = requisicao.header(HttpHeaders.AUTHORIZATION, token);
        }
        return mvc.perform(requisicao);
    }

    private static String modelo(String operacao) {
        return switch (operacao) {
            case "relatorio" -> RELATORIO;
            case "recrutamento" -> RECRUTAMENTO;
            default -> ACOMPANHAMENTO;
        };
    }

    // ---- operação 12: relatório em JSON ----

    @Test
    @DisplayName("200: pesquisador lê o relatório em JSON, com o cabeçalho, o funil e quem gerou")
    void pesquisadorLeORelatorio() throws Exception {
        pedir(url(RELATORIO, estudo), pesquisador).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("application/json")))
                .andExpect(jsonPath("$.cabecalho.estudoId").value(estudo.toString()))
                .andExpect(jsonPath("$.cabecalho.status").value("EXECUCAO"))
                .andExpect(jsonPath("$.cabecalho.periodoDe").doesNotExist())
                .andExpect(jsonPath("$.cabecalho.geradoPor").isNotEmpty())
                .andExpect(jsonPath("$.cabecalho.geradoEm").isNotEmpty())
                .andExpect(jsonPath("$.cabecalho.aviso").value("Dados fictícios, gerados para fins acadêmicos."))
                .andExpect(jsonPath("$.recrutamento.cadastrados").value(1))
                .andExpect(jsonPath("$.recrutamento.incluidos").value(1))
                .andExpect(jsonPath("$.acompanhamento.visitas[0].nome").value("Triagem"))
                .andExpect(jsonPath("$.acompanhamento.visitas[0].naoAgendadas").value(1))
                .andExpect(jsonPath("$.acompanhamento.taxaComparecimento").doesNotExist());
    }

    @Test
    @DisplayName("200: coordenador também lê, e o relatório mostra o nome de quem o gerou")
    void coordenadorLeOMostraQuemGerou() throws Exception {
        String nomeDoCoordenador = jdbc.queryForObject("SELECT nome FROM usuarios WHERE email = ?", String.class,
                TokenDeTeste.COORDENADOR);
        String nomeDoPesquisador = jdbc.queryForObject("SELECT nome FROM usuarios WHERE email = ?", String.class,
                TokenDeTeste.PESQUISADOR);

        pedir(url(RELATORIO, estudo), coordenador).andExpect(status().isOk())
                .andExpect(jsonPath("$.cabecalho.geradoPor").value(nomeDoCoordenador));
        pedir(url(RELATORIO, estudo), pesquisador).andExpect(status().isOk())
                .andExpect(jsonPath("$.cabecalho.geradoPor").value(nomeDoPesquisador));
    }

    @Test
    @DisplayName("200: o período entra no cabeçalho; um só limite também vale; o relatório não traz o nome do participante")
    void periodoESemNomeDoParticipante() throws Exception {
        pedir(url(RELATORIO, estudo) + "?de=2026-11-01&ate=2026-11-30", pesquisador).andExpect(status().isOk())
                .andExpect(jsonPath("$.cabecalho.periodoDe").value("2026-11-01"))
                .andExpect(jsonPath("$.cabecalho.periodoAte").value("2026-11-30"))
                .andExpect(jsonPath("$.recrutamento.cadastrados").value(0));
        pedir(url(RELATORIO, estudo) + "?ate=2026-11-30", pesquisador).andExpect(status().isOk())
                .andExpect(jsonPath("$.cabecalho.periodoDe").doesNotExist())
                .andExpect(jsonPath("$.cabecalho.periodoAte").value("2026-11-30"));
        pedir(url(RELATORIO, estudo), pesquisador)
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(not(containsString("Pessoa Segredo"))));
    }

    // ---- operações 13 e 14: CSV ----

    @ParameterizedTest(name = "200: {0} em CSV, com tipo, nome do arquivo e BOM")
    @ValueSource(strings = {"recrutamento", "acompanhamento"})
    void csvTemTipoNomeEBom(String operacao) throws Exception {
        byte[] corpo = pedir(url(modelo(operacao), estudo), coordenador).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern(
                        "attachment; filename=\"relatorio-" + operacao + "-" + estudo.toString().substring(0, 8)
                                + "-\\d{4}-\\d{2}-\\d{2}\\.csv\"")))
                .andReturn().getResponse().getContentAsByteArray();

        assertArrayEquals(BOM, java.util.Arrays.copyOf(corpo, 3));
        String texto = new String(corpo, 3, corpo.length - 3, StandardCharsets.UTF_8);
        assertTextoCsv(texto, operacao);
    }

    private static void assertTextoCsv(String texto, String operacao) {
        org.assertj.core.api.Assertions.assertThat(texto)
                .startsWith("Dados fictícios, gerados para fins acadêmicos.\r\nEstudo;Relatorio T153 ")
                .contains("Período;Estudo inteiro\r\n", "Gerado por;", "Gerado em;")
                .doesNotContain("Pessoa Segredo");
        if ("recrutamento".equals(operacao)) {
            org.assertj.core.api.Assertions.assertThat(texto).contains("seção;item;quantidade\r\n",
                    "Funil;Cadastrados;1\r\n", "Funil;Incluídos;1\r\n");
        } else {
            org.assertj.core.api.Assertions.assertThat(texto).contains(
                    "visita;realizadas;ausentes;canceladas;pendentes;atrasadas;não agendadas\r\n",
                    "Triagem;0;0;0;0;0;1\r\n", "Total;0;0;0;0;0;1\r\n", "Taxa de comparecimento;—\r\n");
        }
    }

    @Test
    @DisplayName("200: o período aparece no CSV e o nome do arquivo usa a data da geração")
    void csvComPeriodo() throws Exception {
        String texto = pedir(url(RECRUTAMENTO, estudo) + "?de=2026-11-01&ate=2026-11-30", pesquisador)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        org.assertj.core.api.Assertions.assertThat(texto).contains("Período;01/11/2026 a 30/11/2026\r\n");
    }

    // ---- autorização ----

    @ParameterizedTest(name = "401: {0} sem token")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void semToken(String operacao) throws Exception {
        pedir(url(modelo(operacao), estudo), null).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "403: administrador em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void administradorNaoLe(String operacao) throws Exception {
        pedir(url(modelo(operacao), estudo), TokenDeTeste.bearer(mvc, TokenDeTeste.ADMIN))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "403: participante em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void participanteNaoLe(String operacao) throws Exception {
        pedir(url(modelo(operacao), estudo), TokenDeTeste.bearer(mvc, TokenDeTeste.PARTICIPANTE))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("403 antes do 404: administrador não descobre se um estudo existe")
    void administradorNaoDescobreEstudo() throws Exception {
        pedir(url(RELATORIO, UUID.randomUUID()), TokenDeTeste.bearer(mvc, TokenDeTeste.ADMIN))
                .andExpect(status().isForbidden());
    }

    // ---- erros: sempre em JSON, inclusive nas rotas CSV ----

    @ParameterizedTest(name = "404: estudo inexistente em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void estudoInexistente(String operacao) throws Exception {
        pedir(url(modelo(operacao), UUID.randomUUID()), pesquisador).andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("application/json")))
                .andExpect(jsonPath("$.codigo").value("RECURSO_NAO_ENCONTRADO"));
    }

    @ParameterizedTest(name = "400: id que não é UUID em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void idMalformado(String operacao) throws Exception {
        pedir(url(modelo(operacao), "nao-e-uuid"), pesquisador).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @ParameterizedTest(name = "400: data malformada em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void dataMalformada(String operacao) throws Exception {
        for (String consulta : new String[] {"?de=30/11/2026", "?ate=amanha", "?de=2026-13-45", "?de=&ate=x"}) {
            pedir(url(modelo(operacao), estudo) + consulta, pesquisador).andExpect(status().isBadRequest())
                    .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("application/json")))
                    .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
        }
    }

    @ParameterizedTest(name = "400: período invertido em {0}")
    @ValueSource(strings = {"relatorio", "recrutamento", "acompanhamento"})
    void periodoInvertido(String operacao) throws Exception {
        pedir(url(modelo(operacao), estudo) + "?de=2026-12-01&ate=2026-11-30", pesquisador)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"))
                .andExpect(jsonPath("$.erro").isNotEmpty());
    }

    @ParameterizedTest(name = "erro em JSON mesmo com Accept: text/csv em {0}")
    @ValueSource(strings = {"recrutamento", "acompanhamento"})
    void erroSaiEmJsonMesmoPedindoCsv(String operacao) throws Exception {
        mvc.perform(get(url(modelo(operacao), UUID.randomUUID())).header(HttpHeaders.AUTHORIZATION, pesquisador)
                .accept("text/csv")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NAO_ENCONTRADO"));
        mvc.perform(get(url(modelo(operacao), estudo) + "?de=2026-12-01&ate=2026-11-30")
                .header(HttpHeaders.AUTHORIZATION, pesquisador).accept("text/csv"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    // ---- CORS (RQ-T153-05) ----

    @Test
    @DisplayName("CORS: a web consegue ler Content-Disposition do CSV (cabeçalho exposto)")
    void corsExpoeContentDisposition() throws Exception {
        pedir(url(RECRUTAMENTO, estudo), coordenador);
        mvc.perform(get(url(RECRUTAMENTO, estudo)).header(HttpHeaders.AUTHORIZATION, coordenador)
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        containsString("Content-Disposition")))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }
}
