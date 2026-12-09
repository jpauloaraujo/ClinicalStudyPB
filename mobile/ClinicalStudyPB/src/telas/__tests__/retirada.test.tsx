import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { CODIGO_SEM_CONEXAO, ErroApi, MSG_SEM_CONEXAO } from '@/api/erro';
import { solicitacoesApi, type MinhaSolicitacao } from '@/api/solicitacoes';
import RetiradaScreen, { TEXTO_ESTUDO_NAO_INFORMADO } from '@/app/estudos/retirada';
import { definirParametros, reiniciarNavegacao, roteador } from '@/test/expo-router';
import { consumirAviso } from '@/utils/avisos';
import { EFEITOS_DA_RETIRADA, MENSAGEM_POR_CODIGO, MSG_RETIRADA_ENVIADA } from '@/utils/solicitacoes';

jest.mock('expo-router', () => jest.requireActual('@/test/expo-router'));

// O primeiro render carrega react-native e o roteador; com as suítes em paralelo passa dos 5 s padrão
jest.setTimeout(30000);

const pedido = { id: 's-1', tipo: 'RETIRADA', situacao: 'PENDENTE' } as MinhaSolicitacao;

const abrir = () => {
  definirParametros({ estudoId: 'e-1', titulo: 'Estudo de pressão arterial' });
  return render(<RetiradaScreen />);
};

const marcarCiencia = () => fireEvent.press(screen.getByTestId('caixa-ciencia'));
const avancar = async () => {
  await marcarCiencia();
  await fireEvent.press(screen.getByTestId('botao-enviar-retirada'));
};

beforeEach(() => {
  reiniciarNavegacao();
  consumirAviso();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Tela de retirada: efeitos e ciência (T139, RQ-02 a 04)', () => {
  it('explica os efeitos, sem tom de pressão, e indica que o motivo é opcional', async () => {
    await abrir();

    for (const efeito of EFEITOS_DA_RETIRADA) {
      expect(screen.getByText(`• ${efeito}`)).toBeTruthy();
    }
    expect(EFEITOS_DA_RETIRADA.join(' ')).toMatch(/visitas futuras/);
    expect(EFEITOS_DA_RETIRADA.join(' ')).toMatch(/encerrada/);
    expect(EFEITOS_DA_RETIRADA.join(' ')).toMatch(/histórico/);
    expect(EFEITOS_DA_RETIRADA.join(' ')).toMatch(/coordenador/);
    expect(screen.getByText('Motivo (opcional)')).toBeTruthy();
    expect(screen.getByTestId('contador-motivo-retirada')).toHaveTextContent('0/500');
  });

  it('a caixa de ciência é um checkbox e o envio fica desabilitado sem ela', async () => {
    const pedirRetirada = jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    await abrir();

    const caixa = screen.getByTestId('caixa-ciencia');
    expect(caixa.props.accessibilityRole).toBe('checkbox');
    expect(caixa.props.accessibilityState).toEqual({ checked: false });
    expect(screen.getByTestId('botao-enviar-retirada')).toBeDisabled();

    await fireEvent.press(screen.getByTestId('botao-enviar-retirada'));
    expect(screen.queryByTestId('botao-confirmar-retirada')).toBeNull();
    expect(pedirRetirada).not.toHaveBeenCalled();

    await marcarCiencia();
    expect(screen.getByTestId('caixa-ciencia').props.accessibilityState).toEqual({ checked: true });
    expect(screen.getByTestId('botao-enviar-retirada')).toBeEnabled();

    await marcarCiencia();
    expect(screen.getByTestId('botao-enviar-retirada')).toBeDisabled();
  });

  it('o motivo aceita no máximo 500 caracteres', async () => {
    await abrir();

    expect(screen.getByTestId('campo-motivo-retirada').props.maxLength).toBe(500);
  });

  it('Cancelar volta sem enviar nada', async () => {
    const pedirRetirada = jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    await abrir();

    await fireEvent.press(screen.getByTestId('botao-cancelar-retirada'));

    expect(roteador.back).toHaveBeenCalledTimes(1);
    expect(pedirRetirada).not.toHaveBeenCalled();
  });

  it('sem o estudo na navegação mostra o texto de estudo não encontrado, sem formulário', async () => {
    definirParametros({});
    await render(<RetiradaScreen />);

    expect(screen.getByText(TEXTO_ESTUDO_NAO_INFORMADO)).toBeTruthy();
    expect(screen.queryByTestId('caixa-ciencia')).toBeNull();
  });
});

