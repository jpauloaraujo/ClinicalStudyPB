import type { PainelEstudoResponse } from '../../../../api/tipos'

// Painel do estudo "Demo - Solicitações do participante" (seção 7 de docs/sprint4/indicadores-do-painel.md)
export const painelDemo: PainelEstudoResponse = {
  estudoId: 'estudo-1',
  titulo: 'Demo - Solicitações do participante',
  status: 'EXECUCAO',
  geradoEm: '2026-11-30T10:00:00-03:00',
  candidatos: { total: 5, cadastrado: 0, emAvaliacao: 0, elegivel: 0, naoElegivel: 0, consentido: 0, incluido: 5 },
  participantes: { ativos: 4, retirados: 1, limite: 8, vagasRestantes: 3 },
  visitas: {
    realizadas: 1,
    pendentes: 5,
    atrasadas: 1,
    naoAgendadas: 5,
    ausentes: 0,
    canceladas: 1,
    presencasConfirmadasProximos7Dias: 0,
  },
  pedidos: { reagendamentoPendentes: 2, retiradaPendentes: 1 },
}

// Estudo recém-criado: tudo zero
export const painelVazio: PainelEstudoResponse = {
  ...painelDemo,
  titulo: 'Estudo novo',
  status: 'PLANEJAMENTO',
  candidatos: { total: 0, cadastrado: 0, emAvaliacao: 0, elegivel: 0, naoElegivel: 0, consentido: 0, incluido: 0 },
  participantes: { ativos: 0, retirados: 0, limite: 8, vagasRestantes: 8 },
  visitas: {
    realizadas: 0,
    pendentes: 0,
    atrasadas: 0,
    naoAgendadas: 0,
    ausentes: 0,
    canceladas: 0,
    presencasConfirmadasProximos7Dias: 0,
  },
  pedidos: { reagendamentoPendentes: 0, retiradaPendentes: 0 },
}
