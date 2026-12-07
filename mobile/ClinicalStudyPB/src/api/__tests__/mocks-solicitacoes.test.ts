import type { ErroApi } from '@/api/erro';
import { responderMock } from '@/api/mocks';
import { TOKEN_MOCK } from '@/api/mocks/dados';
import { VISITA_QUE_JA_OCORREU, reiniciarMocks } from '@/api/mocks/solicitacoes';

async function falhaDe(promessa: Promise<unknown>): Promise<ErroApi> {
  try {
    await promessa;
  } catch (erro) {
    return erro as ErroApi;
  }
  throw new Error('A chamada deveria ter falhado.');
}

type Visita = { id: string; presencaConfirmadaEm: string | null; podeConfirmar: boolean; podePedirReagendamento: boolean; pedidoPendente: { id: string } | null };
type Pedido = { id: string; tipo: string; situacao: string; motivo: string | null; dataPreferida: string | null };

describe('modo de mocks: RF19 confirmar presença e pedir reagendamento (T126, RQ-11)', () => {
  const ID = 'd6300000-0000-4000-8000-000000002431';
  const confirmar = (id = ID) => responderMock<Visita>('POST', `/api/me/visitas/${id}/confirmacao`, undefined, TOKEN_MOCK);
  const pedir = (corpo: unknown, id = ID) =>
    responderMock<Pedido>('POST', `/api/me/visitas/${id}/pedidos-reagendamento`, corpo, TOKEN_MOCK);
  const proximas = () => responderMock<Visita[]>('GET', '/api/me/visitas/proximas', undefined, TOKEN_MOCK);

  beforeEach(() => {
    reiniciarMocks();
    delete process.env.EXPO_PUBLIC_MOCK_ERRO;
  });

  afterEach(() => {
    delete process.env.EXPO_PUBLIC_MOCK_ERRO;
  });

  it('confirmar devolve a visita com a hora da confirmação e sem a ação; as próximas refletem', async () => {
    const visita = await confirmar();

    expect(visita.presencaConfirmadaEm).toEqual(expect.any(String));
    expect(visita.podeConfirmar).toBe(false);
    const lista = await proximas();
    expect(lista.find((v) => v.id === ID)?.presencaConfirmadaEm).toBe(visita.presencaConfirmadaEm);
  });

  it('confirmar de novo dá 409 PRESENCA_JA_CONFIRMADA', async () => {
    await confirmar();

    const falha = await falhaDe(confirmar());

    expect([falha.status, falha.codigo]).toEqual([409, 'PRESENCA_JA_CONFIRMADA']);
  });

  it('o pedido cria um pendente (motivo aparado), tira a ação da visita e entra em Meus pedidos', async () => {
    const pedido = await pedir({ motivo: '  Viagem de trabalho  ', dataPreferida: '2999-01-01' });

    expect(pedido).toMatchObject({
      tipo: 'REAGENDAMENTO',
      situacao: 'PENDENTE',
      motivo: 'Viagem de trabalho',
      dataPreferida: '2999-01-01',
    });
    const visita = (await proximas()).find((v) => v.id === ID);
    expect(visita?.podePedirReagendamento).toBe(false);
    expect(visita?.pedidoPendente?.id).toBe(pedido.id);
    const lista = await responderMock<Pedido[]>('GET', '/api/me/pedidos', undefined, TOKEN_MOCK);
    expect(lista[0].id).toBe(pedido.id);
    expect(lista.map((p) => p.situacao)).toEqual(['PENDENTE', 'RECUSADA', 'ATENDIDA']);
  });

  it('segundo pedido para a visita dá 409 PEDIDO_REAGENDAMENTO_PENDENTE', async () => {
    await pedir({ motivo: 'Primeiro pedido' });

    const falha = await falhaDe(pedir({ motivo: 'Segundo pedido' }));

    expect([falha.status, falha.codigo]).toEqual([409, 'PEDIDO_REAGENDAMENTO_PENDENTE']);
  });

  it.each([{}, { motivo: null }, { motivo: '    ' }, { motivo: 'abcd' }])('motivo %j dá 400 MOTIVO_OBRIGATORIO', async (corpo) => {
    const falha = await falhaDe(pedir(corpo));

    expect([falha.status, falha.codigo]).toEqual([400, 'MOTIVO_OBRIGATORIO']);
  });

  it('data preferida no passado dá 400 DATA_PREFERIDA_NO_PASSADO', async () => {
    const falha = await falhaDe(pedir({ motivo: 'Motivo válido', dataPreferida: '2020-01-01' }));

    expect([falha.status, falha.codigo]).toEqual([400, 'DATA_PREFERIDA_NO_PASSADO']);
  });

  it('a visita de demonstração do erro sempre dá 409 VISITA_JA_OCORREU, na confirmação e no pedido', async () => {
    const naConfirmacao = await falhaDe(confirmar(VISITA_QUE_JA_OCORREU));
    const noPedido = await falhaDe(pedir({ motivo: 'Motivo válido' }, VISITA_QUE_JA_OCORREU));

    expect([naConfirmacao.status, naConfirmacao.codigo]).toEqual([409, 'VISITA_JA_OCORREU']);
    expect([noPedido.status, noPedido.codigo]).toEqual([409, 'VISITA_JA_OCORREU']);
  });

  it('visita inexistente dá 404 RECURSO_NAO_ENCONTRADO', async () => {
    const falha = await falhaDe(confirmar('nao-existe'));

    expect([falha.status, falha.codigo]).toEqual([404, 'RECURSO_NAO_ENCONTRADO']);
  });

  it('sem token dá 401; erro simulado dá 500 nas três rotas', async () => {
    const semToken = await falhaDe(responderMock('GET', '/api/me/pedidos', undefined, null));
    expect(semToken.status).toBe(401);

    process.env.EXPO_PUBLIC_MOCK_ERRO = 'true';
    const chamadas = [confirmar(), pedir({ motivo: 'Motivo válido' }), responderMock('GET', '/api/me/pedidos', undefined, TOKEN_MOCK)];
    for (const chamada of chamadas) {
      expect((await falhaDe(chamada)).status).toBe(500);
    }
  });

  it('reiniciarMocks volta ao ponto de partida', async () => {
    await confirmar();
    reiniciarMocks();

    const visita = (await proximas()).find((v) => v.id === ID);
    expect(visita?.presencaConfirmadaEm).toBeNull();
    expect(visita?.podeConfirmar).toBe(true);
  });
});

