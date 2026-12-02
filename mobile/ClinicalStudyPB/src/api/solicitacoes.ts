import { requisitar } from './cliente';
import type { components } from './schema-sprint4';
import type { MinhaVisita } from './visitas';

export type MinhaSolicitacao = components['schemas']['MinhaSolicitacaoResponse'];
export type PedidoReagendamento = components['schemas']['PedidoReagendamentoRequest'];

// RF19 (T126): confirmação de presença e pedidos do participante. A conta vem do token; nenhuma chamada leva id de
// participante. Pedido novo (ex.: retirada, T139) entra como mais um método deste objeto.
export const solicitacoesApi = {
  /** Confirma a presença; devolve a visita já atualizada. */
  confirmar: (visitaId: string) =>
    requisitar<MinhaVisita>(`/api/me/visitas/${visitaId}/confirmacao`, { method: 'POST' }),
  pedirReagendamento: (visitaId: string, corpo: PedidoReagendamento) =>
    requisitar<MinhaSolicitacao>(`/api/me/visitas/${visitaId}/pedidos-reagendamento`, {
      method: 'POST',
      body: JSON.stringify(corpo),
    }),
  /** Pedidos da conta, do mais recente para o mais antigo. */
  listar: () => requisitar<MinhaSolicitacao[]>('/api/me/pedidos'),
};
