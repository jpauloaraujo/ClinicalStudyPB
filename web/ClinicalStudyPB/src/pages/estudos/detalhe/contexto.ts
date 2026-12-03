import { useOutletContext } from 'react-router'
import type { Estudo } from '../../../types/estudo'

// Dados que a página de detalhe repassa às abas pelo <Outlet>
export type EstudoDetalheContexto = {
  estudo: Estudo
  // Recarrega o estudo depois de uma alteração feita em uma aba (ex.: mudança de estado)
  recarregar: () => void
  // Recarrega o contador de solicitações pendentes exibido no título da aba Solicitações (T132)
  atualizarPendentes?: () => void
}

export function useEstudoDetalhe(): EstudoDetalheContexto {
  return useOutletContext<EstudoDetalheContexto>()
}
