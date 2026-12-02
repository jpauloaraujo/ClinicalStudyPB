package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Quantidade de solicitações pendentes de um estudo, total e por tipo (RF19/RF20, T129). */
@Schema(description = "Quantidade de solicitações pendentes de um estudo, total e por tipo")
public record ContagemPendentesResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "3") long total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "2") long reagendamento,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long retirada) {

    public static ContagemPendentesResponse de(long reagendamento, long retirada) {
        return new ContagemPendentesResponse(reagendamento + retirada, reagendamento, retirada);
    }
}
