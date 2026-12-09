package UEPB.ESWII.ClinicalStudyPB.support;

import java.util.UUID;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Uma ação do participante sobre uma visita agendada, no app (RF19). Os testes de isolamento, de concorrência e de
 * erros parametrizam por este enum: uma ação nova entra como uma constante, sem mexer nos testes (T127).
 */
public enum AcaoDoParticipante {

    CONFIRMAR_PRESENCA(200, "PRESENCA_JA_CONFIRMADA") {
        @Override
        public ResultActions enviar(MockMvc mvc, String bearer, UUID visitaId) throws Exception {
            return CenarioRecrutamento.enviar(mvc, "POST", "/api/me/visitas/" + visitaId + "/confirmacao", bearer,
                    null);
        }
    },

    PEDIR_REAGENDAMENTO(201, "PEDIDO_REAGENDAMENTO_PENDENTE") {
        @Override
        public ResultActions enviar(MockMvc mvc, String bearer, UUID visitaId) throws Exception {
            return enviar(mvc, bearer, visitaId, "Motivo válido do pedido");
        }

        @Override
        public ResultActions enviar(MockMvc mvc, String bearer, UUID visitaId, String motivo) throws Exception {
            return CenarioRecrutamento.enviar(mvc, "POST", "/api/me/visitas/" + visitaId + "/pedidos-reagendamento",
                    bearer, "{\"motivo\":\"" + motivo + "\"}");
        }
    };

    private final int statusDeSucesso;
    private final String codigoDeRepeticao;

    AcaoDoParticipante(int statusDeSucesso, String codigoDeRepeticao) {
        this.statusDeSucesso = statusDeSucesso;
        this.codigoDeRepeticao = codigoDeRepeticao;
    }

    /** 200 na confirmação, 201 no pedido. */
    public int statusDeSucesso() {
        return statusDeSucesso;
    }

    /** O código do 409 quando a mesma ação já foi feita na visita. */
    public String codigoDeRepeticao() {
        return codigoDeRepeticao;
    }

    /** Envia a ação com um corpo válido. */
    public abstract ResultActions enviar(MockMvc mvc, String bearer, UUID visitaId) throws Exception;

    /** Envia a ação com o motivo dado (só o pedido usa o motivo). */
    public ResultActions enviar(MockMvc mvc, String bearer, UUID visitaId, String motivo) throws Exception {
        return enviar(mvc, bearer, visitaId);
    }
}
