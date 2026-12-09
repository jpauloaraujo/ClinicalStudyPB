package UEPB.ESWII.ClinicalStudyPB.controller.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.SolicitanteRetirada;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.enums.TipoCriterio;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Relatório simplificado de recrutamento e acompanhamento de um estudo (RF22, operação 12:
 * {@code GET /api/estudos/{estudoId}/relatorio?de&ate}).
 *
 * <p>O conteúdo, as fórmulas e a regra do período estão em {@code docs/sprint4/conteudo-do-relatorio.md} (T150). O
 * relatório é gerado na hora, sem ser armazenado (regra 7). Os números sem período são os do painel
 * ({@code docs/sprint4/indicadores-do-painel.md}). O relatório nunca traz o nome do participante: só o código.</p>
 *
 * <p>A T150 publica o formato; a T151 ({@code RelatorioService}) calcula os valores, a T152 gera os CSV e a T153 expõe
 * os endpoints.</p>
 */
@Schema(description = "Relatório simplificado de recrutamento e acompanhamento de um estudo (RF22), gerado na hora")
public record RelatorioEstudoResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Cabecalho cabecalho,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Recrutamento recrutamento,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Acompanhamento acompanhamento) {

    /** Texto fixo que acompanha o relatório e os CSV (RQ-T150-01). */
    public static final String AVISO_DADOS_FICTICIOS = "Dados fictícios, gerados para fins acadêmicos.";

