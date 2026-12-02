import { ErroApi } from '../erro';
import { estudosMock, proximasVisitasMock, type MinhaVisitaMock } from './dados';

// Mocks do RF19 (T126): as três rotas respondem como a API real, com estado em memória. `reiniciarMocks()` volta ao
// ponto de partida (usado pelos testes). Rota nova de solicitação (ex.: retirada, T139) entra na tabela de `rotas`.

type PedidoMock = {
  id: string;
  tipo: string;
  estudoId: string;
  estudoTitulo: string;
  visitaAgendadaId: string | null;
  visitaNome: string | null;
  dataHoraVisita: string | null;
  motivo: string | null;
  dataPreferida: string | null;
  situacao: 'PENDENTE' | 'ATENDIDA' | 'RECUSADA';
  resposta: string | null;
  criadoEm: string;
  respondidoEm: string | null;
};

/** Visita que sempre responde 409 VISITA_JA_OCORREU, para mostrar o erro de regra sem depender do relógio. */
export const VISITA_QUE_JA_OCORREU = 'd6300000-0000-4000-8000-000000002433';

const ESTUDO = estudosMock[0];
const MOTIVO_MINIMO = 5;

function visitaQueJaOcorreu(): MinhaVisitaMock {
  const base = proximasVisitasMock[0];
  return {
    ...base,
    id: VISITA_QUE_JA_OCORREU,
    visitaNome: 'Visita de demonstração do erro 409',
    dataHora: '2026-12-20T09:30:00-03:00',
    atividades: [],
  };
}

function pedidosIniciais(): PedidoMock[] {
  const comum = {
    tipo: 'REAGENDAMENTO',
    estudoId: ESTUDO.estudoId,
    estudoTitulo: ESTUDO.titulo,
    visitaAgendadaId: 'd6300000-0000-4000-8000-000000002440',
    visitaNome: 'Retorno 15 dias',
    dataHoraVisita: '2026-11-12T09:00:00-03:00',
    dataPreferida: null,
  };
  return [
    {
      ...comum,
      id: 'd6300000-0000-4000-8000-000000002451',
      motivo: 'Tenho um compromisso de trabalho nesse horário.',
      situacao: 'RECUSADA',
      resposta: 'Não há outro horário livre nesta semana.',
      criadoEm: '2026-11-05T10:00:00-03:00',
      respondidoEm: '2026-11-06T08:00:00-03:00',
    },
    {
      ...comum,
      id: 'd6300000-0000-4000-8000-000000002450',
      visitaAgendadaId: 'd6300000-0000-4000-8000-000000002441',
      visitaNome: 'Triagem',
      dataHoraVisita: '2026-10-30T09:00:00-03:00',
      motivo: 'Estarei viajando.',
      dataPreferida: '2026-11-02',
      situacao: 'ATENDIDA',
      resposta: 'Visita remarcada para a data pedida.',
      criadoEm: '2026-10-25T10:00:00-03:00',
      respondidoEm: '2026-10-26T08:00:00-03:00',
    },
  ];
}

let visitas: MinhaVisitaMock[] = [];
let pedidos: PedidoMock[] = [];
let sequencia = 0;

export function reiniciarMocks(): void {
  visitas = [...proximasVisitasMock, visitaQueJaOcorreu()].map((v) => ({ ...v }));
  pedidos = pedidosIniciais();
  sequencia = 0;
}
reiniciarMocks();

const erro = (status: number, codigo: string, mensagem: string) => new ErroApi(mensagem, { status, codigo });

/** Próximas visitas do estado atual (a rota de listagem do `index.ts` usa esta função). */
export function proximasDoEstado(): MinhaVisitaMock[] {
  return visitas.map((v) => ({ ...v }));
}

function visitaDoParticipante(id: string): MinhaVisitaMock {
  const visita = visitas.find((item) => item.id === id);
  // Como no servidor: visita inexistente e de outra conta dão o mesmo 404
  if (!visita) throw erro(404, 'RECURSO_NAO_ENCONTRADO', 'Visita não encontrada.');
  return visita;
}

