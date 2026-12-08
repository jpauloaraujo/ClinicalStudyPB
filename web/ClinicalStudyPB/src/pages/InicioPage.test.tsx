import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { painelApi } from '../api/painel'
import type { ResumoDoEstudoResponse } from '../api/tipos'
import { SessaoContext } from '../contexts/sessao'
import { erroHttp, sessaoDe } from '../test/ambiente'
import type { PerfilUsuario } from '../types/usuario'
import { InicioPage } from './InicioPage'

vi.mock('../api/painel', () => ({ painelApi: { doEstudo: vi.fn(), resumoDosEstudos: vi.fn() } }))

const resumoDosEstudos = vi.mocked(painelApi.resumoDosEstudos)

// Ordem do servidor: mais pendências primeiro e, no empate, título
const estudos: ResumoDoEstudoResponse[] = [
  { estudoId: 'e-2', titulo: 'Demo - Solicitações do participante', status: 'EXECUCAO', incluidos: 5, limite: 8,
    visitasAtrasadas: 1, pedidosPendentes: 3 },
  { estudoId: 'e-3', titulo: 'Zeta (Ficticio)', status: 'EXECUCAO', incluidos: 2, limite: 4, visitasAtrasadas: 1,
    pedidosPendentes: 0 },
  { estudoId: 'e-1', titulo: 'Alfa (Ficticio)', status: 'RECRUTAMENTO', incluidos: 0, limite: 10, visitasAtrasadas: 0,
    pedidosPendentes: 0 },
]

function renderizar(perfil: PerfilUsuario) {
  render(
    <SessaoContext.Provider value={sessaoDe(perfil)}>
      <MemoryRouter>
        <InicioPage />
      </MemoryRouter>
    </SessaoContext.Provider>,
  )
}

describe('InicioPage com a visão geral dos estudos (T147)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    resumoDosEstudos.mockResolvedValue(estudos)
  })

  it.each<PerfilUsuario>(['PESQUISADOR', 'COORDENADOR'])(
    'RQ-T147-01/02: %s vê a tabela com estudo, estado, incluídos/limite, atrasadas e pedidos',
    async (perfil) => {
      renderizar(perfil)

      const tabela = await screen.findByRole('table')
      expect(within(tabela).getAllByRole('columnheader').map((c) => c.textContent)).toEqual([
        'Estudo', 'Estado', 'Incluídos', 'Visitas atrasadas', 'Pedidos pendentes', 'Atenção',
      ])
      const linha = within(tabela).getByRole('row', { name: /Demo - Solicitações do participante/ })
      expect(within(linha).getByText('Execução')).toBeInTheDocument()
      expect(within(linha).getByText('5 de 8')).toBeInTheDocument()
      expect(within(linha).getAllByRole('cell').map((c) => c.textContent)).toEqual([
        'Execução', '5 de 8', '1', '3', 'Requer atenção',
      ])
      expect(resumoDosEstudos).toHaveBeenCalledTimes(1)
    },
  )

  it('RQ-T147-01: o administrador vê só os atalhos e a API não é chamada', () => {
    renderizar('ADMINISTRADOR')

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Olá, Usuário de Teste')
    expect(screen.getAllByRole('link').length).toBeGreaterThan(0)
    expect(screen.queryByRole('heading', { name: 'Visão geral dos estudos' })).not.toBeInTheDocument()
    expect(resumoDosEstudos).not.toHaveBeenCalled()
  })

  it('RQ-T147-03: mantém a ordem devolvida pelo servidor', async () => {
    renderizar('COORDENADOR')

    const tabela = await screen.findByRole('table')
    const titulos = within(tabela).getAllByRole('rowheader').map((celula) => celula.textContent)
    expect(titulos).toEqual(['Demo - Solicitações do participante', 'Zeta (Ficticio)', 'Alfa (Ficticio)'])
  })

  it('RQ-T147-04: cada linha leva ao painel do estudo por link com nome acessível', async () => {
    renderizar('PESQUISADOR')

    expect(await screen.findByRole('link', { name: 'Abrir o painel de Zeta (Ficticio)' })).toHaveAttribute(
      'href', '/estudos/e-3/resumo',
    )
    expect(screen.getByRole('link', { name: 'Abrir o painel de Alfa (Ficticio)' })).toHaveAttribute(
      'href', '/estudos/e-1/resumo',
    )
  })

  it('RQ-T147-06: a pendência é dita em texto, não só pela cor', async () => {
    renderizar('COORDENADOR')

    const tabela = await screen.findByRole('table')
    expect(within(within(tabela).getByRole('row', { name: /Zeta/ })).getByText('Requer atenção')).toBeInTheDocument()
    expect(within(within(tabela).getByRole('row', { name: /Alfa/ })).getByText('Em dia')).toBeInTheDocument()
  })

  it('RQ-T147-05: sem estudos, avisa e mantém os atalhos', async () => {
    resumoDosEstudos.mockResolvedValue([])
    renderizar('PESQUISADOR')

    expect(await screen.findByText('Nenhum estudo cadastrado.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.getByRole('list')).toBeInTheDocument()
  })

  it('RQ-T147-05: indica o carregamento e, no erro, mantém os atalhos e permite tentar de novo', async () => {
    resumoDosEstudos.mockRejectedValueOnce(erroHttp(500, 'Falha no servidor'))
    renderizar('COORDENADOR')

    expect(screen.getByText('Carregando estudos…')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar a visão geral dos estudos.')
    expect(screen.getByRole('list')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('table')).toBeInTheDocument()
    expect(resumoDosEstudos).toHaveBeenCalledTimes(2)
  })
})