type EstudoDetalhe = {
  estudoId: string;
  pedidoRetiradaPendente: { id: string; criadoEm: string } | null;
  podeSolicitarRetirada: boolean;
};

describe('modo de mocks: RF20 pedido de retirada (T139, RQ-10)', () => {
  const ID = 'd6300000-0000-4000-8000-000000002431';
  const ATIVO = 'd6300000-0000-4000-8000-000000002421';
  const RETIRADO = 'd6300000-0000-4000-8000-000000002422';
  const ciente = { cienteDosEfeitos: true };
  const pedir = (estudoId: string, corpo: unknown) =>
    responderMock<Pedido>('POST', `/api/me/estudos/${estudoId}/pedido-retirada`, corpo, TOKEN_MOCK);
  const detalhe = (estudoId: string) => responderMock<EstudoDetalhe>('GET', `/api/me/estudos/${estudoId}`, undefined, TOKEN_MOCK);
  const proximas = () =>
    responderMock<(Visita & { retiradaPendente: boolean })[]>('GET', '/api/me/visitas/proximas', undefined, TOKEN_MOCK);

  beforeEach(() => {
    reiniciarMocks();
    delete process.env.EXPO_PUBLIC_MOCK_ERRO;
  });

  afterEach(() => {
    reiniciarMocks();
  });

  it('o pedido cria o pendente, esconde o botão no detalhe e bloqueia as ações do RF19 nas visitas', async () => {
    expect((await detalhe(ATIVO)).podeSolicitarRetirada).toBe(true);

    const pedido = await pedir(ATIVO, { cienteDosEfeitos: true, motivo: '  Mudança de cidade  ' });

    expect(pedido).toMatchObject({ tipo: 'RETIRADA', situacao: 'PENDENTE', motivo: 'Mudança de cidade', visitaAgendadaId: null });
    const depois = await detalhe(ATIVO);
    expect(depois.pedidoRetiradaPendente?.id).toBe(pedido.id);
    expect(depois.podeSolicitarRetirada).toBe(false);
    const visita = (await proximas()).find((v) => v.id === ID)!;
    expect(visita).toMatchObject({ retiradaPendente: true, podeConfirmar: false, podePedirReagendamento: false });
    const meus = await responderMock<Pedido[]>('GET', '/api/me/pedidos', undefined, TOKEN_MOCK);
    expect(meus[0].id).toBe(pedido.id);
  });

  it('o motivo é opcional: sem ele o pedido fica sem motivo', async () => {
    expect((await pedir(ATIVO, ciente)).motivo).toBeNull();
  });

  it('segundo pedido dá 409 PEDIDO_RETIRADA_PENDENTE', async () => {
    await pedir(ATIVO, ciente);

    const falha = await falhaDe(pedir(ATIVO, ciente));

    expect(falha).toMatchObject({ status: 409, codigo: 'PEDIDO_RETIRADA_PENDENTE' });
  });

  it('participante já retirado dá 409 PARTICIPANTE_JA_RETIRADO', async () => {
    expect(await falhaDe(pedir(RETIRADO, ciente))).toMatchObject({ status: 409, codigo: 'PARTICIPANTE_JA_RETIRADO' });
  });

  it('sem a ciência dá 400 CIENCIA_OBRIGATORIA e nada é criado', async () => {
    for (const corpo of [{}, { cienteDosEfeitos: false }, undefined]) {
      expect(await falhaDe(pedir(ATIVO, corpo))).toMatchObject({ status: 400, codigo: 'CIENCIA_OBRIGATORIA' });
    }
    expect((await detalhe(ATIVO)).pedidoRetiradaPendente).toBeNull();
  });

  it('motivo acima de 500 caracteres dá 400 no campo motivo', async () => {
    const falha = await falhaDe(pedir(ATIVO, { cienteDosEfeitos: true, motivo: 'm'.repeat(501) }));

    expect(falha.status).toBe(400);
    expect(falha.errosCampo[0].campo).toBe('motivo');
  });

  it('estudo inexistente dá 404 e erro simulado dá 500', async () => {
    expect((await falhaDe(pedir('inexistente', ciente))).status).toBe(404);
    process.env.EXPO_PUBLIC_MOCK_ERRO = 'true';
    expect((await falhaDe(pedir(ATIVO, ciente))).status).toBe(500);
  });

  it('reiniciarMocks desfaz o pedido: botão de volta, sem pedido pendente e visitas liberadas', async () => {
    await pedir(ATIVO, ciente);
    reiniciarMocks();

    const estudo = await detalhe(ATIVO);
    expect(estudo.pedidoRetiradaPendente).toBeNull();
    expect(estudo.podeSolicitarRetirada).toBe(true);
    expect((await proximas()).find((v) => v.id === ID)).toMatchObject({ retiradaPendente: false, podeConfirmar: true });
  });
});