function recusarSeJaOcorreu(visita: MinhaVisitaMock): void {
  if (visita.id === VISITA_QUE_JA_OCORREU) {
    throw erro(409, 'VISITA_JA_OCORREU', 'A data e a hora desta visita já passaram.');
  }
}

function confirmar(visitaId: string): MinhaVisitaMock {
  const visita = visitaDoParticipante(visitaId);
  recusarSeJaOcorreu(visita);
  if (visita.presencaConfirmadaEm) {
    throw erro(409, 'PRESENCA_JA_CONFIRMADA', 'A presença nesta visita já foi confirmada.');
  }
  visita.presencaConfirmadaEm = new Date().toISOString();
  visita.podeConfirmar = false;
  return { ...visita };
}

function pedirReagendamento(visitaId: string, corpo: unknown): PedidoMock {
  const visita = visitaDoParticipante(visitaId);
  recusarSeJaOcorreu(visita);
  if (visita.pedidoPendente) {
    throw erro(409, 'PEDIDO_REAGENDAMENTO_PENDENTE', 'Já há um pedido de reagendamento pendente para esta visita.');
  }
  const { motivo, dataPreferida } = (corpo ?? {}) as { motivo?: string | null; dataPreferida?: string | null };
  const aparado = (motivo ?? '').trim();
  if (aparado.length < MOTIVO_MINIMO) {
    throw erro(400, 'MOTIVO_OBRIGATORIO', 'Informe o motivo do pedido (mínimo de 5 caracteres).');
  }
  if (dataPreferida && dataPreferida < new Date().toISOString().slice(0, 10)) {
    throw erro(400, 'DATA_PREFERIDA_NO_PASSADO', 'A data preferida não pode ser anterior a hoje.');
  }
  sequencia += 1;
  const criadoEm = new Date().toISOString();
  const pedido: PedidoMock = {
    id: `d6300000-0000-4000-8000-0000000025${String(60 + sequencia).padStart(2, '0')}`,
    tipo: 'REAGENDAMENTO',
    estudoId: visita.estudoId,
    estudoTitulo: visita.estudoTitulo,
    visitaAgendadaId: visita.id,
    visitaNome: visita.visitaNome,
    dataHoraVisita: visita.dataHora,
    motivo: aparado,
    dataPreferida: dataPreferida ?? null,
    situacao: 'PENDENTE',
    resposta: null,
    criadoEm,
    respondidoEm: null,
  };
  pedidos = [pedido, ...pedidos];
  visita.pedidoPendente = { id: pedido.id, motivo: aparado, dataPreferida: pedido.dataPreferida, criadoEm };
  visita.podePedirReagendamento = false;
  return pedido;
}

type Rota = { metodo: string; padrao: RegExp; tratar: (partes: RegExpMatchArray, corpo: unknown) => unknown };

const rotas: Rota[] = [
  { metodo: 'POST', padrao: /^\/api\/me\/visitas\/([^/]+)\/confirmacao$/, tratar: (p) => confirmar(p[1]) },
  {
    metodo: 'POST',
    padrao: /^\/api\/me\/visitas\/([^/]+)\/pedidos-reagendamento$/,
    tratar: (p, corpo) => pedirReagendamento(p[1], corpo),
  },
  { metodo: 'GET', padrao: /^\/api\/me\/pedidos$/, tratar: () => pedidos.map((p) => ({ ...p })) },
];

/** Responde a rota do RF19, ou `undefined` quando a rota não é deste módulo. */
export function responderSolicitacao(metodo: string, rota: string, corpo: unknown): unknown {
  for (const item of rotas) {
    const partes = item.metodo === metodo ? rota.match(item.padrao) : null;
    if (partes) return item.tratar(partes, corpo);
  }
  return undefined;
}
