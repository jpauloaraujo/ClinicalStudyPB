package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Dados enviados pelo coordenador para atender um pedido de reagendamento (RF19, T129/T131). */
@Schema(description = "Dados para atender um pedido de reagendamento escolhendo a nova data e hora da visita")
public record AtendimentoRequest(
        @NotNull(message = "A data e hora são obrigatórias")
        @Schema(description = "Nova data e hora locais, sem fuso", example = "2026-11-30T10:00",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime dataHora) {
}
