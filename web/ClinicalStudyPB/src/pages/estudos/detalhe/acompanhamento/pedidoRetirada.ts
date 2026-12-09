import type { VisitaDoHistorico } from '../../../../api/tipos'

export const MOTIVO_RETIRADA_MINIMO = 5

// Motivo usado quando o participante não informou um (ou informou menos que o mínimo do RF16): ajuste 8 da T140.
export const MOTIVO_PADRAO_DO_PEDIDO = 'Retirada solicitada pelo participante pelo aplicativo'

/** Motivo inicial do diálogo ao efetivar um pedido: o motivo do pedido, ou o texto padrão se vazio/curto demais. */
export function motivoInicialDoPedido(motivo: string | null | undefined): string {
  const limpo = motivo?.trim() ?? ''
  return limpo.length >= MOTIVO_RETIRADA_MINIMO ? limpo : MOTIVO_PADRAO_DO_PEDIDO
}

/** Quantos pedidos de reagendamento pendentes a retirada vai recusar (vêm das visitas do histórico já carregado). */
export function contarReagendamentosPendentes(visitas: VisitaDoHistorico[]): number {
  return visitas.reduce(
    (total, visita) =>
      total + (visita.solicitacoes ?? []).filter((s) => s.tipo === 'REAGENDAMENTO' && s.situacao === 'PENDENTE').length,
    0,
  )
}
