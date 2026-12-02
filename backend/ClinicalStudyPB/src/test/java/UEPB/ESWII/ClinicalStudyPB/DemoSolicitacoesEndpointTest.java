package UEPB.ESWII.ClinicalStudyPB;

import static UEPB.ESWII.ClinicalStudyPB.support.CenarioRecrutamento.enviar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import UEPB.ESWII.ClinicalStudyPB.support.BancoDemo;
import UEPB.ESWII.ClinicalStudyPB.support.FormatoDeErro;
import UEPB.ESWII.ClinicalStudyPB.support.TokenDeTeste;

/**
 * T128 (RF19): percorre pela API, sobre os dados do script {@code R__demo_26_solicitacoes.sql}, o mesmo roteiro do fluxo
 * Maestro {@code .maestro/fluxo-solicitacoes.yaml}: entrar com {@code demo.solicitante}, ver Retorno A e Retorno B,
 * confirmar o A, errar o motivo no B, pedir o reagendamento do B e ver o pedido em "Meus pedidos". É a evidência do
 * roteiro quando não há emulador, e garante que a demonstração fica de pé com as regras reais (T124). Roda em transação
 * desfeita no fim, como {@code AgendamentoEndpointTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DemoSolicitacoesEndpointTest {

    private static final String MOTIVO_DO_FLUXO = "Consulta no mesmo horário";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;

    private String solicitante;

    @BeforeEach
    void carregarDemonstracao() throws Exception {
        Connection conexao = DataSourceUtils.getConnection(dataSource);
        ScriptUtils.executeSqlScript(conexao, new ClassPathResource("db/demo/R__dados_demonstracao.sql"));
        ScriptUtils.executeSqlScript(conexao, new ClassPathResource("db/demo/R__demo_26_solicitacoes.sql"));
        solicitante = TokenDeTeste.bearer(mvc, BancoDemo.CONTA_SOLICITANTE);
    }

    private List<Map<String, Object>> proximas() throws Exception {
        String corpo = enviar(mvc, "GET", "/api/me/visitas/proximas", solicitante, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(corpo, "$");
    }

    private Map<String, Object> visita(String nome) throws Exception {
        return proximas().stream().filter(v -> nome.equals(v.get("visitaNome"))).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("CT-01: a conta vê Retorno A e Retorno B, nessa ordem, com as duas ações liberadas")
    void proximasDoSolicitante() throws Exception {
        List<Map<String, Object>> lista = proximas();

        assertThat(lista).extracting(v -> v.get("visitaNome")).containsExactly("Retorno A", "Retorno B");
        assertThat(lista).allSatisfy(v -> {
            assertThat(v.get("estudoTitulo")).isEqualTo("Demo - Solicitações do participante");
            assertThat(v.get("podeConfirmar")).isEqualTo(true);
            assertThat(v.get("podePedirReagendamento")).isEqualTo(true);
            assertThat(v.get("presencaConfirmadaEm")).isNull();
            assertThat(v.get("pedidoPendente")).isNull();
        });
        enviar(mvc, "GET", "/api/me/pedidos", solicitante, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("CT-02: o roteiro do Maestro - confirma o A, erra o motivo do B, pede o reagendamento e vê o pedido")
    void roteiroDoFluxoMaestro() throws Exception {
        Object retornoA = visita("Retorno A").get("id");
        Object retornoB = visita("Retorno B").get("id");

        // passos 1 e 2: confirmar Retorno A (rf19-confirmacao); o selo aparece na lista e a ação some
        enviar(mvc, "POST", "/api/me/visitas/" + retornoA + "/confirmacao", solicitante, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presencaConfirmadaEm").isNotEmpty())
                .andExpect(jsonPath("$.podeConfirmar").value(false));
        assertThat(visita("Retorno A").get("presencaConfirmadaEm")).isNotNull();
        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + retornoA + "/confirmacao", solicitante, null),
                409, "PRESENCA_JA_CONFIRMADA");

        // passo 3: motivo curto no Retorno B (rf19-erro-motivo): o servidor também recusa
        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + retornoB + "/pedidos-reagendamento", solicitante,
                "{\"motivo\":\"abc\"}"), 400, "MOTIVO_OBRIGATORIO");

        // passo 4: motivo válido (rf19-pedido-reagendamento): 201 PENDENTE, a visita mostra o pedido pendente
        enviar(mvc, "POST", "/api/me/visitas/" + retornoB + "/pedidos-reagendamento", solicitante,
                "{\"motivo\":\"" + MOTIVO_DO_FLUXO + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("PENDENTE"))
                .andExpect(jsonPath("$.tipo").value("REAGENDAMENTO"))
                .andExpect(jsonPath("$.visitaNome").value("Retorno B"))
                .andExpect(jsonPath("$.motivo").value(MOTIVO_DO_FLUXO));
        Map<String, Object> pendente = visita("Retorno B");
        assertThat(pendente.get("pedidoPendente")).isNotNull();
        assertThat(pendente.get("podePedirReagendamento")).isEqualTo(false);
        FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + retornoB + "/pedidos-reagendamento", solicitante,
                "{\"motivo\":\"Outro motivo válido\"}"), 409, "PEDIDO_REAGENDAMENTO_PENDENTE");

        // passo 5: "Meus pedidos" (rf19-meus-pedidos) tem só o pedido dele
        enviar(mvc, "GET", "/api/me/pedidos", solicitante, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].motivo").value(MOTIVO_DO_FLUXO))
                .andExpect(jsonPath("$[0].situacao").value("PENDENTE"));
    }

    @Test
    @DisplayName("CT-03: os pedidos de CAND-002 e CAND-003 existem, mas a conta solicitante não os enxerga nem age neles")
    void pedidosDeDemonstracaoSaoDeOutros() throws Exception {
        assertThat(jdbc.queryForObject("select count(*) from solicitacoes_participante where situacao = 'PENDENTE'",
                Integer.class)).isEqualTo(2);
        List<String> idsAlheios = jdbc.queryForList("select cast(va.id as varchar) from visitas_agendadas va "
                + "join participacoes p on p.id = va.participacao_id join candidatos c on c.id = p.candidato_id "
                + "where c.estudo_id = cast(? as uuid) and c.codigo in ('CAND-002', 'CAND-003')",
                String.class, BancoDemo.ESTUDO_SOLICITACOES);

        enviar(mvc, "GET", "/api/me/pedidos", solicitante, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(proximas()).extracting(v -> String.valueOf(v.get("id"))).doesNotContainAnyElementsOf(idsAlheios);
        for (String alheia : idsAlheios) {
            FormatoDeErro.conferir(enviar(mvc, "POST", "/api/me/visitas/" + alheia + "/confirmacao", solicitante, null),
                    404, "RECURSO_NAO_ENCONTRADO");
        }
        // nada mudou nas visitas deles
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas where presenca_confirmada_em is not null",
                Integer.class)).isZero();
    }

    @Test
    @DisplayName("CT-04: a Triagem atrasada de CAND-002 (D-5, AGENDADA) existe, mas não aparece nas próximas do solicitante")
    void visitaAtrasadaNaoApareceNasProximas() throws Exception {
        // a Triagem de CAND-002 é AGENDADA no passado: não entra em "próximas" de ninguém e não pode ser confirmada
        assertThat(jdbc.queryForObject("select count(*) from visitas_agendadas va join participacoes p on p.id = va.participacao_id "
                + "join candidatos c on c.id = p.candidato_id where c.codigo = 'CAND-002' and c.estudo_id = cast(? as uuid) "
                + "and va.situacao = 'AGENDADA' and va.data_hora_agendada < current_timestamp", Integer.class,
                BancoDemo.ESTUDO_SOLICITACOES)).isEqualTo(1);
        enviar(mvc, "GET", "/api/me/visitas/proximas", solicitante, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.visitaNome=='Triagem')]").isEmpty())
                .andExpect(jsonPath("$[0].pedidoPendente").value(nullValue()));
    }
}
