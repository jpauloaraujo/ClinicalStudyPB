import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { agendamentoApi } from '../../../../api/agendamento'
import { visitasAgendadasApi } from '../../../../api/visitasAgendadas'
import { visitaAgendadaBase } from '../../../../test/visitaAgendada'
import type { AgendaItemResponse, PaginaAgenda } from '../../../../api/tipos'
import { erroHttp, renderizarAba } from '../../../../test/ambiente'
import type { PerfilUsuario } from '../../../../types/usuario'
import { AbaAgenda } from './AbaAgenda'
import { estudoEmRecrutamento, itemDaAgenda } from './agendamentoFixture'

vi.mock('../../../../api/agendamento', () => ({
  agendamentoApi: {
    visitasDoParticipante: vi.fn(),
    agendar: vi.fn(),
    reagendar: vi.fn(),
    agenda: vi.fn(),
    participantesDaAgenda: vi.fn(),
  },
}))

vi.mock('../../../../api/visitasAgendadas', () => ({
  visitasAgendadasApi: { buscar: vi.fn(), registrarDesfecho: vi.fn() },
}))

const agenda = vi.mocked(agendamentoApi.agenda)
const registrarDesfecho = vi.mocked(visitasAgendadasApi.registrarDesfecho)

function pagina(conteudo: AgendaItemResponse[], extra: Partial<PaginaAgenda> = {}): PaginaAgenda {
  return { conteudo, pagina: 0, tamanho: 20, totalElementos: conteudo.length, totalPaginas: conteudo.length ? 1 : 0, ...extra }
}

const primeiro = itemDaAgenda()
const segundo = itemDaAgenda({
  visitaAgendadaId: 'va-2',
  participanteCodigo: 'CAND-002',
  participanteNome: 'Pessoa Iota (Ficticia)',
  visitaNome: 'Triagem',
  dataHora: '2026-11-26T15:00:00-03:00',
  situacao: 'REALIZADA',
})

function renderizar(perfil: PerfilUsuario = 'COORDENADOR', caminho = '/') {
  renderizarAba(<AbaAgenda />, { perfil, estudo: estudoEmRecrutamento, caminho })
}

