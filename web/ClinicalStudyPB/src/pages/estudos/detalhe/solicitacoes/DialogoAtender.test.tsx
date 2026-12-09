import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import type { SolicitacaoResponse } from '../../../../api/tipos'
import { erroHttp, estudoBase } from '../../../../test/ambiente'
import { DialogoAtender } from './DialogoAtender'

vi.mock('../../../../api/solicitacoes', () => ({
  solicitacoesApi: {
    listar: vi.fn(),
    pendentes: vi.fn(),
    atender: vi.fn(),
    recusar: vi.fn(),
  },
}))

const atender = vi.mocked(solicitacoesApi.atender)

function solicitacaoBase(extra: Partial<SolicitacaoResponse> = {}): SolicitacaoResponse {
  return {
    id: 'sol-1',
    tipo: 'REAGENDAMENTO',
    estudoId: estudoBase.id,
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
    situacao: 'PENDENTE',
    resposta: null,
    respondidoPor: null,
    criadoEm: '2026-12-01T14:20:00-03:00',
    respondidoEm: null,
    ...extra,
  }
}

describe('DialogoAtender (T134)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('abre acessível com foco no campo de data, limites da janela e preferência preenchida quando válida', () => {
    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={vi.fn()} aoAtender={vi.fn()} />)

    const dialogo = screen.getByRole('dialog', { name: 'Atender solicitação de reagendamento' })
    expect(dialogo).toHaveAttribute('aria-modal', 'true')
    expect(within(dialogo).getByText('CAND-002 · Pessoa Sigma (Ficticia) — Retorno A')).toBeInTheDocument()
    expect(within(dialogo).getByText('08/12/2026 10:00')).toBeInTheDocument()
    expect(within(dialogo).getByText('Consulta no mesmo horário')).toBeInTheDocument()
    expect(within(dialogo).getByText('11/12/2026')).toBeInTheDocument()
    expect(within(dialogo).getByText('01/12/2026 a 15/12/2026')).toBeInTheDocument()

    const campoData = within(dialogo).getByLabelText('Data')
    expect(campoData).toHaveFocus()
    expect(campoData).toHaveValue('2026-12-11')
    expect(campoData).toHaveAttribute('min', '2026-12-01')
    expect(campoData).toHaveAttribute('max', '2026-12-15')
    expect(within(dialogo).getByLabelText('Hora')).toHaveValue('10:00')
  })

  it('usa a data atual e avisa quando a preferência está fora da janela; exibe "Não informada" sem preferência', () => {
    const { rerender } = render(
      <DialogoAtender
        solicitacao={solicitacaoBase({ dataPreferida: '2026-12-28' })}
        aoFechar={vi.fn()}
        aoAtender={vi.fn()}
      />,
    )

    expect(screen.getByLabelText('Data')).toHaveValue('2026-12-08')
    expect(screen.getByRole('status')).toHaveTextContent(
      'A data preferida está fora da janela válida; o campo foi preenchido com a data atual da visita.',
    )

    rerender(
      <DialogoAtender
        key="sem-pref"
        solicitacao={solicitacaoBase({ dataPreferida: null })}
        aoFechar={vi.fn()}
        aoAtender={vi.fn()}
      />,
    )

    expect(screen.getByText('Não informada')).toBeInTheDocument()
    expect(screen.getByLabelText('Data')).toHaveValue('2026-12-08')
  })

  it('valida data e hora obrigatórias no cliente antes de chamar a API', async () => {
    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={vi.fn()} aoAtender={vi.fn()} />)

    await userEvent.clear(screen.getByLabelText('Data'))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(screen.getByText('A data é obrigatória')).toBeInTheDocument()
    expect(atender).not.toHaveBeenCalled()

    await userEvent.type(screen.getByLabelText(/^Data/), '2026-12-12')
    await userEvent.clear(screen.getByLabelText(/^Hora/))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(screen.getByText('A hora é obrigatória')).toBeInTheDocument()
    expect(atender).not.toHaveBeenCalled()
  })

  it('envia a nova data/hora, notifica aoAtender e fecha o diálogo', async () => {
    const resposta = solicitacaoBase({
      situacao: 'ATENDIDA',
      dataHoraAtual: '2026-12-12T14:30:00-03:00',
      dataHoraVisita: '2026-12-12T14:30:00-03:00',
    })
    atender.mockResolvedValue(resposta)
    const aoAtender = vi.fn()
    const aoFechar = vi.fn()

    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoAtender={aoAtender} />)

    await userEvent.clear(screen.getByLabelText('Data'))
    await userEvent.type(screen.getByLabelText('Data'), '2026-12-12')
    await userEvent.clear(screen.getByLabelText('Hora'))
    await userEvent.type(screen.getByLabelText('Hora'), '14:30')
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(atender).toHaveBeenCalledWith('sol-1', { dataHora: '2026-12-12T14:30' })
    expect(aoAtender).toHaveBeenCalledWith(resposta)
    expect(aoFechar).toHaveBeenCalledTimes(1)
  })

  it('desabilita botões e bloqueia Escape enquanto o envio está em andamento', async () => {
    let resolver!: (valor: SolicitacaoResponse) => void
    atender.mockReturnValue(
      new Promise<SolicitacaoResponse>((resolve) => {
        resolver = resolve
      }),
    )
    const aoFechar = vi.fn()
    const aoAtender = vi.fn()

    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoAtender={aoAtender} />)

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(screen.getByRole('button', { name: 'Salvando…' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled()
    await userEvent.keyboard('{Escape}')
    expect(aoFechar).not.toHaveBeenCalled()
    expect(atender).toHaveBeenCalledTimes(1)

    resolver(solicitacaoBase({ situacao: 'ATENDIDA' }))
    await screen.findByRole('button', { name: 'Confirmar atendimento' }).catch(() => undefined)
    expect(aoAtender).toHaveBeenCalledTimes(1)
    expect(aoFechar).toHaveBeenCalledTimes(1)
  })

  it('mostra erros de janela e passado no campo de data e erros de regra no alerta geral', async () => {
    atender
      .mockRejectedValueOnce(erroHttp(409, 'Fora da janela', 'DATA_FORA_DA_JANELA'))
      .mockRejectedValueOnce(erroHttp(400, 'No passado', 'DATA_NO_PASSADO'))
      .mockRejectedValueOnce(erroHttp(409, 'Encerrado', 'ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO'))
    const aoFechar = vi.fn()

    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoAtender={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))
    expect(await screen.findByText(/A data está fora da janela válida desta visita \(01\/12\/2026 a 15\/12\/2026\)/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))
    expect(await screen.findByText('A nova data da visita não pode ser anterior a hoje.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O estudo não está em recrutamento nem em execução: não é possível atender reagendamentos.',
    )
    expect(aoFechar).not.toHaveBeenCalled()
  })

  it('trata SOLICITACAO_JA_RESPONDIDA chamando aoJaRespondida e fechando, ou exibindo alerta sem callback', async () => {
    atender.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const aoJaRespondida = vi.fn()
    const aoFechar = vi.fn()

    const { unmount } = render(
      <DialogoAtender
        solicitacao={solicitacaoBase()}
        aoFechar={aoFechar}
        aoAtender={vi.fn()}
        aoJaRespondida={aoJaRespondida}
      />,
    )

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))
    expect(aoJaRespondida).toHaveBeenCalledWith(expect.stringContaining('Esta solicitação já foi respondida'))
    expect(aoFechar).toHaveBeenCalledTimes(1)
    unmount()

    atender.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const aoFecharSemCallback = vi.fn()
    render(<DialogoAtender solicitacao={solicitacaoBase()} aoFechar={aoFecharSemCallback} aoAtender={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Esta solicitação já foi respondida')
    expect(aoFecharSemCallback).not.toHaveBeenCalled()
  })

  it('fecha por Cancelar e por Escape sem chamar a API', async () => {
    const aoFechar = vi.fn()
    const { rerender } = render(
      <DialogoAtender solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoAtender={vi.fn()} />,
    )

    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(aoFechar).toHaveBeenCalledTimes(1)

    rerender(<DialogoAtender key="esc" solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoAtender={vi.fn()} />)
    await userEvent.keyboard('{Escape}')
    expect(aoFechar).toHaveBeenCalledTimes(2)
    expect(atender).not.toHaveBeenCalled()
  })
})
