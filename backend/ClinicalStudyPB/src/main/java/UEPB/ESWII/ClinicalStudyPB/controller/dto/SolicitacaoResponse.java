package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoSolicitacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.Participacao;
import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.domain.regra.JanelaDeAgendamento;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Solicitação do participante vista pela equipe do estudo na web (RF19/RF20, T129). Traz participante, visita,
 * janela válida, resposta e quem respondeu; no pedido de retirada, os campos de visita e janela são nulos. Monte-o
 * dentro da transação ou a partir de uma solicitação com {@code participacao.estudo}, {@code participacao.candidato},
 * {@code visitaAgendada.visitaPlanejada} e {@code respondidoPor} já inicializados: não faz consulta.
 */
@Schema(description = "Solicitação do participante vista pela equipe do estudo na web")
public record SolicitacaoResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TipoSolicitacao tipo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID estudoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID participacaoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "CAND-002") String participanteCodigo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Pessoa Sigma (Ficticia)")
        String participanteNome,
        @Schema(description = "Nulo no pedido de retirada", nullable = true) UUID visitaAgendadaId,
        @Schema(description = "Nulo no pedido de retirada", example = "Retorno A", nullable = true)
        String visitaNome,
        @Schema(description = "Data e hora da visita; nulo no pedido de retirada",
                example = "2026-12-08T10:00:00-03:00", nullable = true) OffsetDateTime dataHoraVisita,
        @Schema(description = "Data e hora atuais da visita agendada; nulo no pedido de retirada",
                example = "2026-12-08T10:00:00-03:00", nullable = true) OffsetDateTime dataHoraAtual,
        @Schema(description = "Início inclusivo da janela válida da visita; nulo no pedido de retirada",
                example = "2026-11-30", nullable = true) LocalDate janelaInicio,
        @Schema(description = "Fim inclusivo da janela válida da visita; nulo no pedido de retirada",
                example = "2026-12-14", nullable = true) LocalDate janelaFim,
        @Schema(maxLength = 500, nullable = true) String motivo,
        @Schema(nullable = true) LocalDate dataPreferida,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SituacaoSolicitacao situacao,
        @Schema(description = "Resposta ao pedido; nula enquanto ele está pendente", maxLength = 500, nullable = true)
        String resposta,
        @Schema(description = "Nome do usuário que respondeu ao pedido; nulo enquanto está pendente", nullable = true)
        String respondidoPor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime criadoEm,
        @Schema(nullable = true) OffsetDateTime respondidoEm) {

    public static SolicitacaoResponse de(SolicitacaoParticipante pedido, Clock clock) {
        Participacao participacao = pedido.getParticipacao();
        VisitaAgendada visita = pedido.getVisitaAgendada();
        OffsetDateTime dataHoraVisita = visita == null ? null
                : MinhaSolicitacaoResponse.comFuso(visita.getDataHoraAgendada(), clock);
        JanelaDeAgendamento janela = visita == null ? null
                : JanelaDeAgendamento.de(visita.getVisitaPlanejada(), participacao.getDataInclusao());

        return new SolicitacaoResponse(
                pedido.getId(),
                pedido.getTipo(),
                participacao.getEstudo().getId(),
                participacao.getId(),
                participacao.getCandidato().getCodigo(),
                participacao.getCandidato().getNomeFicticio(),
                visita == null ? null : visita.getId(),
                visita == null ? null : visita.getVisitaPlanejada().getNome(),
                dataHoraVisita,
                dataHoraVisita,
                janela == null ? null : janela.dataInicio(),
                janela == null ? null : janela.dataFim(),
                pedido.getMotivo(),
                pedido.getDataPreferida(),
                pedido.getSituacao(),
                pedido.getResposta(),
                pedido.getRespondidoPor() == null ? null : pedido.getRespondidoPor().getNome(),
                MinhaSolicitacaoResponse.comFuso(pedido.getCriadoEm(), clock),
                MinhaSolicitacaoResponse.comFuso(pedido.getRespondidoEm(), clock));
    }
}
