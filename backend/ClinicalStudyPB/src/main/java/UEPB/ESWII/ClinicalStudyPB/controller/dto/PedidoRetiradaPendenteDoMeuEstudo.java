package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Pedido de retirada pendente que o app pode ver no detalhe do estudo (T137, RF20): só o identificador e quando foi
 * feito. O motivo não é repetido aqui: o app já o conhece do pedido (`GET /api/me/pedidos`).
 */
@Schema(description = "Pedido de retirada pendente da participação: só o id e a data do pedido")
public record PedidoRetiradaPendenteDoMeuEstudo(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime criadoEm) {

    public static PedidoRetiradaPendenteDoMeuEstudo de(SolicitacaoParticipante pedido, Clock clock) {
        return new PedidoRetiradaPendenteDoMeuEstudo(pedido.getId(),
                MinhaSolicitacaoResponse.comFuso(pedido.getCriadoEm(), clock));
    }
}
