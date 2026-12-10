import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { solicitacoesApi } from '../../../api/solicitacoes'
import { SessaoContext, type Sessao } from '../../../contexts/sessao'
import { rotas } from '../../../routes/router'
import { estudosApi } from '../../../services/recursos'
import type { Estudo } from '../../../types/estudo'
import type { PerfilUsuario } from '../../../types/usuario'

// A API é substituída por dublês; as rotas, os guards e o layout são os reais
vi.mock('../../../services/recursos', () => ({
  autenticacaoApi: {},
  usuariosApi: {},
  estudosApi: { listar: vi.fn(), buscar: vi.fn() },
}))

// Painel da aba Resumo (T146): resolve com o estudo vazio, sem chamar o servidor
vi.mock('../../../api/painel', async () => {
  const { painelVazio } = await import('./painel/painelFixture')
  return { painelApi: { doEstudo: vi.fn().mockResolvedValue(painelVazio), resumoDosEstudos: vi.fn().mockResolvedValue([]) } }
})

// Relatório (T154): abre pelo painel, na mesma página de detalhe
vi.mock('../../../api/relatorio', async () => {
  const { relatorioDemo } = await import('./relatorio/relatorioFixture')
  return { relatorioApi: { gerar: vi.fn().mockResolvedValue(relatorioDemo), baixarCsv: vi.fn() }, salvarArquivo: vi.fn() }
})

vi.mock('../../../api/solicitacoes', () => ({
  solicitacoesApi: {
    listar: vi.fn(),
    pendentes: vi.fn(),
    atender: vi.fn(),
    recusar: vi.fn(),
  },
}))

const buscar = vi.mocked(estudosApi.buscar)
const listar = vi.mocked(estudosApi.listar)
const pendentes = vi.mocked(solicitacoesApi.pendentes)
const listarSolicitacoes = vi.mocked(solicitacoesApi.listar)
const atenderSolicitacao = vi.mocked(solicitacoesApi.atender)

const estudo: Estudo = {
  id: '3f6c1a52-0d1e-4c8b-9a77-5b2e8d4f1c90',
  titulo: 'Estudo de Hipertensão Leve',
  objetivo: 'Avaliar a adesão ao tratamento em adultos com hipertensão leve.',
  responsavel: { id: 'u-pesq', nome: 'Ana Pesquisadora', email: 'ana@clinicalstudy.test' },
  dataInicio: '2026-11-01',
  dataFim: '2027-03-31',
  limiteParticipantes: 30,
  status: 'PLANEJAMENTO',
}

function erroHttp(status: number, mensagem: string): AxiosError {
  const resposta = {
    status,
    statusText: '',
    data: { erro: mensagem },
    headers: {},
    config: { headers: new AxiosHeaders() },
  } as AxiosResponse
  return new AxiosError(mensagem, 'ERR_BAD_REQUEST', undefined, undefined, resposta)
}

function renderizar(perfil: PerfilUsuario, caminho: string) {
  const sessao: Sessao = {
    usuario: { id: 'u-1', nome: 'Usuário de Teste', email: 'teste@clinicalstudy.test', perfil },
    carregando: false,
    entrar: vi.fn(),
    sair: vi.fn(),
  }
  const router = createMemoryRouter(rotas, { initialEntries: [caminho] })
  render(
    <SessaoContext.Provider value={sessao}>
      <RouterProvider router={router} />
    </SessaoContext.Provider>,
  )
  return router
}

function rotulosDasAbas(): string[] {
  const abas = screen.getByRole('navigation', { name: 'Seções do estudo' })
  return within(abas)
    .getAllByRole('link')
    .map((link) => link.textContent ?? '')
}

