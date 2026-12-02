package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import io.swagger.v3.oas.annotations.media.Schema;

/** Resumo do pedido de reagendamento pendente, embutido na visita do participante (RF19, T125). */
@Schema(description = "Pedido de reagendamento pendente da visita")
public record PedidoPendenteResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(nullable = true) String motivo,
        @Schema(nullable = true) LocalDate dataPreferida,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime criadoEm) {

    public static PedidoPendenteResponse de(SolicitacaoParticipante pedido, Clock clock) {
        return new PedidoPendenteResponse(pedido.getId(), pedido.getMotivo(), pedido.getDataPreferida(),
                MinhaSolicitacaoResponse.comFuso(pedido.getCriadoEm(), clock));
    }
}
