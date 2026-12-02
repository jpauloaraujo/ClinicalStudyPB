import { act, fireEvent, render, screen } from '@testing-library/react-native';
import { CODIGO_SEM_CONEXAO, ErroApi, MSG_SEM_CONEXAO } from '@/api/erro';
import { solicitacoesApi, type MinhaSolicitacao } from '@/api/solicitacoes';
import PedidosScreen from '@/app/pedidos';
import PerfilScreen from '@/app/(tabs)/perfil';
import { TEXTO_SEM_PEDIDOS } from '@/components/ListaPedidos';
import { reiniciarNavegacao, roteador } from '@/test/expo-router';
import { MSG_FALHA_GENERICA } from '@/utils/erros';

jest.mock('expo-router', () => jest.requireActual('@/test/expo-router'));
jest.mock('@/contexts/sessao', () => ({
  useSessao: () => ({
    usuario: { id: 'u1', nome: 'Pessoa Teta (Ficticia)', email: 'participante@clinicalstudy.test', perfil: 'PARTICIPANTE' },
    carregando: false,
    aviso: null,
    entrar: jest.fn(),
    sair: jest.fn(),
  }),
}));

jest.setTimeout(30000);

const pendente: MinhaSolicitacao = {
  id: 's-3',
  tipo: 'REAGENDAMENTO',
  estudoId: 'e-1',
  estudoTitulo: 'Estudo de pressão arterial',
  visitaAgendadaId: 'v-1',
  visitaNome: 'Retorno 30 dias',
  dataHoraVisita: '2026-11-24T09:30:00-03:00',
  motivo: 'Viagem de trabalho',
  dataPreferida: '2026-11-26',
  situacao: 'PENDENTE',
  resposta: null,
  criadoEm: '2026-11-20T10:00:00-03:00',
  respondidoEm: null,
};
const atendido: MinhaSolicitacao = {
  ...pendente,
  id: 's-2',
  situacao: 'ATENDIDA',
  resposta: 'Remarcada para o dia pedido.',
  respondidoEm: '2026-11-19T10:00:00-03:00',
};
const recusado: MinhaSolicitacao = {
  ...pendente,
  id: 's-1',
  situacao: 'RECUSADA',
  resposta: 'Não há horário livre.',
  respondidoEm: '2026-11-18T10:00:00-03:00',
};

beforeEach(() => {
  reiniciarNavegacao();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Meus pedidos (T126, RQ-07)', () => {
  it('mostra o carregamento enquanto a lista não chega', async () => {
    jest.spyOn(solicitacoesApi, 'listar').mockReturnValue(new Promise(() => {}));

    await render(<PedidosScreen />);

    expect(screen.getByRole('progressbar')).toBeTruthy();
  });

  it('lista vazia mostra "Você ainda não fez pedidos." e não é erro', async () => {
    jest.spyOn(solicitacoesApi, 'listar').mockResolvedValue([]);

    await render(<PedidosScreen />);

    expect(await screen.findByText(TEXTO_SEM_PEDIDOS)).toBeTruthy();
    expect(TEXTO_SEM_PEDIDOS).toBe('Você ainda não fez pedidos.');
    expect(screen.queryByText('Tentar de novo')).toBeNull();
  });

  it('mostra os três estados na ordem da API, com a resposta do coordenador', async () => {
    jest.spyOn(solicitacoesApi, 'listar').mockResolvedValue([pendente, atendido, recusado]);

    await render(<PedidosScreen />);

    expect(await screen.findAllByTestId('cartao-solicitacao')).toHaveLength(3);
    expect(screen.getByText('Pendente')).toBeTruthy();
    expect(screen.getByText('Atendido')).toBeTruthy();
    expect(screen.getByText('Recusado')).toBeTruthy();
    expect(screen.getByText('Remarcada para o dia pedido.')).toBeTruthy();
    expect(screen.getByText('Não há horário livre.')).toBeTruthy();
    expect(screen.getAllByTestId('resposta-coordenador')).toHaveLength(2);
    const situacoes = screen.getAllByText(/^(Pendente|Atendido|Recusado)$/).map((no) => no.props.children);
    expect(situacoes).toEqual(['Pendente', 'Atendido', 'Recusado']);
  });

  it('falha na carga mostra o texto genérico, nunca JSON cru, e "Tentar de novo" repete a chamada', async () => {
    const listar = jest
      .spyOn(solicitacoesApi, 'listar')
      .mockRejectedValueOnce(new ErroApi('Erro 500 na API.', { status: 500 }))
      .mockResolvedValue([pendente]);

    await render(<PedidosScreen />);

    expect(await screen.findByText(MSG_FALHA_GENERICA)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('Viagem de trabalho')).toBeTruthy();
    expect(screen.queryByText(MSG_FALHA_GENERICA)).toBeNull();
    expect(listar).toHaveBeenCalledTimes(2);
  });

  it('sem conexão mostra o texto de conexão', async () => {
    jest.spyOn(solicitacoesApi, 'listar').mockRejectedValue(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }));

    await render(<PedidosScreen />);

    expect(await screen.findByText(MSG_SEM_CONEXAO)).toBeTruthy();
  });

  it('puxar para atualizar recarrega a lista', async () => {
    const listar = jest.spyOn(solicitacoesApi, 'listar').mockResolvedValue([pendente]);
    await render(<PedidosScreen />);
    await screen.findByText('Viagem de trabalho');
    listar.mockResolvedValue([pendente, atendido]);

    await act(async () => {
      screen.getByTestId('lista-pedidos').props.refreshControl.props.onRefresh();
    });

    expect(await screen.findAllByTestId('cartao-solicitacao')).toHaveLength(2);
    expect(listar).toHaveBeenCalledTimes(2);
  });

  it('se a atualização falha com a lista já na tela, a lista é mantida com o aviso', async () => {
    const listar = jest.spyOn(solicitacoesApi, 'listar').mockResolvedValue([pendente]);
    await render(<PedidosScreen />);
    await screen.findByText('Viagem de trabalho');
    listar.mockRejectedValue(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }));

    await act(async () => {
      screen.getByTestId('lista-pedidos').props.refreshControl.props.onRefresh();
    });

    expect(await screen.findByText(MSG_SEM_CONEXAO)).toBeTruthy();
    expect(screen.getByText('Viagem de trabalho')).toBeTruthy();
  });
});

describe('Perfil: acesso a Meus pedidos (T126, RQ-07)', () => {
  it('o botão "Meus pedidos" abre a tela de pedidos', async () => {
    await render(<PerfilScreen />);

    await fireEvent.press(screen.getByTestId('link-meus-pedidos'));

    expect(roteador.push).toHaveBeenCalledWith('/pedidos');
  });
});
