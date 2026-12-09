import { act, fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { CODIGO_SEM_CONEXAO, ErroApi, MSG_SEM_CONEXAO } from '@/api/erro';
import { solicitacoesApi } from '@/api/solicitacoes';
import { visitasApi, type MinhaVisita } from '@/api/visitas';
import DetalheVisitaScreen from '@/app/visitas/[visitaId]';
import { definirParametros, reiniciarNavegacao, roteador, simularFoco } from '@/test/expo-router';
import { publicarAviso } from '@/utils/avisos';
import { MENSAGEM_POR_CODIGO, MSG_PEDIDO_ENVIADO, MSG_VISITA_FORA_DAS_PROXIMAS } from '@/utils/solicitacoes';

jest.mock('expo-router', () => jest.requireActual('@/test/expo-router'));

jest.setTimeout(30000);

const visita: MinhaVisita = {
  id: 'v-1',
  participacaoId: 'p-1',
  estudoId: 'e-1',
  estudoTitulo: 'Estudo de pressão arterial',
  visitaNome: 'Retorno 30 dias',
  dataHora: '2026-11-24T09:30:00-03:00',
  situacao: 'AGENDADA',
  dataHoraRealizada: null,
  motivo: null,
  atividades: ['Aferir pressão arterial'],
  presencaConfirmadaEm: null,
  pedidoPendente: null,
  podeConfirmar: true,
  podePedirReagendamento: true,
  retiradaPendente: false,
};
const confirmada: MinhaVisita = { ...visita, presencaConfirmadaEm: '2026-11-24T08:15:00-03:00', podeConfirmar: false };
const comPedido: MinhaVisita = {
  ...visita,
  podePedirReagendamento: false,
  pedidoPendente: { id: 's-1', motivo: 'Viagem', dataPreferida: null, criadoEm: '2026-11-24T08:00:00-03:00' },
};

const abrir = (v: MinhaVisita = visita) => {
  definirParametros({ visitaId: v.id, visita: JSON.stringify(v) });
  return render(<DetalheVisitaScreen />);
};

const conflito = (codigo: string) => new ErroApi('texto do servidor', { status: 409, codigo });

beforeEach(() => {
  reiniciarNavegacao();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Detalhe da visita: botões (T126, RQ-01)', () => {
  it('mostra os dois botões quando o servidor permite as duas ações', async () => {
    await abrir();

    expect(screen.getByTestId('botao-confirmar-presenca')).toBeTruthy();
    expect(screen.getByTestId('botao-pedir-reagendamento')).toBeTruthy();
  });

  it('esconde o que o servidor não permite e não recalcula nada', async () => {
    await abrir(confirmada);

    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
    expect(screen.getByTestId('botao-pedir-reagendamento')).toBeTruthy();
  });

  it('pedir reagendamento abre o formulário com a visita atual', async () => {
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-pedir-reagendamento'));

    expect(roteador.push).toHaveBeenCalledWith({
      pathname: '/visitas/reagendar',
      params: { visitaId: 'v-1', visita: JSON.stringify(visita) },
    });
  });

  it('a primeira vez que a tela ganha o foco não recarrega a visita', async () => {
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([visita]);

    await abrir();

    expect(proximas).not.toHaveBeenCalled();
  });
});

describe('Detalhe da visita: confirmar presença (T126, RQ-02)', () => {
  it('desabilita durante o envio, ignora o toque duplo e depois mostra a confirmação', async () => {
    let concluir: (v: MinhaVisita) => void = () => undefined;
    const confirmar = jest.spyOn(solicitacoesApi, 'confirmar').mockReturnValue(new Promise((resolver) => (concluir = resolver)));
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));
    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect(screen.getByText('Confirmando…')).toBeTruthy();
    expect(confirmar).toHaveBeenCalledTimes(1);
    expect(confirmar).toHaveBeenCalledWith('v-1');

    await act(async () => concluir(confirmada));

    expect(await screen.findByText('Presença confirmada em ter, 24/11 às 08:15')).toBeTruthy();
    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
    expect(screen.getByTestId('selo-presenca-confirmada')).toBeTruthy();
    expect(screen.getByTestId('botao-pedir-reagendamento')).toBeTruthy();
    expect(screen.queryByTestId('erro-acao')).toBeNull();
  });

  it('409 PRESENCA_JA_CONFIRMADA mostra a mensagem da regra e recarrega a visita (RQ-08)', async () => {
    jest.spyOn(solicitacoesApi, 'confirmar').mockRejectedValue(conflito('PRESENCA_JA_CONFIRMADA'));
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([confirmada]);
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect((await screen.findByTestId('erro-acao')).props.children).toBe(MENSAGEM_POR_CODIGO.PRESENCA_JA_CONFIRMADA);
    await waitFor(() => expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull());
    expect(proximas).toHaveBeenCalledTimes(1);
    expect(screen.getByText('Presença confirmada em ter, 24/11 às 08:15')).toBeTruthy();
  });

  it('409 em que a visita sai das próximas desliga as ações e avisa', async () => {
    jest.spyOn(solicitacoesApi, 'confirmar').mockRejectedValue(conflito('VISITA_NAO_ESTA_AGENDADA'));
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([]);
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect((await screen.findByTestId('erro-acao')).props.children).toBe(MENSAGEM_POR_CODIGO.VISITA_NAO_ESTA_AGENDADA);
    expect((await screen.findByTestId('aviso-fora-das-proximas')).props.children).toBe(MSG_VISITA_FORA_DAS_PROXIMAS);
    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
    expect(screen.queryByTestId('botao-pedir-reagendamento')).toBeNull();
  });

  it('código novo de 409 usa a mensagem do servidor', async () => {
    jest.spyOn(solicitacoesApi, 'confirmar').mockRejectedValue(conflito('REGRA_FUTURA'));
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([visita]);
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect((await screen.findByTestId('erro-acao')).props.children).toBe('texto do servidor');
  });

  it('sem conexão mostra o texto padrão, não recarrega e deixa tentar de novo (RQ-09)', async () => {
    const confirmar = jest
      .spyOn(solicitacoesApi, 'confirmar')
      .mockRejectedValueOnce(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }))
      .mockResolvedValue(confirmada);
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([visita]);
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect((await screen.findByTestId('erro-acao')).props.children).toBe(MSG_SEM_CONEXAO);
    expect(proximas).not.toHaveBeenCalled();

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    expect(await screen.findByText('Presença confirmada em ter, 24/11 às 08:15')).toBeTruthy();
    expect(screen.queryByTestId('erro-acao')).toBeNull();
    expect(confirmar).toHaveBeenCalledTimes(2);
  });
});

