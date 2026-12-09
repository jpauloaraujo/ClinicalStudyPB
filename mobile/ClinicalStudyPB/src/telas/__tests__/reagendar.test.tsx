import { act, fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { CODIGO_SEM_CONEXAO, ErroApi, MSG_SEM_CONEXAO } from '@/api/erro';
import { solicitacoesApi, type MinhaSolicitacao } from '@/api/solicitacoes';
import type { MinhaVisita } from '@/api/visitas';
import { TEXTO_VISITA_NAO_ENCONTRADA } from '@/app/visitas/[visitaId]';
import ReagendarScreen from '@/app/visitas/reagendar';
import { definirParametros, reiniciarNavegacao, roteador } from '@/test/expo-router';
import { consumirAviso } from '@/utils/avisos';
import { MENSAGEM_POR_CODIGO, MSG_DATA_NO_PASSADO, MSG_MOTIVO_OBRIGATORIO, MSG_PEDIDO_ENVIADO } from '@/utils/solicitacoes';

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
  atividades: [],
  presencaConfirmadaEm: null,
  pedidoPendente: null,
  podeConfirmar: true,
  podePedirReagendamento: true,
  retiradaPendente: false,
};
const pedido = { id: 's-1', tipo: 'REAGENDAMENTO', situacao: 'PENDENTE' } as MinhaSolicitacao;

const abrir = () => {
  definirParametros({ visitaId: 'v-1', visita: JSON.stringify(visita) });
  return render(<ReagendarScreen />);
};

const preencher = async (motivo = 'Viagem de trabalho', data?: string) => {
  await fireEvent.changeText(screen.getByTestId('campo-motivo'), motivo);
  if (data) await fireEvent.changeText(screen.getByTestId('campo-data-preferida'), data);
};

beforeEach(() => {
  reiniciarNavegacao();
  consumirAviso();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Pedir reagendamento (T126, RQ-03, 04 e 09)', () => {
  it('mostra a visita e o formulário', async () => {
    await abrir();

    expect(screen.getByText('Retorno 30 dias · ter, 24/11 às 09:30')).toBeTruthy();
    expect(screen.getByTestId('campo-motivo')).toBeTruthy();
    expect(screen.getByTestId('campo-data-preferida')).toBeTruthy();
    expect(screen.getByTestId('botao-enviar-pedido')).toBeTruthy();
  });

  it('envia só o motivo quando não há data, deixa o aviso e volta ao detalhe', async () => {
    const pedirReagendamento = jest.spyOn(solicitacoesApi, 'pedirReagendamento').mockResolvedValue(pedido);
    await abrir();

    await preencher();
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
    expect(pedirReagendamento).toHaveBeenCalledWith('v-1', { motivo: 'Viagem de trabalho' });
    expect(consumirAviso()).toBe(MSG_PEDIDO_ENVIADO);
  });

  it('com data, envia aaaa-mm-dd', async () => {
    const pedirReagendamento = jest.spyOn(solicitacoesApi, 'pedirReagendamento').mockResolvedValue(pedido);
    await abrir();

    await preencher('Viagem de trabalho', '01012999');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    await waitFor(() => expect(pedirReagendamento).toHaveBeenCalledWith('v-1', { motivo: 'Viagem de trabalho', dataPreferida: '2999-01-01' }));
  });

  it('sem histórico de navegação, vai para a lista de visitas', async () => {
    roteador.canGoBack.mockReturnValue(false);
    jest.spyOn(solicitacoesApi, 'pedirReagendamento').mockResolvedValue(pedido);
    await abrir();

    await preencher();
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    await waitFor(() => expect(roteador.replace).toHaveBeenCalledWith('/visitas'));
  });

  it('durante o envio o botão avisa e o toque duplo não envia de novo', async () => {
    let concluir: (p: MinhaSolicitacao) => void = () => undefined;
    const pedirReagendamento = jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockReturnValue(new Promise((resolver) => (concluir = resolver)));
    await abrir();

    await preencher();
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(await screen.findByText('Enviando…')).toBeTruthy();
    expect(pedirReagendamento).toHaveBeenCalledTimes(1);
    await act(async () => concluir(pedido));
    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
  });

  it('400 de motivo aparece no campo e o texto digitado fica', async () => {
    jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValue(new ErroApi('x', { status: 400, codigo: 'MOTIVO_OBRIGATORIO' }));
    await abrir();

    await preencher('Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect((await screen.findByTestId('erro-motivo')).props.children).toBe(MSG_MOTIVO_OBRIGATORIO);
    expect(screen.getByTestId('campo-motivo').props.value).toBe('Viagem de trabalho');
    expect(roteador.back).not.toHaveBeenCalled();
  });

  it('400 de data preferida aparece no campo da data', async () => {
    jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValue(new ErroApi('x', { status: 400, codigo: 'DATA_PREFERIDA_NO_PASSADO' }));
    await abrir();

    await preencher('Viagem de trabalho', '01012999');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect((await screen.findByTestId('erro-data-preferida')).props.children).toBe(MSG_DATA_NO_PASSADO);
    expect(screen.queryByTestId('erro-pedido')).toBeNull();
  });

  it('400 de validação de campos usa o campo devolvido pelo servidor', async () => {
    jest.spyOn(solicitacoesApi, 'pedirReagendamento').mockRejectedValue(
      new ErroApi('x', { status: 400, codigo: 'VALIDACAO_CAMPOS', errosCampo: [{ campo: 'motivo', erro: 'tamanho inválido' }] }),
    );
    await abrir();

    await preencher('Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect((await screen.findByTestId('erro-motivo')).props.children).toBe('tamanho inválido');
  });

  it('409 mostra a mensagem da regra, mantém o texto e não volta sozinho', async () => {
    jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValue(new ErroApi('texto do servidor', { status: 409, codigo: 'PEDIDO_REAGENDAMENTO_PENDENTE' }));
    await abrir();

    await preencher('Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect((await screen.findByTestId('erro-pedido')).props.children).toBe(MENSAGEM_POR_CODIGO.PEDIDO_REAGENDAMENTO_PENDENTE);
    expect(screen.getByTestId('campo-motivo').props.value).toBe('Viagem de trabalho');
    expect(roteador.back).not.toHaveBeenCalled();
  });

  it('sem conexão usa o texto padrão e permite tentar de novo com o mesmo texto', async () => {
    const pedirReagendamento = jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValueOnce(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }))
      .mockResolvedValue(pedido);
    await abrir();

    await preencher('Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect((await screen.findByTestId('erro-pedido')).props.children).toBe(MSG_SEM_CONEXAO);
    expect(screen.getByTestId('campo-motivo').props.value).toBe('Viagem de trabalho');

    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
    expect(pedirReagendamento).toHaveBeenCalledTimes(2);
  });

  it('o erro anterior some quando o participante envia de novo', async () => {
    jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValueOnce(new ErroApi('x', { status: 400, codigo: 'MOTIVO_OBRIGATORIO' }))
      .mockResolvedValue(pedido);
    await abrir();
    await preencher('Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));
    await screen.findByTestId('erro-motivo');

    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    await waitFor(() => expect(screen.queryByTestId('erro-motivo')).toBeNull());
  });

  it('aberta sem os dados da visita mostra "Visita não encontrada." e o botão de voltar', async () => {
    definirParametros({});

    await render(<ReagendarScreen />);

    expect(screen.getByText(TEXTO_VISITA_NAO_ENCONTRADA)).toBeTruthy();
    await fireEvent.press(screen.getByText('Voltar'));
    expect(roteador.back).toHaveBeenCalled();
  });
});
