package UEPB.ESWII.ClinicalStudyPB.domain.regra;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import UEPB.ESWII.ClinicalStudyPB.domain.enums.StatusEstudo;
import UEPB.ESWII.ClinicalStudyPB.domain.model.VisitaAgendada;
import UEPB.ESWII.ClinicalStudyPB.service.ConflitoRegraException;
import UEPB.ESWII.ClinicalStudyPB.service.ValidacaoRegraException;

/**
 * Regras do que o participante pode pedir pelo app (RF19; T124): confirmar a presença em uma visita e pedir o seu
 * reagendamento. Classe sem Spring, sem repositório e sem relógio: o instante e os fatos que dependem do banco
 * (retirada pendente, pedido pendente) chegam por parâmetro, como na {@link MaquinaEstadosVisita}.
 *
 * <h2>Uma fonte para cada sequência</h2>
 * Cada operação tem um único método privado que devolve o <b>primeiro impedimento</b>. O {@code validar...} o
 * transforma em exceção e o {@code pode...} só pergunta se ele existe; por isso o booleano que a tela mostra e o 409
 * que a API devolve não divergem (RQ-T124-03).
 *
 * <h2>Ordem das verificações</h2>
 * <ol>
 *   <li>comuns às duas operações: visita agendada, visita futura, estudo em recrutamento ou execução, participação
 *       ativa e sem retirada pendente (409);</li>
 *   <li>confirmação: presença ainda não confirmada (409);</li>
 *   <li>pedido: sem outro pedido pendente na visita (409); depois, os dados digitados: motivo de ao menos 5
 *       caracteres e data preferida não anterior a hoje (400).</li>
 * </ol>
 *
 * <h2>Como estender</h2>
 * Uma verificação nova entra como uma linha em {@link #impedimentoDaVisita}, {@link #impedimentoDaConfirmacao} ou
 * {@link #impedimentoDoPedido}, na posição em que deve valer; {@code validar...} e {@code pode...} a acompanham. Um
 * novo tipo de pedido (por exemplo, a retirada da T136) ganha a sua própria sequência, porque a ordem é outra, e não
 * reaproveita a da visita.
 */
public final class RegraSolicitacao {

    public static final String VISITA_NAO_ESTA_AGENDADA = "VISITA_NAO_ESTA_AGENDADA";
    public static final String VISITA_JA_OCORREU = "VISITA_JA_OCORREU";
    public static final String ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO = "ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO";
    public static final String PARTICIPANTE_RETIRADO = "PARTICIPANTE_RETIRADO";
    public static final String RETIRADA_PENDENTE = "RETIRADA_PENDENTE";
    public static final String PRESENCA_JA_CONFIRMADA = "PRESENCA_JA_CONFIRMADA";
    public static final String PEDIDO_REAGENDAMENTO_PENDENTE = "PEDIDO_REAGENDAMENTO_PENDENTE";
    public static final String MOTIVO_OBRIGATORIO = MaquinaEstadosVisita.MOTIVO_OBRIGATORIO;
    public static final String DATA_PREFERIDA_NO_PASSADO = "DATA_PREFERIDA_NO_PASSADO";
    public static final String VALIDACAO_CAMPOS = "VALIDACAO_CAMPOS";

    /** Mínimo de caracteres do motivo, depois do {@code trim}. */
    public static final int MOTIVO_TAMANHO_MINIMO = MaquinaEstadosVisita.MOTIVO_TAMANHO_MINIMO;
    /** Máximo de caracteres do motivo (coluna {@code motivo} da solicitação). */
    public static final int MOTIVO_TAMANHO_MAXIMO = 500;

    /** Natureza do impedimento: define a exceção (e, na API, o 409 ou o 400). */
    private enum Natureza {
        CONFLITO, VALIDACAO
    }

    /** Impedimento encontrado: o código estável da regra e a mensagem em português. */
    private record Violacao(Natureza natureza, String codigo, String mensagem) {

        static Violacao conflito(String codigo, String mensagem) {
            return new Violacao(Natureza.CONFLITO, codigo, mensagem);
        }

        static Violacao validacao(String codigo, String mensagem) {
            return new Violacao(Natureza.VALIDACAO, codigo, mensagem);
        }

        RuntimeException comoExcecao() {
            return natureza == Natureza.CONFLITO
                    ? new ConflitoRegraException(codigo, mensagem)
                    : new ValidacaoRegraException(codigo, mensagem);
        }
    }

    private RegraSolicitacao() {
    }

    // ---------------------------------------------------------------------------------------------------------
    // Confirmação de presença
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Confirma que a visita pode ter a presença confirmada.
     *
     * @param retiradaPendente há pedido de retirada pendente na participação (a T136 passa a criá-los)
     * @throws ConflitoRegraException 409, com o código da primeira regra violada
     */
    public static void validarConfirmacao(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora) {
        impedimentoDaConfirmacao(visita, estudoStatus, participacaoRetirada, retiradaPendente, agora)
                .ifPresent(v -> {
                    throw v.comoExcecao();
                });
    }

