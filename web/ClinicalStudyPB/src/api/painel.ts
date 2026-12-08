import { api } from '../services/api'
import type { PainelEstudoResponse, ResumoDoEstudoResponse } from './tipos'

// Painel de indicadores (RF21, T146/T147). As definições de cada número estão em docs/sprint4/indicadores-do-painel.md.
export const painelApi = {
  // Operação 10: indicadores de um estudo, todos calculados no mesmo instante (geradoEm)
  doEstudo: async (estudoId: string) =>
    (await api.get<PainelEstudoResponse>(`/api/estudos/${estudoId}/painel`)).data,
  // Operação 11: uma linha por estudo, do que tem mais pendências para o que tem menos
  resumoDosEstudos: async () => (await api.get<ResumoDoEstudoResponse[]>('/api/paineis/estudos')).data,
}
