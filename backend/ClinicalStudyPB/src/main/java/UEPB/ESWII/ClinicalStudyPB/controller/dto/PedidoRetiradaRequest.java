package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Pedido de retirada voluntária de um estudo pelo participante (RF20, T137).
 *
 * <p>O motivo não leva {@code @NotBlank} nem mínimo para que regras e códigos de validação/conflito
 * sigam a ordem definida em {@code RegraSolicitacao}; apenas o limite máximo é anotado aqui.</p>
 */
@Schema(description = "Pedido de retirada voluntária de um estudo")
public record PedidoRetiradaRequest(
        @Schema(description = "Confirmação obrigatória de ciência dos efeitos da retirada",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean cienteDosEfeitos,
        @Schema(description = "Motivo opcional da retirada (até 500 caracteres após trim)",
                example = "Mudança de cidade", maxLength = 500, nullable = true)
        @Size(max = 500, message = "O motivo deve ter no máximo 500 caracteres")
        String motivo) {
}