describe('EstudoDetalhePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    buscar.mockResolvedValue(estudo)
    listar.mockResolvedValue([estudo])
    pendentes.mockResolvedValue({ total: 0, reagendamento: 0, retirada: 0 })
  })

  it('mostra o título, o estado atual e abre a aba Resumo por padrão', async () => {
    const router = renderizar('PESQUISADOR', `/estudos/${estudo.id}`)

    expect(await screen.findByRole('heading', { level: 1, name: estudo.titulo })).toBeInTheDocument()
    expect(screen.getByText(/Estado atual/)).toHaveTextContent('Estado atual: Planejamento')
    // O índice /estudos/:estudoId redireciona para a aba Resumo
    expect(await screen.findByRole('heading', { level: 2, name: 'Resumo' })).toBeInTheDocument()
    expect(screen.getByText(estudo.objetivo)).toBeInTheDocument()
    expect(router.state.location.pathname).toBe(`/estudos/${estudo.id}/resumo`)
    expect(buscar).toHaveBeenCalledWith(estudo.id)
  })

  it('o botão de voltar leva à listagem de estudos', async () => {
    const router = renderizar('COORDENADOR', `/estudos/${estudo.id}/resumo`)

    await userEvent.click(await screen.findByRole('link', { name: 'Voltar para a lista de estudos' }))

    expect(router.state.location.pathname).toBe('/estudos')
  })

  it('mostra ao pesquisador as abas Resumo, Critérios, Visitas, Participantes, Agenda e Solicitações', async () => {
    renderizar('PESQUISADOR', `/estudos/${estudo.id}`)
    await screen.findByRole('heading', { level: 1, name: estudo.titulo })

    expect(rotulosDasAbas()).toEqual(['Resumo', 'Critérios', 'Visitas', 'Participantes', 'Agenda', 'Solicitações'])
  })

  it('mostra ao coordenador as abas Resumo, Candidatos, Participantes, Agenda e Solicitações', async () => {
    renderizar('COORDENADOR', `/estudos/${estudo.id}`)
    await screen.findByRole('heading', { level: 1, name: estudo.titulo })

    expect(rotulosDasAbas()).toEqual(['Resumo', 'Candidatos', 'Participantes', 'Agenda', 'Solicitações'])
    expect(screen.queryByRole('link', { name: 'Editar dados' })).not.toBeInTheDocument()
  })

  it('exibe a contagem de solicitações pendentes no título da aba quando maior que zero', async () => {
    pendentes.mockResolvedValue({ total: 3, reagendamento: 2, retirada: 1 })
    renderizar('COORDENADOR', `/estudos/${estudo.id}`)
    await screen.findByRole('heading', { level: 1, name: estudo.titulo })

    expect(await screen.findByRole('link', { name: 'Solicitações (3)' })).toBeInTheDocument()
  })

  it('não quebra a página de detalhe quando a contagem de solicitações pendentes falha', async () => {
    pendentes.mockRejectedValue(erroHttp(500, 'Erro interno'))
    renderizar('COORDENADOR', `/estudos/${estudo.id}`)

    expect(await screen.findByRole('heading', { level: 1, name: estudo.titulo })).toBeInTheDocument()
    expect(rotulosDasAbas()).toEqual(['Resumo', 'Candidatos', 'Participantes', 'Agenda', 'Solicitações'])
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('atualiza a contagem no título da aba Solicitações após atender um pedido', async () => {
    const pedido = {
      id: 'sol-1',
      tipo: 'REAGENDAMENTO' as const,
      estudoId: estudo.id,
      participacaoId: 'part-1',
      participanteCodigo: 'CAND-002',
      participanteNome: 'Pessoa Sigma (Ficticia)',
      visitaAgendadaId: 'va-1',
      visitaNome: 'Retorno A',
      dataHoraVisita: '2026-12-08T10:00:00-03:00',
      dataHoraAtual: '2026-12-08T10:00:00-03:00',
      janelaInicio: '2026-12-01',
      janelaFim: '2026-12-15',
      motivo: 'Consulta no mesmo horário',
      dataPreferida: '2026-12-11',
      situacao: 'PENDENTE' as const,
      resposta: null,
      respondidoPor: null,
      criadoEm: '2026-12-01T14:20:00-03:00',
      respondidoEm: null,
    }
    pendentes
      .mockResolvedValueOnce({ total: 2, reagendamento: 1, retirada: 1 })
      .mockResolvedValueOnce({ total: 1, reagendamento: 0, retirada: 1 })
    listarSolicitacoes.mockResolvedValue({
      conteudo: [pedido],
      pagina: 0,
      tamanho: 20,
      totalElementos: 1,
      totalPaginas: 1,
    })
    atenderSolicitacao.mockResolvedValue({
      ...pedido,
      situacao: 'ATENDIDA',
      dataHoraAtual: '2026-12-11T10:00:00-03:00',
      dataHoraVisita: '2026-12-11T10:00:00-03:00',
    })

    renderizar('COORDENADOR', `/estudos/${estudo.id}/solicitacoes`)

    expect(await screen.findByRole('link', { name: 'Solicitações (2)' })).toBeInTheDocument()
    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Atender' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(await screen.findByRole('link', { name: 'Solicitações (1)' })).toBeInTheDocument()
  })

  it('navega entre as abas e marca a aba atual', async () => {
    const router = renderizar('PESQUISADOR', `/estudos/${estudo.id}`)
    await screen.findByRole('heading', { level: 1, name: estudo.titulo })

    await userEvent.click(screen.getByRole('link', { name: 'Visitas' }))

    expect(router.state.location.pathname).toBe(`/estudos/${estudo.id}/visitas`)
    expect(screen.getByRole('heading', { level: 2, name: 'Visitas previstas e atividades' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Visitas' })).toHaveAttribute('aria-current', 'page')
  })

  it.each<PerfilUsuario>(['PESQUISADOR', 'COORDENADOR'])(
    'RQ-T154-01: o %s abre o relatório pelo botão do painel, sem aba nova',
    async (perfil) => {
      const router = renderizar(perfil, `/estudos/${estudo.id}`)
      await userEvent.click(await screen.findByRole('link', { name: 'Gerar relatório' }))

      expect(router.state.location.pathname).toBe(`/estudos/${estudo.id}/relatorio`)
      expect(await screen.findByRole('heading', { name: 'Relatório de recrutamento e acompanhamento' })).toBeInTheDocument()
      // o relatório não ganha aba própria: as abas continuam as do perfil
      expect(rotulosDasAbas()).not.toContain('Relatório')
    },
  )

  it.each<PerfilUsuario>(['ADMINISTRADOR', 'PARTICIPANTE'])('RQ-T154-01: o %s não abre o relatório pela URL', async (perfil) => {
    renderizar(perfil, `/estudos/${estudo.id}/relatorio`)

    expect(await screen.findByRole('heading', { name: 'Acesso negado' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Relatório de recrutamento e acompanhamento' })).not.toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Funil de recrutamento' })).not.toBeInTheDocument()
  })

  it('bloqueia a aba de outro perfil acessada direto pela URL', async () => {
    renderizar('COORDENADOR', `/estudos/${estudo.id}/criterios`)

    expect(await screen.findByRole('heading', { name: 'Acesso negado' })).toBeInTheDocument()
  })

  it('mostra erro quando o estudo não existe', async () => {
    buscar.mockRejectedValue(erroHttp(404, `Estudo não encontrado: ${estudo.id}`))
    renderizar('PESQUISADOR', `/estudos/${estudo.id}`)

    expect(await screen.findByRole('heading', { level: 1, name: 'Estudo não encontrado' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('O estudo solicitado não existe ou foi excluído.')
    expect(screen.queryByRole('navigation', { name: 'Seções do estudo' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar para estudos' })).toHaveAttribute('href', '/estudos')
  })

  it('mostra a mensagem da API quando a falha não é de estudo inexistente', async () => {
    buscar.mockRejectedValue(new AxiosError('Network Error', 'ERR_NETWORK'))
    renderizar('PESQUISADOR', `/estudos/${estudo.id}`)

    expect(await screen.findByRole('heading', { level: 1, name: 'Não foi possível carregar o estudo' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível conectar à API')
  })

  it('a listagem de estudos abre a página de detalhe', async () => {
    const router = renderizar('COORDENADOR', '/estudos')

    await userEvent.click(await screen.findByRole('link', { name: estudo.titulo }))

    expect(await screen.findByRole('heading', { level: 1, name: estudo.titulo })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe(`/estudos/${estudo.id}/resumo`)
  })
})
