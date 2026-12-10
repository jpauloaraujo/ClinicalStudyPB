import { describe, expect, it } from 'vitest'
import { historicoBase } from './historicoFixture'
import { MOTIVO_PADRAO_DO_PEDIDO, contarReagendamentosPendentes, motivoInicialDoPedido } from './pedidoRetirada'

const solicitacao = (tipo: 'REAGENDAMENTO' | 'RETIRADA', situacao: 'PENDENTE' | 'ATENDIDA' | 'RECUSADA') => ({
  id: `${tipo}-${situacao}`,
  tipo,
  situacao,
  motivo: null,
  resposta: null,
  criadoEm: '2026-12-01T10:00:00-03:00',
  respondidoEm: null,
})

describe('pedidoRetirada (T140)', () => {
  it('motivoInicialDoPedido usa o motivo aparado ou o texto padrão quando vazio ou curto', () => {
    expect(motivoInicialDoPedido('  Mudança de cidade ')).toBe('Mudança de cidade')
    expect(motivoInicialDoPedido('abcd')).toBe(MOTIVO_PADRAO_DO_PEDIDO)
    expect(motivoInicialDoPedido('')).toBe(MOTIVO_PADRAO_DO_PEDIDO)
    expect(motivoInicialDoPedido(null)).toBe(MOTIVO_PADRAO_DO_PEDIDO)
    expect(motivoInicialDoPedido(undefined)).toBe(MOTIVO_PADRAO_DO_PEDIDO)
  })

  it('contarReagendamentosPendentes conta só reagendamentos pendentes de todas as visitas', () => {
    const [a, b, c] = historicoBase.visitas
    const visitas = [
      { ...a, solicitacoes: [solicitacao('REAGENDAMENTO', 'PENDENTE'), solicitacao('REAGENDAMENTO', 'RECUSADA')] },
      { ...b, solicitacoes: [solicitacao('REAGENDAMENTO', 'PENDENTE'), solicitacao('RETIRADA', 'PENDENTE')] },
      { ...c, solicitacoes: undefined as never },
    ]

    expect(contarReagendamentosPendentes(visitas)).toBe(2)
    expect(contarReagendamentosPendentes([])).toBe(0)
  })
})
