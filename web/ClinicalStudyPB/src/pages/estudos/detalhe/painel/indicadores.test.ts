import { describe, expect, it } from 'vitest'
import { painelDemo } from './painelFixture'
import { barrasDeVisitas, dataLocalISO, etapasDoFunil, rotasDoPainel } from './indicadores'

describe('regras do painel (T146)', () => {
  it('RQ-T146-03: funil a partir das contagens por situação, cada etapa contendo as seguintes', () => {
    const etapas = etapasDoFunil({
      total: 20, cadastrado: 4, emAvaliacao: 2, elegivel: 3, naoElegivel: 5, consentido: 2, incluido: 4,
    })

    expect(etapas).toEqual([
      { rotulo: 'Cadastrados', valor: 20 },
      { rotulo: 'Avaliados', valor: 14 },
      { rotulo: 'Elegíveis', valor: 9 },
      { rotulo: 'Com consentimento', valor: 6 },
      { rotulo: 'Incluídos', valor: 4 },
    ])
  })

  it('RQ-T146-04: barras das visitas na ordem do painel, com os números da demonstração', () => {
    expect(barrasDeVisitas(painelDemo.visitas)).toEqual([
      { rotulo: 'Realizadas', valor: 1 },
      { rotulo: 'Pendentes', valor: 5 },
      { rotulo: 'Atrasadas', valor: 1 },
      { rotulo: 'Não agendadas', valor: 5 },
      { rotulo: 'Ausentes', valor: 0 },
      { rotulo: 'Canceladas', valor: 1 },
    ])
  })

  it('data local daqui a N dias, inclusive na virada do mês e do ano', () => {
    expect(dataLocalISO(new Date(2026, 11, 28, 23, 30), 7)).toBe('2027-01-04')
    expect(dataLocalISO(new Date(2026, 10, 30, 8, 0))).toBe('2026-11-30')
  })

  it('RQ-T146-05: cada indicador abre a lista filtrada certa', () => {
    const rotas = rotasDoPainel('e-1', new Date(2026, 10, 30, 10, 0))

    expect(rotas.candidatosNaSituacao('NAO_ELEGIVEL')).toBe('/estudos/e-1/candidatos?situacao=NAO_ELEGIVEL')
    expect(rotas.ativos).toBe('/estudos/e-1/participantes?situacao=ATIVO')
    expect(rotas.retirados).toBe('/estudos/e-1/participantes?situacao=RETIRADO')
    expect(rotas.naoAgendadas).toBe('/estudos/e-1/participantes?situacao=ATIVO')
    expect(rotas.realizadas).toBe('/estudos/e-1/agenda?situacao=REALIZADA')
    expect(rotas.pendentes).toBe('/estudos/e-1/agenda?atrasada=false')
    expect(rotas.atrasadas).toBe('/estudos/e-1/agenda?atrasada=true')
    expect(rotas.ausentes).toBe('/estudos/e-1/agenda?situacao=AUSENTE')
    expect(rotas.canceladas).toBe('/estudos/e-1/agenda?situacao=CANCELADA')
    expect(rotas.reagendamentos).toBe('/estudos/e-1/solicitacoes?situacao=PENDENTE&tipo=REAGENDAMENTO')
    expect(rotas.retiradas).toBe('/estudos/e-1/solicitacoes?situacao=PENDENTE&tipo=RETIRADA')
    expect(rotas.confirmacoes).toBe('/estudos/e-1/agenda?confirmada=true&atrasada=false&ate=2026-12-07')
  })
})
