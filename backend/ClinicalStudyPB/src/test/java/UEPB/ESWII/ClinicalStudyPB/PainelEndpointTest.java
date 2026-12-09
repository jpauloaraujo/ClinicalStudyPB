package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T145 (RF21): endpoints do painel com o banco e tokens reais — 200 para pesquisador e coordenador, 401 sem token, 403
 * para administrador e participante, 404 para estudo inexistente e 400 para id malformado. Os números em si são
 * conferidos no {@code PainelServiceTest} (T144); aqui só o suficiente para ver que a resposta chega inteira.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PainelEndpointTest {

    private static final String PAINEL = "/api/estudos/%s/painel";
    private static final String RESUMO = "/api/paineis/estudos";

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
                + "limite_participantes, status) SELECT CAST(? AS UUID), ?, 'Testar o painel.', id, DATE '2026-11-01', "
                + "DATE '2027-05-01', 6, 'RECRUTAMENTO' FROM usuarios WHERE email = ?", estudo.toString(),
                "Painel T145 " + estudo, TokenDeTeste.PESQUISADOR);
        jdbc.update("INSERT INTO visitas_planejadas (id, estudo_id, nome, dia_previsto, tolerancia, ordem) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'Triagem', 0, 3, 1)", UUID.randomUUID().toString(),
                estudo.toString());
        UUID candidato = UUID.randomUUID();
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'CAND-T145', 'Pessoa Painel (Ficticia)', DATE '1990-01-01', "
                + "'INCLUIDO')", candidato.toString(), estudo.toString());
        jdbc.update("INSERT INTO participacoes (id, candidato_id, estudo_id, data_inclusao, incluido_por_id) "
                + "SELECT CAST(? AS UUID), CAST(? AS UUID), CAST(? AS UUID), CURRENT_DATE, id FROM usuarios "
                + "WHERE email = ?", UUID.randomUUID().toString(), candidato.toString(), estudo.toString(),
                TokenDeTeste.COORDENADOR);
        jdbc.update("INSERT INTO candidatos (id, estudo_id, codigo, nome_ficticio, data_nascimento, situacao) "
                + "VALUES (CAST(? AS UUID), CAST(? AS UUID), 'CAND-T145B', 'Outra Pessoa (Ficticia)', DATE '1991-01-01', "
                + "'ELEGIVEL')", UUID.randomUUID().toString(), estudo.toString());
    }

    private String painel(Object id) {
        return PAINEL.formatted(id);
    }

    // ---- operação 10: painel do estudo ----

    @Test
    @DisplayName("200: pesquisador lê o painel do estudo com os quatro blocos e o instante da contagem")
    void pesquisadorLeOPainel() throws Exception {
        enviar(mvc, "GET", painel(estudo), pesquisador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estudoId").value(estudo.toString()))
                .andExpect(jsonPath("$.titulo").value("Painel T145 " + estudo))
                .andExpect(jsonPath("$.status").value("RECRUTAMENTO"))
                .andExpect(jsonPath("$.geradoEm", matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}.*[+-]\\d{2}:\\d{2}")))
                .andExpect(jsonPath("$.candidatos.total").value(2))
                .andExpect(jsonPath("$.candidatos.incluido").value(1))
                .andExpect(jsonPath("$.candidatos.elegivel").value(1))
                .andExpect(jsonPath("$.candidatos.emAvaliacao").value(0))
                .andExpect(jsonPath("$.participantes.ativos").value(1))
                .andExpect(jsonPath("$.participantes.retirados").value(0))
                .andExpect(jsonPath("$.participantes.limite").value(6))
                .andExpect(jsonPath("$.participantes.vagasRestantes").value(5))
                .andExpect(jsonPath("$.visitas.naoAgendadas").value(1))
                .andExpect(jsonPath("$.visitas.pendentes").value(0))
                .andExpect(jsonPath("$.visitas.presencasConfirmadasProximos7Dias").value(0))
                .andExpect(jsonPath("$.pedidos.reagendamentoPendentes").value(0))
                .andExpect(jsonPath("$.pedidos.retiradaPendentes").value(0));
    }

    @Test
    @DisplayName("200: coordenador também lê o painel do estudo")
    void coordenadorLeOPainel() throws Exception {
        enviar(mvc, "GET", painel(estudo), coordenador, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estudoId").value(estudo.toString()));
    }

    @Test
    @DisplayName("404: estudo inexistente responde RECURSO_NAO_ENCONTRADO")
    void estudoInexistente() throws Exception {
        UUID inexistente = UUID.randomUUID();
        enviar(mvc, "GET", painel(inexistente), pesquisador, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NAO_ENCONTRADO"))
                .andExpect(jsonPath("$.erro").value("Estudo não encontrado: " + inexistente));
    }

    @Test
    @DisplayName("400: id que não é UUID responde PARAMETRO_INVALIDO")
    void idMalformado() throws Exception {
        enviar(mvc, "GET", painel("nao-e-uuid"), pesquisador, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    // ---- operação 11: visão geral ----

    @Test
    @DisplayName("200: pesquisador e coordenador leem a visão geral, com uma linha para o estudo criado")
    void visaoGeral() throws Exception {
        for (String token : new String[] {pesquisador, coordenador}) {
            enviar(mvc, "GET", RESUMO, token, null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray())
                    .andExpect(jsonPath("$[*].estudoId", hasItem(estudo.toString())))
                    .andExpect(jsonPath("$[?(@.estudoId == '" + estudo + "')].incluidos", hasItem(1)))
                    .andExpect(jsonPath("$[?(@.estudoId == '" + estudo + "')].limite", hasItem(6)))
                    .andExpect(jsonPath("$[?(@.estudoId == '" + estudo + "')].visitasAtrasadas", hasItem(0)))
                    .andExpect(jsonPath("$[?(@.estudoId == '" + estudo + "')].pedidosPendentes", hasItem(0)))
                    .andExpect(jsonPath("$[?(@.estudoId == '" + estudo + "')].status", hasItem("RECRUTAMENTO")));
        }
    }

    // ---- permissões das duas operações ----

    @ParameterizedTest(name = "401: {0} sem token")
    @ValueSource(strings = {"painel", "resumo"})
    void semToken(String operacao) throws Exception {
        enviar(mvc, "GET", url(operacao), null, null).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "403: administrador em {0}")
    @ValueSource(strings = {"painel", "resumo"})
    void administradorNaoLe(String operacao) throws Exception {
        enviar(mvc, "GET", url(operacao), TokenDeTeste.bearer(mvc, TokenDeTeste.ADMIN), null)
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "403: participante em {0}")
    @ValueSource(strings = {"painel", "resumo"})
    void participanteNaoLe(String operacao) throws Exception {
        enviar(mvc, "GET", url(operacao), TokenDeTeste.bearer(mvc, TokenDeTeste.PARTICIPANTE), null)
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("403 antes do 404: administrador não descobre se um estudo existe")
    void permissaoAntesDaExistencia() throws Exception {
        enviar(mvc, "GET", painel(UUID.randomUUID()), TokenDeTeste.bearer(mvc, TokenDeTeste.ADMIN), null)
                .andExpect(status().isForbidden());
    }

    private String url(String operacao) {
        return "painel".equals(operacao) ? painel(estudo) : RESUMO;
    }
}
