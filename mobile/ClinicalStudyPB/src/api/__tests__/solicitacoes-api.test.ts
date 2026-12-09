import { definirAoExpirarSessao, definirAoPerfilRecusado } from '@/api/cliente';
import { ErroApi } from '@/api/erro';
import { solicitacoesApi } from '@/api/solicitacoes';

let mockToken: string | null = null;
jest.mock('@/api/armazenamento', () => ({
  armazenamento: {
    ler: jest.fn(async () => mockToken),
    salvar: jest.fn(async () => undefined),
    remover: jest.fn(async () => undefined),
  },
}));

function respostaJson(status: number, corpo: unknown): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => corpo } as Response;
}

describe('solicitacoesApi com a API real (T126)', () => {
  const fetchSimulado = jest.fn();

  beforeEach(() => {
    mockToken = 'token-de-teste';
    fetchSimulado.mockReset();
    globalThis.fetch = fetchSimulado as unknown as typeof fetch;
    delete process.env.EXPO_PUBLIC_USE_MOCKS;
  });

  afterEach(() => {
    definirAoExpirarSessao(null);
    definirAoPerfilRecusado(null);
  });

  it('confirmar faz POST em /confirmacao com o token e sem corpo, e não leva id de participante', async () => {
    fetchSimulado.mockResolvedValue(respostaJson(200, { id: 'v-1' }));

    const visita = await solicitacoesApi.confirmar('v-1');

    const [url, opcoes] = fetchSimulado.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/me\/visitas\/v-1\/confirmacao$/);
    expect(opcoes.method).toBe('POST');
    expect(opcoes.body).toBeUndefined();
    expect(opcoes.headers.Authorization).toBe('Bearer token-de-teste');
    expect(visita).toEqual({ id: 'v-1' });
  });

  it('pedirReagendamento faz POST em /pedidos-reagendamento com o motivo e a data no corpo', async () => {
    fetchSimulado.mockResolvedValue(respostaJson(201, { id: 's-1' }));

    await solicitacoesApi.pedirReagendamento('v-1', { motivo: 'Viagem', dataPreferida: '2026-12-01' });

    const [url, opcoes] = fetchSimulado.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/me\/visitas\/v-1\/pedidos-reagendamento$/);
    expect(opcoes.method).toBe('POST');
    expect(JSON.parse(opcoes.body)).toEqual({ motivo: 'Viagem', dataPreferida: '2026-12-01' });
  });

  it('listar faz GET em /api/me/pedidos', async () => {
    fetchSimulado.mockResolvedValue(respostaJson(200, []));

    await expect(solicitacoesApi.listar()).resolves.toEqual([]);

    const [url, opcoes] = fetchSimulado.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/me\/pedidos$/);
    expect(opcoes.method ?? 'GET').toBe('GET');
  });

  it('o erro 409 chega como ErroApi com status e código da regra', async () => {
    fetchSimulado.mockResolvedValue(
      respostaJson(409, { status: 409, codigo: 'PRESENCA_JA_CONFIRMADA', codigoRegra: 'PRESENCA_JA_CONFIRMADA', erro: 'já confirmada', mensagem: 'já confirmada' }),
    );

    const falha = await solicitacoesApi.confirmar('v-1').catch((erro: unknown) => erro);

    expect(falha).toBeInstanceOf(ErroApi);
    expect([(falha as ErroApi).status, (falha as ErroApi).codigo]).toEqual([409, 'PRESENCA_JA_CONFIRMADA']);
  });

  it('401 avisa a sessão e 403 avisa o perfil recusado', async () => {
    const aoExpirar = jest.fn();
    const aoRecusar = jest.fn();
    definirAoExpirarSessao(aoExpirar);
    definirAoPerfilRecusado(aoRecusar);

    fetchSimulado.mockResolvedValue(respostaJson(401, { erro: 'sessão' }));
    await solicitacoesApi.listar().catch(() => undefined);
    fetchSimulado.mockResolvedValue(respostaJson(403, { erro: 'perfil' }));
    await solicitacoesApi.listar().catch(() => undefined);

    expect(aoExpirar).toHaveBeenCalledTimes(1);
    expect(aoRecusar).toHaveBeenCalledTimes(1);
  });

  it('pedirRetirada faz POST em /pedido-retirada do estudo com a ciência no corpo e sem id de participante (T139)', async () => {
    fetchSimulado.mockResolvedValue(respostaJson(201, { id: 's-1', tipo: 'RETIRADA' }));

    const pedido = await solicitacoesApi.pedirRetirada('e-1', { cienteDosEfeitos: true, motivo: 'Mudança de cidade' });

    const [url, opcoes] = fetchSimulado.mock.calls[0];
    expect(String(url)).toMatch(/\/api\/me\/estudos\/e-1\/pedido-retirada$/);
    expect(opcoes.method).toBe('POST');
    expect(opcoes.headers.Authorization).toBe('Bearer token-de-teste');
    expect(JSON.parse(opcoes.body)).toEqual({ cienteDosEfeitos: true, motivo: 'Mudança de cidade' });
    expect(opcoes.body).not.toMatch(/participa/i);
    expect(pedido.tipo).toBe('RETIRADA');
  });

  it('pedirRetirada devolve o código do 409 como ErroApi', async () => {
    fetchSimulado.mockResolvedValue(
      respostaJson(409, { status: 409, codigo: 'PEDIDO_RETIRADA_PENDENTE', erro: 'Já há um pedido de retirada pendente.' }),
    );

    await expect(solicitacoesApi.pedirRetirada('e-1', { cienteDosEfeitos: true })).rejects.toMatchObject({
      status: 409,
      codigo: 'PEDIDO_RETIRADA_PENDENTE',
    });
  });
});
