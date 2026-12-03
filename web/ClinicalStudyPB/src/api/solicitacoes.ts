import { api } from '../services/api'
import type {
  AtendimentoRequest,
  ContagemPendentesResponse,
  PaginaSolicitacoes,
  RecusaRequest,
  SituacaoSolicitacao,
  SolicitacaoResponse,
  TipoSolicitacao,
} from './tipos'

// Filtros das solicitações do estudo (T132): página base 0, tamanho padrão 20.
export type FiltroSolicitacoes = {
  tipo?: TipoSolicitacao
  situacao?: SituacaoSolicitacao
  pagina?: number
  tamanho?: number
}

// Solicitações dos participantes de um estudo (RF19/RF20, T132).
export const solicitacoesApi = {
  listar: async (estudoId: string, filtro: FiltroSolicitacoes = {}) =>
    (await api.get<PaginaSolicitacoes>(`/api/estudos/${estudoId}/solicitacoes`, { params: filtro })).data,
  pendentes: async (estudoId: string) =>
    (await api.get<ContagemPendentesResponse>(`/api/estudos/${estudoId}/solicitacoes/pendentes`)).data,
  atender: async (solicitacaoId: string, dados: AtendimentoRequest) =>
    (await api.post<SolicitacaoResponse>(`/api/solicitacoes/${solicitacaoId}/atendimento`, dados)).data,
  recusar: async (solicitacaoId: string, dados: RecusaRequest) =>
    (await api.post<SolicitacaoResponse>(`/api/solicitacoes/${solicitacaoId}/recusa`, dados)).data,
}
