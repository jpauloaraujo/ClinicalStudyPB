package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Dados enviados pelo coordenador para recusar um pedido de reagendamento (RF19, T129/T131).
 *
 * <p>A resposta <b>não</b> leva {@code @NotBlank} nem tamanho mínimo: ausente ou curta precisa dar
 * {@code RESPOSTA_OBRIGATORIA} na ordem de verificação do serviço (T130), e não {@code VALIDACAO_CAMPOS}. Só o
 * máximo é conferido aqui, para o erro vir antes de qualquer consulta (RQ-T131-03).</p>
 */
@Schema(description = "Dados para recusar um pedido de reagendamento")
public record RecusaRequest(
        @Schema(description = "Resposta exibida ao participante: 5 a 500 caracteres, sem contar os espaços das pontas",
                example = "Sem horário nessa semana", minLength = 5, maxLength = 500,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @Size(max = 500, message = "A resposta deve ter no máximo 500 caracteres")
        String resposta) {
}
