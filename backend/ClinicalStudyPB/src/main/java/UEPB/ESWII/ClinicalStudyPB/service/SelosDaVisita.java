package UEPB.ESWII.ClinicalStudyPB.service;

import UEPB.ESWII.ClinicalStudyPB.domain.model.SolicitacaoParticipante;

/**
 * O que o app precisa saber, além da visita, para mostrar os selos e os botões do RF19 sem outra chamada (T125).
 *
 * <p>É o ponto único para um campo novo da visita do participante: a T133, a T137 e as seguintes acrescentam um
 * componente aqui e na montagem de {@link MinhasVisitasService}, sem mudar a assinatura de
 * {@code MinhaVisitaResponse.de} a cada vez. Os booleanos vêm sempre da {@code RegraSolicitacao}, a mesma que
 * produz o 409: a tela não repete regra.</p>
 *
 * @param pedidoPendente          pedido de reagendamento pendente da visita, ou {@code null}
 * @param podeConfirmar           a confirmação de presença seria aceita agora
 * @param podePedirReagendamento  um pedido de reagendamento seria aceito agora (sem olhar motivo nem data)
 * @param retiradaPendente        há pedido de retirada pendente na participação da visita
 */
public record SelosDaVisita(SolicitacaoParticipante pedidoPendente, boolean podeConfirmar,
        boolean podePedirReagendamento, boolean retiradaPendente) {

    /** Visita sem ação possível e sem pedido: o histórico (RQ-T125-08), cujas visitas já têm desfecho. */
    public static SelosDaVisita semAcoes(boolean retiradaPendente) {
        return new SelosDaVisita(null, false, false, retiradaPendente);
    }
}
