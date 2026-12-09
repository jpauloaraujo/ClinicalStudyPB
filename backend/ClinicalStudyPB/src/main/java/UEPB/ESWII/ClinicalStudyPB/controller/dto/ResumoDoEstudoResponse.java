package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Uma linha da visão geral dos estudos (RF21, operação 11: {@code GET /api/paineis/estudos}). As definições são as
 * mesmas do {@link PainelEstudoResponse}: {@code visitasAtrasadas} é {@code visitas.atrasadas} e
 * {@code pedidosPendentes} é {@code pedidos.reagendamentoPendentes + pedidos.retiradaPendentes} do painel do estudo
 * (definições em {@code docs/sprint4/indicadores-do-painel.md}, T143).
 */
@Schema(description = "Resumo de um estudo na visão geral da página inicial (RF21). Mesmas definições do painel do estudo")
public record ResumoDoEstudoResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID estudoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Demo - Solicitações do participante")
        String titulo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatusEstudo status,
        @Schema(description = "Participações do estudo (ativos + retirados), que ocupam vaga",
                requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long incluidos,
        @Schema(description = "Limite de participantes do estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                minimum = "0", example = "8") int limite,
        @Schema(description = "Igual a visitas.atrasadas do painel do estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                minimum = "0", example = "1") long visitasAtrasadas,
        @Schema(description = "Solicitações PENDENTE do estudo, de reagendamento e de retirada",
                requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "3") long pedidosPendentes) {
}
