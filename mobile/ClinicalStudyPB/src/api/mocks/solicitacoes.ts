import { ErroApi } from '../erro';
import { estudosMock, proximasVisitasMock, type MinhaVisitaMock } from './dados';

// Mocks do RF19 (T126) e do RF20 (T139): as rotas respondem como a API real, com estado em memória. `reiniciarMocks()`
// volta ao ponto de partida (usado pelos testes). Rota nova de solicitação entra na tabela de `rotas`.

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

// Os campos do detalhe do estudo que o pedido de retirada muda (T139); guardados para `reiniciarMocks` restaurar
const camposDoEstudo = estudosMock.map((estudo) => ({
  estudoId: estudo.estudoId,
  pedidoRetiradaPendente: estudo.pedidoRetiradaPendente,
  podeSolicitarRetirada: estudo.podeSolicitarRetirada,
}));

export function reiniciarMocks(): void {
  visitas = [...proximasVisitasMock, visitaQueJaOcorreu()].map((v) => ({ ...v }));
  pedidos = pedidosIniciais();
  sequencia = 0;
  for (const original of camposDoEstudo) {
    const estudo = estudosMock.find((item) => item.estudoId === original.estudoId);
    if (estudo) {
      estudo.pedidoRetiradaPendente = original.pedidoRetiradaPendente;
      estudo.podeSolicitarRetirada = original.podeSolicitarRetirada;
    }
  }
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

const MOTIVO_MAXIMO = 500;

// RF20 (T139): mesma ordem de verificações do servidor (T137): 404, estudo encerrado, já retirado, pedido pendente, ciência
function pedirRetirada(estudoId: string, corpo: unknown): PedidoMock {
  const estudo = estudosMock.find((item) => item.estudoId === estudoId);
  if (!estudo) throw erro(404, 'RECURSO_NAO_ENCONTRADO', 'Estudo não encontrado.');
  const { cienteDosEfeitos, motivo } = (corpo ?? {}) as { cienteDosEfeitos?: boolean; motivo?: string | null };
  if (motivo && motivo.length > MOTIVO_MAXIMO) {
    throw new ErroApi('motivo: O motivo deve ter no máximo 500 caracteres', {
      status: 400,
      codigo: 'VALIDACAO_CAMPOS',
      errosCampo: [{ campo: 'motivo', erro: 'O motivo deve ter no máximo 500 caracteres' }],
    });
  }
  if (estudo.statusEstudo === 'ENCERRADO') {
    throw erro(409, 'ESTUDO_ENCERRADO', 'O estudo está encerrado.');
  }
  if (estudo.situacaoParticipacao === 'RETIRADO') {
    throw erro(409, 'PARTICIPANTE_JA_RETIRADO', 'O participante já foi retirado do estudo.');
  }
  if (estudo.pedidoRetiradaPendente) {
    throw erro(409, 'PEDIDO_RETIRADA_PENDENTE', 'Já há um pedido de retirada pendente para esta participação.');
  }
  if (cienteDosEfeitos !== true) {
    throw erro(400, 'CIENCIA_OBRIGATORIA', 'É obrigatório confirmar ciência dos efeitos da retirada do estudo.');
  }
  sequencia += 1;
  const criadoEm = new Date().toISOString();
  const pedido: PedidoMock = {
    id: `d6300000-0000-4000-8000-0000000026${String(60 + sequencia).padStart(2, '0')}`,
    tipo: 'RETIRADA',
    estudoId: estudo.estudoId,
    estudoTitulo: estudo.titulo,
    visitaAgendadaId: null,
    visitaNome: null,
    dataHoraVisita: null,
    motivo: motivo?.trim() ? motivo.trim() : null,
    dataPreferida: null,
    situacao: 'PENDENTE',
    resposta: null,
    criadoEm,
    respondidoEm: null,
  };
  pedidos = [pedido, ...pedidos];
  estudo.pedidoRetiradaPendente = { id: pedido.id, criadoEm };
  estudo.podeSolicitarRetirada = false;
  // enquanto o pedido está pendente, o servidor bloqueia as ações do RF19 nas visitas do estudo (regra 4)
  for (const visita of visitas) {
    if (visita.estudoId === estudo.estudoId) {
      visita.retiradaPendente = true;
      visita.podeConfirmar = false;
      visita.podePedirReagendamento = false;
    }
  }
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
  {
    metodo: 'POST',
    padrao: /^\/api\/me\/estudos\/([^/]+)\/pedido-retirada$/,
    tratar: (p, corpo) => pedirRetirada(decodeURIComponent(p[1]), corpo),
  },
  { metodo: 'GET', padrao: /^\/api\/me\/pedidos$/, tratar: () => pedidos.map((p) => ({ ...p })) },
];

/** Responde a rota do RF19 ou do RF20, ou `undefined` quando a rota não é deste módulo. */
export function responderSolicitacao(metodo: string, rota: string, corpo: unknown): unknown {
  for (const item of rotas) {
    const partes = item.metodo === metodo ? rota.match(item.padrao) : null;
    if (partes) return item.tratar(partes, corpo);
  }
  return undefined;
}