describe('Detalhe da visita: ao voltar do formulário (T126, RQ-04)', () => {
  it('mostra o aviso de pedido enviado e o selo "Reagendamento solicitado" que vêm do servidor', async () => {
    const proximas = jest.spyOn(visitasApi, 'proximas').mockResolvedValue([comPedido]);
    await abrir();
    expect(screen.queryByTestId('selo-reagendamento-solicitado')).toBeNull();

    publicarAviso(MSG_PEDIDO_ENVIADO);
    await act(async () => simularFoco());

    expect((await screen.findByTestId('aviso-visita')).props.children).toBe(MSG_PEDIDO_ENVIADO);
    expect(await screen.findByTestId('selo-reagendamento-solicitado')).toBeTruthy();
    expect(screen.queryByTestId('botao-pedir-reagendamento')).toBeNull();
    expect(proximas).toHaveBeenCalledTimes(1);
  });

  it('voltar sem aviso apenas recarrega a visita', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([confirmada]);
    await abrir();

    await act(async () => simularFoco());

    expect(await screen.findByText('Presença confirmada em ter, 24/11 às 08:15')).toBeTruthy();
    expect(screen.queryByTestId('aviso-visita')).toBeNull();
  });

  it('se a recarga falha, a tela fica com o que já tinha, sem erro', async () => {
    jest.spyOn(visitasApi, 'proximas').mockRejectedValue(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }));
    await abrir();

    await act(async () => simularFoco());

    expect(screen.getByText('Retorno 30 dias')).toBeTruthy();
    expect(screen.getByTestId('botao-confirmar-presenca')).toBeTruthy();
    expect(screen.queryByTestId('erro-acao')).toBeNull();
  });

  it('uma nova ação limpa o aviso e o erro anteriores', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([visita]);
    jest.spyOn(solicitacoesApi, 'confirmar').mockResolvedValue(confirmada);
    await abrir();
    publicarAviso(MSG_PEDIDO_ENVIADO);
    await act(async () => simularFoco());
    await screen.findByTestId('aviso-visita');

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));

    await waitFor(() => expect(screen.queryByTestId('aviso-visita')).toBeNull());
  });
});
