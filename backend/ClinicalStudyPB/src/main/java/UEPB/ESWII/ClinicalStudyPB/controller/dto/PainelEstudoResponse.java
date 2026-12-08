package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SituacaoCandidato;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Painel de indicadores de um estudo (RF21, operação 10: {@code GET /api/estudos/{estudoId}/painel}).
 *
 * <p>As definições de cada número estão em {@code docs/sprint4/indicadores-do-painel.md} (T143). Todas as contagens de
 * uma resposta usam o <b>mesmo instante</b> {@link #geradoEm()}, lido uma única vez do {@code Clock} da aplicação: é ele
 * que separa visitas pendentes de atrasadas e que delimita os próximos 7 dias.</p>
 *
 * <p>A T143 publica o formato; a T144 ({@code PainelService}) calcula os valores e a T145 expõe o endpoint.</p>
 */
@Schema(description = "Painel de indicadores de um estudo (RF21). Todas as contagens usam o mesmo instante, geradoEm")
public record PainelEstudoResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID estudoId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Demo - Solicitações do participante")
        String titulo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatusEstudo status,
        @Schema(description = "Instante (\"agora\") usado em todas as contagens, no fuso do centro",
                requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime geradoEm,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CandidatosDoPainel candidatos,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ParticipantesDoPainel participantes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) VisitasDoPainel visitas,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PedidosDoPainel pedidos) {

    /** Candidatos do estudo, total e por cada uma das seis situações de {@link SituacaoCandidato} (ajuste 9). */
    @Schema(description = "Candidatos do estudo: total e uma contagem por situação. A soma das seis situações é o total")
    public record CandidatosDoPainel(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long total,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long cadastrado,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long emAvaliacao,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long elegivel,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long naoElegivel,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long consentido,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long incluido) {

        /**
         * Monta o bloco a partir da contagem agrupada por situação; situação ausente do mapa vale zero e o total é
         * sempre a soma das seis (RQ-T143-01).
         */
        public static CandidatosDoPainel de(Map<SituacaoCandidato, Long> porSituacao) {
            long cadastrado = porSituacao.getOrDefault(SituacaoCandidato.CADASTRADO, 0L);
            long emAvaliacao = porSituacao.getOrDefault(SituacaoCandidato.EM_AVALIACAO, 0L);
            long elegivel = porSituacao.getOrDefault(SituacaoCandidato.ELEGIVEL, 0L);
            long naoElegivel = porSituacao.getOrDefault(SituacaoCandidato.NAO_ELEGIVEL, 0L);
            long consentido = porSituacao.getOrDefault(SituacaoCandidato.CONSENTIDO, 0L);
            long incluido = porSituacao.getOrDefault(SituacaoCandidato.INCLUIDO, 0L);
            return new CandidatosDoPainel(cadastrado + emAvaliacao + elegivel + naoElegivel + consentido + incluido,
                    cadastrado, emAvaliacao, elegivel, naoElegivel, consentido, incluido);
        }
    }

    /** Participações do estudo. A vaga de quem foi retirado continua ocupada (RF16). */
    @Schema(description = "Participantes incluídos e vagas. vagasRestantes = max(0, limite - (ativos + retirados)): "
            + "a vaga de quem foi retirado continua ocupada")
    public record ParticipantesDoPainel(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "4") long ativos,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long retirados,
            @Schema(description = "Limite de participantes do estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                    minimum = "0", example = "8") int limite,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "3") long vagasRestantes) {

        /** Calcula {@code vagasRestantes = max(0, limite - (ativos + retirados))} (RQ-T143-02). */
        public static ParticipantesDoPainel de(long ativos, long retirados, int limite) {
            return new ParticipantesDoPainel(ativos, retirados, limite, Math.max(0, limite - (ativos + retirados)));
        }
    }

    /**
     * Visitas do estudo (RQ-T143-03 e RQ-T143-04). Realizadas, ausentes e canceladas contam o histórico de todas as
     * participações; pendentes, atrasadas, não agendadas e confirmadas contam só participantes ativos.
     */
    @Schema(description = "Visitas do estudo. realizadas, ausentes e canceladas contam todas as participações (histórico); "
            + "pendentes, atrasadas, naoAgendadas e presencasConfirmadasProximos7Dias contam só participantes ativos")
    public record VisitasDoPainel(
            @Schema(description = "Visitas REALIZADA", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "1") long realizadas,
            @Schema(description = "Visitas AGENDADA com data e hora maior ou igual a geradoEm, de participantes ativos",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long pendentes,
            @Schema(description = "Visitas AGENDADA com data e hora menor que geradoEm, de participantes ativos",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long atrasadas,
            @Schema(description = "Visitas previstas do estudo ainda sem agendamento, somadas para cada participante ativo",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long naoAgendadas,
            @Schema(description = "Visitas AUSENTE", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "0") long ausentes,
            @Schema(description = "Visitas CANCELADA", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "1") long canceladas,
            @Schema(description = "Visitas pendentes com presença confirmada e data até o fim do 7º dia a partir de hoje",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0")
            long presencasConfirmadasProximos7Dias) {
    }

    /** Pedidos do participante ainda sem resposta (RQ-T143-05). */
    @Schema(description = "Solicitações PENDENTE do estudo, por tipo")
    public record PedidosDoPainel(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "2") long reagendamentoPendentes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long retiradaPendentes) {
    }
}