    /** Identificação do estudo, do período pedido e de quem gerou o relatório (RQ-T150-01). */
    @Schema(description = "Cabeçalho: estudo, estado, responsável, datas, período, quem gerou, quando e o aviso de dados fictícios")
    public record Cabecalho(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID estudoId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Demo - Solicitações do participante")
            String titulo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatusEstudo status,
            @Schema(description = "Nome do usuário responsável pelo estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                    example = "Pesquisador Demo") String responsavel,
            @Schema(description = "Data de início do estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                    example = "2026-11-01") LocalDate dataInicio,
            @Schema(description = "Data de término do estudo", requiredMode = Schema.RequiredMode.REQUIRED,
                    example = "2027-05-01") LocalDate dataFim,
            @Schema(description = "Início do período pedido (inclusivo); nulo sem período", nullable = true,
                    requiredMode = Schema.RequiredMode.REQUIRED) LocalDate periodoDe,
            @Schema(description = "Fim do período pedido (inclusivo); nulo sem período", nullable = true,
                    requiredMode = Schema.RequiredMode.REQUIRED) LocalDate periodoAte,
            @Schema(description = "Nome do usuário que gerou o relatório", requiredMode = Schema.RequiredMode.REQUIRED,
                    example = "Coordenador Demo") String geradoPor,
            @Schema(description = "Instante da geração, no fuso do centro", requiredMode = Schema.RequiredMode.REQUIRED)
            OffsetDateTime geradoEm,
            @Schema(description = "Aviso de dados fictícios, igual nas três saídas", requiredMode = Schema.RequiredMode.REQUIRED,
                    example = AVISO_DADOS_FICTICIOS) String aviso) {
    }

    /**
     * Funil de recrutamento e critérios que causaram inelegibilidade (RQ-T150-02). Sem período os cinco números são os
     * do painel (mesma fórmula por situação); com período, cada etapa usa a data indicada no documento de conteúdo e o
     * funil pode não ser decrescente.
     */
    @Schema(description = "Recrutamento: funil (cadastrados, avaliados, elegíveis, com consentimento e incluídos) e os "
            + "critérios que causaram inelegibilidade")
    public record Recrutamento(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long cadastrados,
            @Schema(description = "elegivel + naoElegivel + consentido + incluido", requiredMode = Schema.RequiredMode.REQUIRED,
                    minimum = "0", example = "5") long avaliados,
            @Schema(description = "elegivel + consentido + incluido", requiredMode = Schema.RequiredMode.REQUIRED,
                    minimum = "0", example = "5") long elegiveis,
            @Schema(description = "consentido + incluido", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "5") long comConsentimento,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long incluidos,
            @Schema(description = "Critérios que reprovaram candidatos, do que mais reprovou para o que menos reprovou",
                    requiredMode = Schema.RequiredMode.REQUIRED) List<CriterioDeInelegibilidade> criteriosDeInelegibilidade) {
    }

    /** Um critério e quantos candidatos ele reprovou (RQ-T150-02). */
    @Schema(description = "Critério que causou inelegibilidade e quantos candidatos reprovou")
    public record CriterioDeInelegibilidade(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID criterioId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Idade entre 18 e 65 anos") String titulo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TipoCriterio tipo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", example = "2") long quantidade) {
    }

    /** Visitas, retiradas e pedidos do estudo (RQ-T150-03). */
    @Schema(description = "Acompanhamento: visitas por visita prevista, totais, taxa de comparecimento, retiradas e pedidos")
    public record Acompanhamento(
            @Schema(description = "Uma linha para cada visita prevista do estudo, na ordem da visita",
                    requiredMode = Schema.RequiredMode.REQUIRED) List<VisitaDoRelatorio> visitas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TotaisDeVisitas totais,
            @Schema(description = "round(100 x realizadas / (realizadas + ausentes)), inteiro de 0 a 100; nulo quando não "
                    + "há realizadas nem ausentes. Canceladas não contam", nullable = true, minimum = "0", maximum = "100",
                    requiredMode = Schema.RequiredMode.REQUIRED, example = "100") Integer taxaComparecimento,
            @Schema(description = "Retiradas do estudo, da mais antiga para a mais recente; só o código do participante",
                    requiredMode = Schema.RequiredMode.REQUIRED) List<RetiradaDoRelatorio> retiradas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PedidosDoRelatorio pedidos) {
    }

    /** Contagens de uma visita prevista (RQ-T150-03; as duas últimas colunas vêm do ajuste 12). */
    @Schema(description = "Contagens de uma visita prevista do estudo")
    public record VisitaDoRelatorio(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID visitaPlanejadaId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Triagem") String nome,
            @Schema(description = "Posição da visita prevista no estudo, a partir de 1",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", example = "1") int ordem,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long realizadas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long ausentes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long canceladas,
            @Schema(description = "Agendadas ainda por acontecer, de participantes ativos",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long pendentes,
            @Schema(description = "Agendadas cujo horário já passou, sem desfecho, de participantes ativos",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long atrasadas,
            @Schema(description = "Participantes ativos que ainda não têm essa visita agendada",
                    requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "2") long naoAgendadas) {
    }

    /** Soma das colunas de {@link VisitaDoRelatorio}. */
    @Schema(description = "Totais das visitas: a soma de cada coluna das visitas previstas")
    public record TotaisDeVisitas(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long realizadas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "0") long ausentes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long canceladas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long pendentes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "1") long atrasadas,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0", example = "5") long naoAgendadas) {
    }

    /** Uma retirada do estudo. Traz só o código do participante (RQ-T150-07). */
    @Schema(description = "Retirada de um participante, com motivo e quem solicitou. Sem o nome do participante")
    public record RetiradaDoRelatorio(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "CAND-005") String participanteCodigo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-28") LocalDate dataRetirada,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Mudança de cidade") String motivo,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SolicitanteRetirada solicitante) {
    }

    /** Pedidos do participante (RF19 e RF20) por tipo e situação (RQ-T150-03). */
    @Schema(description = "Pedidos do participante por tipo e situação")
    public record PedidosDoRelatorio(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SituacoesDePedido reagendamento,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SituacoesDePedido retirada) {
    }

    /** Contagem de um tipo de pedido por situação: {@code pendentes}, {@code atendidos} (ATENDIDA) e {@code recusados}. */
    @Schema(description = "Pedidos de um tipo por situação: PENDENTE, ATENDIDA e RECUSADA")
    public record SituacoesDePedido(
            @Schema(description = "Situação PENDENTE", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "2") long pendentes,
            @Schema(description = "Situação ATENDIDA", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "0") long atendidos,
            @Schema(description = "Situação RECUSADA", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0",
                    example = "0") long recusados) {
    }
}
