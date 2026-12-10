package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Dados para efetivar um pedido de retirada (RF20; T138). O solicitante não é recebido: o servidor sempre usa
 * {@code PARTICIPANTE} (RQ-T138-02).
 *
 * <p>O motivo em branco ou com menos de 5 caracteres após {@code trim} não é barrado aqui para que o
 * {@code RetiradaService} valide a precedência (participante já retirado e estudo encerrado vêm antes) e devolva o
 * código estável {@code MOTIVO_OBRIGATORIO} (400), como no {@link RetiradaRequest} do RF16. O limite de 500 caracteres
 * e a obrigatoriedade da data são do Bean Validation ({@code VALIDACAO_CAMPOS}).</p>
 */
@Schema(description = "Dados para efetivar um pedido de retirada. O solicitante é sempre PARTICIPANTE, definido pelo servidor.")
public record EfetivacaoRetiradaRequest(
        @Schema(description = "Motivo da retirada; de 5 a 500 caracteres depois do trim (MOTIVO_OBRIGATORIO).",
                example = "Mudança de cidade", requiredMode = Schema.RequiredMode.REQUIRED,
                minLength = 5, maxLength = 500)
        @Size(max = 500, message = "O motivo deve ter no máximo 500 caracteres")
        String motivo,

        @Schema(description = "Data da retirada (yyyy-MM-dd); não pode ser futura (DATA_RETIRADA_FUTURA).",
                example = "2026-12-10", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "A data da retirada é obrigatória")
        LocalDate dataRetirada) {
}
