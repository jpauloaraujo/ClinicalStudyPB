package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoVisita;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Item da agenda do estudo")
public record AgendaItemResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID visitaAgendadaId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID participacaoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String participanteCodigo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String participanteNome,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID visitaPlanejadaId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String visitaNome,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime dataHora,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SituacaoVisita situacao,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                description = "Quando o participante confirmou presença (RF19); nulo se ainda não confirmou ou após reagendamento")
        OffsetDateTime presencaConfirmadaEm) {

    public static AgendaItemResponse de(VisitaAgendada agendada, Clock clock) {
        var participacao = agendada.getParticipacao();
        var visita = agendada.getVisitaPlanejada();
        return new AgendaItemResponse(agendada.getId(), participacao.getId(),
                participacao.getCandidato().getCodigo(), participacao.getCandidato().getNomeFicticio(),
                visita.getId(), visita.getNome(),
                comFuso(agendada.getDataHoraAgendada(), clock),
                agendada.getSituacao(),
                comFuso(agendada.getPresencaConfirmadaEm(), clock));
    }

    private static OffsetDateTime comFuso(LocalDateTime dataHora, Clock clock) {
        return dataHora == null ? null : dataHora.atZone(clock.getZone()).toOffsetDateTime();
    }
}
