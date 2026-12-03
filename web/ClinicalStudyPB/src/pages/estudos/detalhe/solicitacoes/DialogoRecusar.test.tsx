import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import type { SolicitacaoResponse } from '../../../../api/tipos'
import { erroHttp, estudoBase } from '../../../../test/ambiente'
import { DialogoRecusar } from './DialogoRecusar'

vi.mock('../../../../api/solicitacoes', () => ({
  solicitacoesApi: {
    listar: vi.fn(),
    pendentes: vi.fn(),
    atender: vi.fn(),
    recusar: vi.fn(),
  },
}))

const recusar = vi.mocked(solicitacoesApi.recusar)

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

describe('DialogoRecusar (T134)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('abre acessível com foco no campo de resposta, motivo visível e contador ao vivo', async () => {
    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={vi.fn()} aoRecusar={vi.fn()} />)

    const dialogo = screen.getByRole('dialog', { name: 'Recusar solicitação' })
    expect(dialogo).toHaveAttribute('aria-modal', 'true')
    expect(within(dialogo).getByText('Consulta no mesmo horário')).toBeInTheDocument()

    const campo = within(dialogo).getByLabelText('Resposta ao participante')
    expect(campo).toHaveFocus()
    expect(campo).toHaveAttribute('maxLength', '500')
    expect(within(dialogo).getByText('0/500 · mínimo de 5 caracteres')).toBeInTheDocument()

    await userEvent.type(campo, 'Sem agenda')
    expect(within(dialogo).getByText('10/500 · mínimo de 5 caracteres')).toBeInTheDocument()
  })

  it('valida resposta vazia, só espaços e curta antes de avançar para a confirmação', async () => {
    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={vi.fn()} aoRecusar={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(screen.getByText('Informe a resposta da recusa, com ao menos 5 caracteres.')).toBeInTheDocument()

    const campo = screen.getByLabelText(/^Resposta ao participante/)
    await userEvent.type(campo, '     ')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(screen.getByText('Informe a resposta da recusa, com ao menos 5 caracteres.')).toBeInTheDocument()

    await userEvent.clear(campo)
    await userEvent.type(campo, '  ab  ')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    expect(screen.getByText('Informe a resposta da recusa, com ao menos 5 caracteres.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog', { name: 'Confirmar recusa da solicitação' })).not.toBeInTheDocument()
    expect(recusar).not.toHaveBeenCalled()
  })

  it('etapa de confirmação mostra a resposta aparada, permite Voltar preservando texto e envia ao confirmar', async () => {
    const atualizada = solicitacaoBase({ situacao: 'RECUSADA', resposta: 'Sem vaga nesta semana' })
    recusar.mockResolvedValue(atualizada)
    const aoRecusar = vi.fn()
    const aoFechar = vi.fn()

    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoRecusar={aoRecusar} />)

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), '  Sem vaga nesta semana  ')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))

    const confirmacao = screen.getByRole('dialog', { name: 'Confirmar recusa da solicitação' })
    expect(within(confirmacao).getByText('Sem vaga nesta semana')).toBeInTheDocument()
    expect(within(confirmacao).getByRole('button', { name: 'Confirmar recusa' })).toHaveFocus()

    await userEvent.click(within(confirmacao).getByRole('button', { name: 'Voltar' }))
    expect(screen.getByLabelText('Resposta ao participante')).toHaveValue('  Sem vaga nesta semana  ')

    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(recusar).toHaveBeenCalledWith('sol-1', { resposta: 'Sem vaga nesta semana' })
    expect(aoRecusar).toHaveBeenCalledWith(atualizada)
    expect(aoFechar).toHaveBeenCalledTimes(1)
  })

  it('desabilita botões e bloqueia Escape enquanto a recusa está sendo enviada', async () => {
    let resolver!: (valor: SolicitacaoResponse) => void
    recusar.mockReturnValue(
      new Promise<SolicitacaoResponse>((resolve) => {
        resolver = resolve
      }),
    )
    const aoFechar = vi.fn()
    const aoRecusar = vi.fn()

    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoRecusar={aoRecusar} />)

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem disponibilidade')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(screen.getByRole('button', { name: 'Recusando…' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Voltar' })).toBeDisabled()
    await userEvent.keyboard('{Escape}')
    expect(aoFechar).not.toHaveBeenCalled()
    expect(recusar).toHaveBeenCalledTimes(1)

    resolver(solicitacaoBase({ situacao: 'RECUSADA', resposta: 'Sem disponibilidade' }))
    await screen.findByRole('button', { name: 'Confirmar recusa' }).catch(() => undefined)
    expect(aoRecusar).toHaveBeenCalledTimes(1)
    expect(aoFechar).toHaveBeenCalledTimes(1)
  })

  it('erro RESPOSTA_OBRIGATORIA volta ao formulário com erro no campo; erro de regra fica no alerta da confirmação', async () => {
    recusar
      .mockRejectedValueOnce(erroHttp(400, 'Curta demais', 'RESPOSTA_OBRIGATORIA'))
      .mockRejectedValueOnce(erroHttp(409, 'Não pode recusar', 'RETIRADA_NAO_PODE_SER_RECUSADA'))
    const aoFechar = vi.fn()

    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoRecusar={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem agenda na semana')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(await screen.findByRole('dialog', { name: 'Recusar solicitação' })).toBeInTheDocument()
    expect(screen.getByText('Informe a resposta da recusa, com ao menos 5 caracteres.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Pedidos de retirada não podem ser recusados.')
    expect(screen.getByRole('dialog', { name: 'Confirmar recusa da solicitação' })).toBeInTheDocument()
    expect(aoFechar).not.toHaveBeenCalled()
  })

  it('trata SOLICITACAO_JA_RESPONDIDA notificando aoJaRespondida e fechando, ou exibindo alerta sem callback', async () => {
    recusar.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const aoJaRespondida = vi.fn()
    const aoFechar = vi.fn()

    const { unmount } = render(
      <DialogoRecusar
        solicitacao={solicitacaoBase()}
        aoFechar={aoFechar}
        aoRecusar={vi.fn()}
        aoJaRespondida={aoJaRespondida}
      />,
    )

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem disponibilidade')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(aoJaRespondida).toHaveBeenCalledWith(expect.stringContaining('Esta solicitação já foi respondida'))
    expect(aoFechar).toHaveBeenCalledTimes(1)
    unmount()

    recusar.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const aoFecharSemCallback = vi.fn()
    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={aoFecharSemCallback} aoRecusar={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem disponibilidade')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Esta solicitação já foi respondida')
    expect(aoFecharSemCallback).not.toHaveBeenCalled()
  })

  it('fecha por Cancelar e por Escape nas duas etapas sem chamar a API', async () => {
    const aoFechar = vi.fn()
    render(<DialogoRecusar solicitacao={solicitacaoBase()} aoFechar={aoFechar} aoRecusar={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(aoFechar).toHaveBeenCalledTimes(1)

    await userEvent.keyboard('{Escape}')
    expect(aoFechar).toHaveBeenCalledTimes(2)

    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem disponibilidade')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await userEvent.keyboard('{Escape}')
    expect(aoFechar).toHaveBeenCalledTimes(3)
    expect(recusar).not.toHaveBeenCalled()
  })
})