describe('Tela de retirada: confirmação em dois passos (T139, RQ-05 e 06)', () => {
  it('o segundo passo pede a confirmação final e "Voltar" retorna ao formulário com os dados', async () => {
    const pedirRetirada = jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    await abrir();
    await fireEvent.changeText(screen.getByTestId('campo-motivo-retirada'), '  Mudança de cidade  ');

    await avancar();

    expect(screen.getByTestId('botao-confirmar-retirada')).toBeTruthy();
    expect(screen.getByText('Mudança de cidade')).toBeTruthy();
    expect(pedirRetirada).not.toHaveBeenCalled();

    await fireEvent.press(screen.getByTestId('botao-voltar-retirada'));

    expect(screen.getByTestId('campo-motivo-retirada').props.value).toBe('  Mudança de cidade  ');
    expect(screen.getByTestId('caixa-ciencia').props.accessibilityState).toEqual({ checked: true });
    expect(pedirRetirada).not.toHaveBeenCalled();
  });

  it('confirmando, envia a ciência e o motivo aparado, deixa o aviso e volta ao detalhe', async () => {
    const pedirRetirada = jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    await abrir();
    await fireEvent.changeText(screen.getByTestId('campo-motivo-retirada'), '  Mudança de cidade  ');

    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));

    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
    expect(pedirRetirada).toHaveBeenCalledWith('e-1', { cienteDosEfeitos: true, motivo: 'Mudança de cidade' });
    expect(consumirAviso()).toBe(MSG_RETIRADA_ENVIADA);
  });

  it('sem motivo (ou só com espaços) o corpo vai só com a ciência', async () => {
    const pedirRetirada = jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    await abrir();
    await fireEvent.changeText(screen.getByTestId('campo-motivo-retirada'), '    ');

    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));

    await waitFor(() => expect(pedirRetirada).toHaveBeenCalledTimes(1));
    expect(pedirRetirada).toHaveBeenCalledWith('e-1', { cienteDosEfeitos: true });
  });

  it('sem histórico de navegação, depois de enviar vai para o detalhe do estudo', async () => {
    jest.spyOn(solicitacoesApi, 'pedirRetirada').mockResolvedValue(pedido);
    roteador.canGoBack.mockReturnValue(false);
    await abrir();

    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));

    await waitFor(() =>
      expect(roteador.replace).toHaveBeenCalledWith({ pathname: '/estudos/[estudoId]', params: { estudoId: 'e-1' } }),
    );
  });

  it('o toque duplo em Confirmar envia uma vez só', async () => {
    let concluir: (valor: MinhaSolicitacao) => void = () => undefined;
    const pedirRetirada = jest
      .spyOn(solicitacoesApi, 'pedirRetirada')
      .mockReturnValue(new Promise<MinhaSolicitacao>((resolver) => (concluir = resolver)));
    await abrir();

    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));

    expect(pedirRetirada).toHaveBeenCalledTimes(1);
    concluir(pedido);
    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
  });
});

describe('Tela de retirada: erros (T139, RQ-10)', () => {
  const falhar = async (erro: ErroApi) => {
    jest.spyOn(solicitacoesApi, 'pedirRetirada').mockRejectedValue(erro);
    await abrir();
    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));
  };

  it.each(['ESTUDO_ENCERRADO', 'PARTICIPANTE_JA_RETIRADO', 'PEDIDO_RETIRADA_PENDENTE', 'CIENCIA_OBRIGATORIA'])(
    'o código %s mostra a mensagem própria no formulário, sem sair da tela',
    async (codigo) => {
      await falhar(new ErroApi('texto do servidor', { status: codigo === 'CIENCIA_OBRIGATORIA' ? 400 : 409, codigo }));

      expect(await screen.findByTestId('erro-retirada')).toHaveTextContent(MENSAGEM_POR_CODIGO[codigo]);
      expect(screen.queryByTestId('botao-confirmar-retirada')).toBeNull();
      expect(screen.getByTestId('caixa-ciencia')).toBeTruthy();
      expect(roteador.back).not.toHaveBeenCalled();
      expect(consumirAviso()).toBeNull();
    },
  );

  it('motivo acima do limite (400 no campo) aparece junto do campo', async () => {
    await falhar(
      new ErroApi('motivo: O motivo deve ter no máximo 500 caracteres', {
        status: 400,
        codigo: 'VALIDACAO_CAMPOS',
        errosCampo: [{ campo: 'motivo', erro: 'O motivo deve ter no máximo 500 caracteres' }],
      }),
    );

    expect(await screen.findByTestId('erro-motivo-retirada')).toHaveTextContent(/no máximo 500 caracteres/);
    expect(screen.queryByTestId('erro-retirada')).toBeNull();
  });

  it('sem conexão mostra o texto de conexão', async () => {
    await falhar(new ErroApi(MSG_SEM_CONEXAO, { codigo: CODIGO_SEM_CONEXAO }));

    expect(await screen.findByTestId('erro-retirada')).toHaveTextContent(MSG_SEM_CONEXAO);
  });

  it('erro 500 mostra o texto genérico, nunca "Erro 500 na API."', async () => {
    await falhar(new ErroApi('Erro 500 na API.', { status: 500 }));

    const erro = await screen.findByTestId('erro-retirada');
    expect(erro).toHaveTextContent(/Não foi possível/);
    expect(erro).not.toHaveTextContent(/Erro 500/);
  });

  it('depois do erro o participante pode tentar de novo e o erro some', async () => {
    const pedirRetirada = jest
      .spyOn(solicitacoesApi, 'pedirRetirada')
      .mockRejectedValueOnce(new ErroApi('x', { status: 500 }))
      .mockResolvedValueOnce(pedido);
    await abrir();
    await avancar();
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));
    await screen.findByTestId('erro-retirada');

    await fireEvent.press(screen.getByTestId('botao-enviar-retirada'));
    await fireEvent.press(screen.getByTestId('botao-confirmar-retirada'));

    await waitFor(() => expect(roteador.back).toHaveBeenCalledTimes(1));
    expect(pedirRetirada).toHaveBeenCalledTimes(2);
  });
});
