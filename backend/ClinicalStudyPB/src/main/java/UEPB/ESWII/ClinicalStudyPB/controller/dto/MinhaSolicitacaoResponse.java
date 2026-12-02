package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Pedido do participante visto pelo app (RF19, T125; o pedido de retirada da T137 usa o mesmo DTO). Não traz quem
 * respondeu nem dado de outro participante. Monte-o dentro da transação ou a partir de uma solicitação com
 * {@code participacao.estudo} e {@code visitaAgendada.visitaPlanejada} já inicializados: não faz consulta.
 */
@Schema(description = "Pedido do participante logado, com a situação e a resposta")
public record MinhaSolicitacaoResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TipoSolicitacao tipo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID estudoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String estudoTitulo,
        @Schema(description = "Nulo no pedido de retirada", nullable = true) UUID visitaAgendadaId,
        @Schema(description = "Nulo no pedido de retirada", example = "Retorno A", nullable = true)
        String visitaNome,
        @Schema(description = "Data e hora da visita; nulo no pedido de retirada",
                example = "2026-11-28T09:00:00-03:00", nullable = true) OffsetDateTime dataHoraVisita,
        @Schema(maxLength = 500, nullable = true) String motivo,
        @Schema(nullable = true) LocalDate dataPreferida,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SituacaoSolicitacao situacao,
        @Schema(description = "Resposta do coordenador; nula enquanto o pedido está pendente", maxLength = 500,
                nullable = true) String resposta,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime criadoEm,
        @Schema(nullable = true) OffsetDateTime respondidoEm) {

    public static MinhaSolicitacaoResponse de(SolicitacaoParticipante pedido, Clock clock) {
        VisitaAgendada visita = pedido.getVisitaAgendada();
        return new MinhaSolicitacaoResponse(
                pedido.getId(),
                pedido.getTipo(),
                pedido.getParticipacao().getEstudo().getId(),
                pedido.getParticipacao().getEstudo().getTitulo(),
                visita == null ? null : visita.getId(),
                visita == null ? null : visita.getVisitaPlanejada().getNome(),
                visita == null ? null : comFuso(visita.getDataHoraAgendada(), clock),
                pedido.getMotivo(),
                pedido.getDataPreferida(),
                pedido.getSituacao(),
                pedido.getResposta(),
                comFuso(pedido.getCriadoEm(), clock),
                comFuso(pedido.getRespondidoEm(), clock));
    }

    /** Com o fuso do centro e arredondada a microssegundos, a precisão que o banco guarda (D-T125-02). */
    static OffsetDateTime comFuso(LocalDateTime dataHora, Clock clock) {
        return dataHora == null ? null
                : dataHora.plusNanos(500).truncatedTo(java.time.temporal.ChronoUnit.MICROS).atZone(clock.getZone())
                        .toOffsetDateTime();
    }
}
