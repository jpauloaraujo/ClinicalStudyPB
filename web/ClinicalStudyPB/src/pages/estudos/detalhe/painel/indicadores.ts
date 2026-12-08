import type { CandidatosDoPainel, SituacaoCandidato, VisitasDoPainel } from '../../../../api/tipos'

// Regras puras do painel (T146): etapas do funil, barras do gráfico de visitas e a lista que cada número abre.
// As definições dos números estão em docs/sprint4/indicadores-do-painel.md.

export type Etapa = { rotulo: string; valor: number }

// Funil de recrutamento a partir das contagens por situação (RQ-T146-03): cada etapa contém as seguintes.
export function etapasDoFunil(c: CandidatosDoPainel): Etapa[] {
  return [
    { rotulo: 'Cadastrados', valor: c.total },
    { rotulo: 'Avaliados', valor: c.elegivel + c.naoElegivel + c.consentido + c.incluido },
    { rotulo: 'Elegíveis', valor: c.elegivel + c.consentido + c.incluido },
    { rotulo: 'Com consentimento', valor: c.consentido + c.incluido },
    { rotulo: 'Incluídos', valor: c.incluido },
  ]
}

// Barras do gráfico de visitas por situação, na ordem em que aparecem (RQ-T146-04)
export function barrasDeVisitas(v: VisitasDoPainel): Etapa[] {
  return [
    { rotulo: 'Realizadas', valor: v.realizadas },
    { rotulo: 'Pendentes', valor: v.pendentes },
    { rotulo: 'Atrasadas', valor: v.atrasadas },
    { rotulo: 'Não agendadas', valor: v.naoAgendadas },
    { rotulo: 'Ausentes', valor: v.ausentes },
    { rotulo: 'Canceladas', valor: v.canceladas },
  ]
}

// Data local (yyyy-MM-dd) daqui a `dias` dias. A web roda no fuso do centro, o mesmo do backend.
export function dataLocalISO(base: Date, dias = 0): string {
  const data = new Date(base.getFullYear(), base.getMonth(), base.getDate() + dias)
  const mes = String(data.getMonth() + 1).padStart(2, '0')
  const dia = String(data.getDate()).padStart(2, '0')
  return `${data.getFullYear()}-${mes}-${dia}`
}

// Lista filtrada que cada indicador abre (RQ-T146-05). Os filtros da agenda usam as mesmas definições dos cartões.
export function rotasDoPainel(estudoId: string, hoje: Date) {
  const base = `/estudos/${estudoId}`
  return {
    candidatos: `${base}/candidatos`,
    candidatosNaSituacao: (situacao: SituacaoCandidato) => `${base}/candidatos?situacao=${situacao}`,
    ativos: `${base}/participantes?situacao=ATIVO`,
    retirados: `${base}/participantes?situacao=RETIRADO`,
    naoAgendadas: `${base}/participantes?situacao=ATIVO`,
    realizadas: `${base}/agenda?situacao=REALIZADA`,
    pendentes: `${base}/agenda?atrasada=false`,
    atrasadas: `${base}/agenda?atrasada=true`,
    ausentes: `${base}/agenda?situacao=AUSENTE`,
    canceladas: `${base}/agenda?situacao=CANCELADA`,
    reagendamentos: `${base}/solicitacoes?situacao=PENDENTE&tipo=REAGENDAMENTO`,
    retiradas: `${base}/solicitacoes?situacao=PENDENTE&tipo=RETIRADA`,
    confirmacoes: `${base}/agenda?confirmada=true&atrasada=false&ate=${dataLocalISO(hoje, 7)}`,
  }
}
