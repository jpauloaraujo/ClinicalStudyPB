package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Pedido de reagendamento de uma visita agendada (RF19, T125).
 *
 * <p>O motivo <b>não</b> leva {@code @NotBlank} nem tamanho mínimo: ausente ou curto precisa dar
 * {@code MOTIVO_OBRIGATORIO}, na ordem das regras da {@code RegraSolicitacao}, e não {@code VALIDACAO_CAMPOS}. Só o
 * máximo é conferido aqui, para o erro vir antes de qualquer consulta.</p>
 */
@Schema(description = "Pedido de reagendamento de uma visita agendada")
public record PedidoReagendamentoRequest(
        @Schema(description = "Motivo do pedido: 5 a 500 caracteres, sem contar os espaços das pontas",
                example = "Consulta no mesmo horário", minLength = 5, maxLength = 500,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @Size(max = 500, message = "O motivo deve ter no máximo 500 caracteres") String motivo,
        @Schema(description = "Data preferida para a nova visita; opcional, não pode ser anterior a hoje",
                example = "2026-11-30", nullable = true) LocalDate dataPreferida) {
}