    /** {@code true} quando {@link #validarConfirmacao} não lançaria exceção. */
    public static boolean podeConfirmar(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora) {
        return impedimentoDaConfirmacao(visita, estudoStatus, participacaoRetirada, retiradaPendente, agora)
                .isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------
    // Pedido de reagendamento
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Confirma que a visita aceita um pedido de reagendamento e que os dados digitados são válidos.
     *
     * @param haPedidoPendente a visita já tem um pedido de reagendamento pendente
     * @param motivo           obrigatório, com ao menos 5 e no máximo 500 caracteres depois do {@code trim}
     * @param dataPreferida    opcional; se informada, não pode ser anterior a {@code hoje}
     * @param hoje             o dia de hoje no fuso da aplicação
     * @return o motivo já aparado, para o {@code trim} existir em um só lugar
     * @throws ConflitoRegraException   409, com o código da primeira regra da visita violada
     * @throws ValidacaoRegraException  400 ({@code MOTIVO_OBRIGATORIO}, {@code VALIDACAO_CAMPOS} ou
     *                                  {@code DATA_PREFERIDA_NO_PASSADO})
     */
    public static String validarPedidoReagendamento(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora, boolean haPedidoPendente,
            String motivo, LocalDate dataPreferida, LocalDate hoje) {
        impedimentoDoPedido(visita, estudoStatus, participacaoRetirada, retiradaPendente, agora, haPedidoPendente)
                .ifPresent(v -> {
                    throw v.comoExcecao();
                });
        String aparado = motivo == null ? "" : motivo.trim();
        impedimentoDosDadosDoPedido(aparado, dataPreferida, hoje).ifPresent(v -> {
            throw v.comoExcecao();
        });
        return aparado;
    }

    /**
     * {@code true} quando a visita aceitaria um pedido de reagendamento. Não olha o motivo nem a data preferida:
     * dependem do que o participante vai digitar, e não do estado da visita.
     */
    public static boolean podePedirReagendamento(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora, boolean haPedidoPendente) {
        return impedimentoDoPedido(visita, estudoStatus, participacaoRetirada, retiradaPendente, agora,
                haPedidoPendente).isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------
    // Sequências (a única fonte da ordem das regras)
    // ---------------------------------------------------------------------------------------------------------

    /** As cinco verificações comuns, na ordem das convenções da Sprint 4. */
    private static Optional<Violacao> impedimentoDaVisita(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora) {
        if (!visita.estaAgendada()) {
            return Optional.of(Violacao.conflito(VISITA_NAO_ESTA_AGENDADA, "A visita não está mais agendada."));
        }
        if (!visita.getDataHoraAgendada().isAfter(agora)) {
            return Optional.of(Violacao.conflito(VISITA_JA_OCORREU, "A data e a hora desta visita já passaram."));
        }
        if (estudoStatus != StatusEstudo.RECRUTAMENTO && estudoStatus != StatusEstudo.EXECUCAO) {
            return Optional.of(Violacao.conflito(ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO,
                    "O estudo não está em recrutamento ou execução."));
        }
        if (participacaoRetirada) {
            return Optional.of(Violacao.conflito(PARTICIPANTE_RETIRADO,
                    "A sua participação neste estudo foi encerrada pela retirada."));
        }
        if (retiradaPendente) {
            return Optional.of(Violacao.conflito(RETIRADA_PENDENTE,
                    "Há um pedido de retirada pendente para esta participação."));
        }
        return Optional.empty();
    }

    private static Optional<Violacao> impedimentoDaConfirmacao(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora) {
        Optional<Violacao> comum = impedimentoDaVisita(visita, estudoStatus, participacaoRetirada, retiradaPendente,
                agora);
        if (comum.isPresent()) {
            return comum;
        }
        if (visita.presencaConfirmada()) {
            return Optional.of(Violacao.conflito(PRESENCA_JA_CONFIRMADA,
                    "A presença nesta visita já foi confirmada."));
        }
        return Optional.empty();
    }

    /** Sequência do estado da visita para o pedido; os dados digitados vêm depois, em 400. */
    private static Optional<Violacao> impedimentoDoPedido(VisitaAgendada visita, StatusEstudo estudoStatus,
            boolean participacaoRetirada, boolean retiradaPendente, LocalDateTime agora, boolean haPedidoPendente) {
        Optional<Violacao> comum = impedimentoDaVisita(visita, estudoStatus, participacaoRetirada, retiradaPendente,
                agora);
        if (comum.isPresent()) {
            return comum;
        }
        if (haPedidoPendente) {
            return Optional.of(Violacao.conflito(PEDIDO_REAGENDAMENTO_PENDENTE,
                    "Já há um pedido de reagendamento pendente para esta visita."));
        }
        return Optional.empty();
    }

    /** Dados que o participante digitou; {@code motivoAparado} já passou pelo {@code trim}. */
    private static Optional<Violacao> impedimentoDosDadosDoPedido(String motivoAparado, LocalDate dataPreferida,
            LocalDate hoje) {
        if (motivoAparado.length() < MOTIVO_TAMANHO_MINIMO) {
            return Optional.of(Violacao.validacao(MOTIVO_OBRIGATORIO,
                    "O motivo deve ter ao menos " + MOTIVO_TAMANHO_MINIMO + " caracteres."));
        }
        if (motivoAparado.length() > MOTIVO_TAMANHO_MAXIMO) {
            return Optional.of(Violacao.validacao(VALIDACAO_CAMPOS,
                    "motivo: O motivo deve ter no máximo " + MOTIVO_TAMANHO_MAXIMO + " caracteres."));
        }
        if (dataPreferida != null && dataPreferida.isBefore(hoje)) {
            return Optional.of(Violacao.validacao(DATA_PREFERIDA_NO_PASSADO,
                    "A data preferida não pode ser anterior a hoje."));
        }
        return Optional.empty();
    }
}