describe('AbaAgenda (T77)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    agenda.mockResolvedValue(pagina([primeiro, segundo]))
  })

  it('lista a agenda do estudo com data e hora, participante, visita e situação', async () => {
    renderizar()

    const regiao = await screen.findByRole('region', { name: 'Agenda do estudo' })
    expect(agenda).toHaveBeenCalledWith(estudoEmRecrutamento.id, {
      de: undefined, ate: undefined, situacao: undefined, confirmada: undefined, pagina: 0, tamanho: 20,
    })
    const linha1 = within(regiao).getByRole('row', { name: /CAND-001/ })
    expect(within(linha1).getByText('25/11/2026 09:30')).toBeInTheDocument()
    expect(within(linha1).getByText('CAND-001 · Pessoa Teta (Ficticia)')).toBeInTheDocument()
    expect(within(linha1).getByText('Retorno 30 dias')).toBeInTheDocument()
    expect(within(linha1).getByText('Agendada')).toBeInTheDocument()
    expect(within(regiao).getByRole('row', { name: /CAND-002/ })).toBeInTheDocument()
    expect(screen.getByText('Página 1 de 1 · 2 visitas')).toBeInTheDocument()
  })

  it('cada linha tem o link para a tela da visita', async () => {
    renderizar()

    const link = await screen.findByRole('link', { name: 'Abrir a visita Retorno 30 dias de CAND-001' })
    expect(link).toHaveAttribute(
      'href',
      `/estudos/${estudoEmRecrutamento.id}/participantes/${primeiro.participacaoId}/visitas/va-1`,
    )
  })

  it('o coordenador vê Reagendar só nas visitas agendadas (ponto de encaixe AcoesDaVisita)', async () => {
    renderizar()

    const agendada = await screen.findByRole('row', { name: /CAND-001/ })
    expect(within(agendada).getByRole('button', { name: 'Reagendar Retorno 30 dias' })).toBeInTheDocument()
    const realizada = screen.getByRole('row', { name: /CAND-002/ })
    expect(within(realizada).queryByRole('button')).not.toBeInTheDocument()
  })

  it('o pesquisador vê a agenda em leitura, sem botões de escrita', async () => {
    renderizar('PESQUISADOR')

    expect(await screen.findByRole('row', { name: /CAND-001/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Reagendar/ })).not.toBeInTheDocument()
  })

  it('filtra por período e situação, e limpar os filtros restaura a lista', async () => {
    renderizar()
    await screen.findByRole('row', { name: /CAND-001/ })

    await userEvent.type(screen.getByLabelText('De'), '2026-11-25')
    await userEvent.type(screen.getByLabelText('Até'), '2026-11-30')
    await userEvent.selectOptions(screen.getByLabelText('Situação'), 'AGENDADA')

    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, {
      de: '2026-11-25', ate: '2026-11-30', situacao: 'AGENDADA', confirmada: undefined, pagina: 0, tamanho: 20,
    })

    await userEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }))

    expect(screen.getByLabelText('De')).toHaveValue('')
    expect(screen.getByLabelText('Até')).toHaveValue('')
    expect(screen.getByLabelText('Situação')).toHaveValue('')
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, {
      de: undefined, ate: undefined, situacao: undefined, confirmada: undefined, pagina: 0, tamanho: 20,
    })
  })

  it('período invertido avisa e não chama o servidor', async () => {
    renderizar()
    await screen.findByRole('row', { name: /CAND-001/ })
    const chamadas = agenda.mock.calls.length

    await userEvent.type(screen.getByLabelText('De'), '2026-11-30')
    await userEvent.type(screen.getByLabelText('Até'), '2026-11-01')

    expect(await screen.findByRole('alert')).toHaveTextContent('A data inicial não pode ser posterior à data final.')
    // Só as chamadas feitas antes de o período ficar inválido (De sozinho é válido)
    expect(agenda.mock.calls.length).toBe(chamadas + 1)
  })

  it('pagina: Próxima e Anterior pedem a página certa', async () => {
    agenda.mockResolvedValue(pagina([primeiro], { totalElementos: 25, totalPaginas: 2 }))
    renderizar()

    expect(await screen.findByText('Página 1 de 2 · 25 visitas')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()

    agenda.mockResolvedValue(pagina([segundo], { pagina: 1, totalElementos: 25, totalPaginas: 2 }))
    await userEvent.click(screen.getByRole('button', { name: 'Próxima' }))

    expect(await screen.findByText('Página 2 de 2 · 25 visitas')).toBeInTheDocument()
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, expect.objectContaining({ pagina: 1, tamanho: 20 }))
    expect(screen.getByRole('button', { name: 'Próxima' })).toBeDisabled()
  })

  it('lista vazia sem filtros e com filtros mostram textos claros', async () => {
    agenda.mockResolvedValue(pagina([]))
    renderizar()

    expect(await screen.findByText('Nenhuma visita agendada neste estudo ainda.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Situação'), 'CANCELADA')

    expect(await screen.findByText('Nenhuma visita no período.')).toBeInTheDocument()
  })

  it('Registrar desfecho (T83) pela linha: atualiza a agenda, troca o selo e mantém a confirmação', async () => {
    registrarDesfecho.mockResolvedValue({ ...visitaAgendadaBase, situacao: 'AUSENTE' })
    renderizar()
    const linha = await screen.findByRole('row', { name: /CAND-001/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Registrar desfecho' }))

    // Depois do desfecho a agenda é recarregada e a visita já vem como AUSENTE
    agenda.mockResolvedValue(pagina([{ ...primeiro, situacao: 'AUSENTE' }, segundo]))
    await userEvent.click(screen.getByRole('radio', { name: 'Ausente' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar' }))

    const atualizada = await screen.findByRole('row', { name: /CAND-001/ })
    expect(within(atualizada).getByText('Ausente')).toHaveClass('selo')
    expect(within(atualizada).queryByRole('button')).not.toBeInTheDocument()
    expect(within(atualizada).getByRole('status')).toHaveTextContent('Desfecho registrado: visita ausente.')
    expect(registrarDesfecho).toHaveBeenCalledWith(primeiro.visitaAgendadaId, expect.objectContaining({ tipo: 'AUSENTE' }))
  })

  it('mostra o erro do servidor e permite tentar de novo', async () => {
    agenda.mockRejectedValueOnce(erroHttp(500, 'Erro interno do servidor'))
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno do servidor')
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('row', { name: /CAND-001/ })).toBeInTheDocument()
  })

  it('indica o carregamento enquanto a agenda não chega', async () => {
    agenda.mockReturnValue(new Promise(() => {}))
    renderizar()

    expect(await screen.findByText('Carregando agenda…')).toBeInTheDocument()
  })

  it.each<PerfilUsuario>(['COORDENADOR', 'PESQUISADOR'])(
    'T133 (RQ-T133-01): mostra o selo "Presença confirmada" com data e hora no texto acessível para %s',
    async (perfil) => {
      agenda.mockResolvedValue(
        pagina([itemDaAgenda({ presencaConfirmadaEm: '2026-11-20T14:30:00-03:00' }), segundo]),
      )
      renderizar(perfil)

      const confirmada = await screen.findByRole('row', { name: /CAND-001/ })
      const selo = within(confirmada).getByText('Presença confirmada')
      expect(selo).toHaveClass('selo--confirmada')
      expect(selo).toHaveTextContent('Presença confirmada em 20/11/2026 14:30')
      if (perfil === 'PESQUISADOR') {
        expect(within(confirmada).queryByRole('button')).not.toBeInTheDocument()
      }

      const semConfirmacao = screen.getByRole('row', { name: /CAND-002/ })
      expect(within(semConfirmacao).queryByText('Presença confirmada')).not.toBeInTheDocument()
    },
  )

  it('T133 (RQ-T133-05): filtro "Somente confirmadas" lê da URL, envia confirmada=true e volta para a página 0', async () => {
    agenda.mockResolvedValue(pagina([primeiro], { totalElementos: 25, totalPaginas: 2 }))
    renderizar('COORDENADOR', '/?confirmada=true')

    await screen.findByRole('row', { name: /CAND-001/ })
    const caixa = screen.getByLabelText('Somente confirmadas')
    expect(caixa).toBeChecked()
    expect(agenda).toHaveBeenCalledWith(estudoEmRecrutamento.id, {
      de: undefined, ate: undefined, situacao: undefined, confirmada: true, pagina: 0, tamanho: 20,
    })

    // Avança para a página 1 e desmarca o filtro: deve voltar para a página 0
    agenda.mockResolvedValue(pagina([segundo], { pagina: 1, totalElementos: 25, totalPaginas: 2 }))
    await userEvent.click(screen.getByRole('button', { name: 'Próxima' }))
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, expect.objectContaining({ pagina: 1, confirmada: true }))

    await userEvent.click(caixa)
    expect(caixa).not.toBeChecked()
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, {
      de: undefined, ate: undefined, situacao: undefined, confirmada: undefined, pagina: 0, tamanho: 20,
    })
  })

  it('T146 (RQ-T146-05/08): ?atrasada=true envia o filtro, mostra que está ativo e permite removê-lo', async () => {
    renderizar('PESQUISADOR', '/?atrasada=true')

    await screen.findByRole('row', { name: /CAND-001/ })
    expect(agenda).toHaveBeenCalledWith(estudoEmRecrutamento.id, expect.objectContaining({ atrasada: true, pagina: 0 }))
    expect(screen.getByRole('status')).toHaveTextContent('Somente visitas atrasadas')

    await userEvent.click(screen.getByRole('button', { name: 'Remover este filtro' }))
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, expect.objectContaining({ atrasada: undefined }))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('T146 (RQ-T146-05): ?atrasada=false lista as pendentes a partir de agora', async () => {
    renderizar('COORDENADOR', '/?atrasada=false')

    await screen.findByRole('row', { name: /CAND-001/ })
    expect(agenda).toHaveBeenCalledWith(estudoEmRecrutamento.id, expect.objectContaining({ atrasada: false }))
    expect(screen.getByRole('status')).toHaveTextContent('Somente visitas pendentes')
  })

  it('T146 (RQ-T146-08): escolher uma situação diferente de Agendada desfaz o filtro de atrasadas', async () => {
    renderizar('COORDENADOR', '/?atrasada=true')
    await screen.findByRole('row', { name: /CAND-001/ })

    await userEvent.selectOptions(screen.getByLabelText('Situação'), 'REALIZADA')
    expect(agenda).toHaveBeenLastCalledWith(
      estudoEmRecrutamento.id, expect.objectContaining({ situacao: 'REALIZADA', atrasada: undefined }),
    )
  })

  it('T146 (RQ-T146-09): lê situação, confirmada e período da URL; valor desconhecido é ignorado', async () => {
    renderizar('COORDENADOR', '/?situacao=AUSENTE&confirmada=true&ate=2026-12-07&de=lixo')

    await screen.findByRole('row', { name: /CAND-001/ })
    expect(agenda).toHaveBeenCalledWith(estudoEmRecrutamento.id, {
      de: undefined, ate: '2026-12-07', situacao: 'AUSENTE', confirmada: true, atrasada: undefined, pagina: 0, tamanho: 20,
    })
    expect(screen.getByLabelText('Situação')).toHaveValue('AUSENTE')
    expect(screen.getByLabelText('Até')).toHaveValue('2026-12-07')

    await userEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }))
    expect(agenda).toHaveBeenLastCalledWith(estudoEmRecrutamento.id, expect.objectContaining({
      ate: undefined, situacao: undefined, confirmada: undefined,
    }))
  })
})
