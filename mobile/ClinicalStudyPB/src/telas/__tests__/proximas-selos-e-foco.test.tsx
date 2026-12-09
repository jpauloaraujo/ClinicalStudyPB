import { act, render, screen } from '@testing-library/react-native';
import { CODIGO_SEM_CONEXAO, ErroApi } from '@/api/erro';
import { visitasApi, type MinhaVisita } from '@/api/visitas';
import VisitasScreen from '@/app/(tabs)/visitas';
import { reiniciarNavegacao, simularFoco } from '@/test/expo-router';

jest.mock('expo-router', () => jest.requireActual('@/test/expo-router'));

jest.setTimeout(30000);

const proxima: MinhaVisita = {
  id: 'v-1',
  participacaoId: 'p-1',
  estudoId: 'e-1',
  estudoTitulo: 'Estudo de pressão arterial',
  visitaNome: 'Retorno 30 dias',
  dataHora: '2026-11-24T09:30:00-03:00',
  situacao: 'AGENDADA',
  dataHoraRealizada: null,
  motivo: null,
  atividades: [],
  presencaConfirmadaEm: null,
  pedidoPendente: null,
  podeConfirmar: true,
  podePedirReagendamento: true,
  retiradaPendente: false,
};
const confirmada: MinhaVisita = { ...proxima, presencaConfirmadaEm: '2026-11-20T10:00:00-03:00', podeConfirmar: false };
const comPedido: MinhaVisita = {
  ...proxima,
  id: 'v-2',
  visitaNome: 'Retorno 60 dias',
  podePedirReagendamento: false,
  pedidoPendente: { id: 's-1', motivo: 'Viagem', dataPreferida: null, criadoEm: '2026-11-20T10:00:00-03:00' },
};

beforeEach(() => {
  reiniciarNavegacao();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Próximas: selos do RF19 (T126, RQ-05)', () => {
  it('o cartão mostra "Presença confirmada" e "Reagendamento solicitado" em texto, e o rótulo os lê', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([confirmada, comPedido]);

    await render(<VisitasScreen />);

    expect(await screen.findByText('Presença confirmada')).toBeTruthy();
    expect(screen.getByText('Reagendamento solicitado')).toBeTruthy();
    const rotulos = screen.getAllByTestId('cartao-visita').map((cartao) => cartao.props.accessibilityLabel as string);
    expect(rotulos[0]).toMatch(/presença confirmada$/);
    expect(rotulos[1]).toMatch(/reagendamento solicitado$/);
  });

  it('visita sem confirmação nem pedido não tem os selos', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([proxima]);

    await render(<VisitasScreen />);
    await screen.findByText('Retorno 30 dias');

    expect(screen.queryByTestId('selo-presenca-confirmada')).toBeNull();
    expect(screen.queryByTestId('selo-reagendamento-solicitado')).toBeNull();
  });
});

describe('Próximas: recarrega ao voltar o foco (T126, RQ-06)', () => {
  it('carrega uma vez ao montar e de novo cada vez que a aba volta ao foco, refletindo o selo', async () => {
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([proxima]);
    await render(<VisitasScreen />);
    await screen.findByText('Retorno 30 dias');
    expect(proximas).toHaveBeenCalledTimes(1);
    expect(screen.queryByText('Presença confirmada')).toBeNull();

    proximas.mockResolvedValue([confirmada]);
    await act(async () => simularFoco());

    expect(await screen.findByText('Presença confirmada')).toBeTruthy();
    expect(proximas).toHaveBeenCalledTimes(2);
  });

  it('se a recarga falha, a lista que já estava na tela é mantida', async () => {
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([proxima]);
    await render(<VisitasScreen />);
    await screen.findByText('Retorno 30 dias');

    proximas.mockRejectedValue(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }));
    await act(async () => simularFoco());

    expect(screen.getByText('Retorno 30 dias')).toBeTruthy();
  });
});
