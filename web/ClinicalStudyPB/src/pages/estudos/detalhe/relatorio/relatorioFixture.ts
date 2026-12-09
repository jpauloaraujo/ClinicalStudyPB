import type { RelatorioEstudoResponse } from '../../../../api/tipos'

// Relatório do estudo "Demo - Solicitações do participante", sem período (seção 7 de docs/sprint4/conteudo-do-relatorio.md)
export const relatorioDemo: RelatorioEstudoResponse = {
  cabecalho: {
    estudoId: '3f6c1a52-0d1e-4c8b-9a77-5b2e8d4f1c90',
    titulo: 'Demo - Solicitações do participante',
    status: 'EXECUCAO',
    responsavel: 'Pesquisador Demo',
    dataInicio: '2026-11-01',
    dataFim: '2027-05-01',
    periodoDe: null,
    periodoAte: null,
    geradoPor: 'Coordenador Demo',
    geradoEm: '2026-11-30T10:05:00-03:00',
    aviso: 'Dados fictícios, gerados para fins acadêmicos.',
  },
  recrutamento: {
    cadastrados: 5,
    avaliados: 5,
    elegiveis: 5,
    comConsentimento: 5,
    incluidos: 5,
    criteriosDeInelegibilidade: [
      { criterioId: 'c-1', titulo: 'Idade', tipo: 'INCLUSAO', quantidade: 3 },
      { criterioId: 'c-2', titulo: 'Gestante', tipo: 'EXCLUSAO', quantidade: 1 },
    ],
  },
  acompanhamento: {
    visitas: [
      { visitaPlanejadaId: 'v-1', nome: 'Triagem', ordem: 1, realizadas: 1, ausentes: 0, canceladas: 0, pendentes: 0, atrasadas: 1, naoAgendadas: 0 },
      { visitaPlanejadaId: 'v-2', nome: 'Retorno', ordem: 11, realizadas: 0, ausentes: 0, canceladas: 1, pendentes: 5, atrasadas: 0, naoAgendadas: 5 },
    ],
    totais: { realizadas: 1, ausentes: 0, canceladas: 1, pendentes: 5, atrasadas: 1, naoAgendadas: 5 },
    taxaComparecimento: 100,
    retiradas: [{ participanteCodigo: 'CAND-005', dataRetirada: '2026-11-28', motivo: 'Mudança de cidade', solicitante: 'PARTICIPANTE' }],
    pedidos: {
      reagendamento: { pendentes: 2, atendidos: 0, recusados: 0 },
      retirada: { pendentes: 1, atendidos: 1, recusados: 0 },
    },
  },
}

// Estudo ou período sem nenhum dado
export const relatorioVazio: RelatorioEstudoResponse = {
  cabecalho: { ...relatorioDemo.cabecalho, titulo: 'Estudo novo', periodoDe: '2026-01-01', periodoAte: '2026-01-31' },
  recrutamento: { cadastrados: 0, avaliados: 0, elegiveis: 0, comConsentimento: 0, incluidos: 0, criteriosDeInelegibilidade: [] },
  acompanhamento: {
    visitas: [],
    totais: { realizadas: 0, ausentes: 0, canceladas: 0, pendentes: 0, atrasadas: 0, naoAgendadas: 0 },
    taxaComparecimento: null,
    retiradas: [],
    pedidos: {
      reagendamento: { pendentes: 0, atendidos: 0, recusados: 0 },
      retirada: { pendentes: 0, atendidos: 0, recusados: 0 },
    },
  },
}
