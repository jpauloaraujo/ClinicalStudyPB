import { fireEvent, render, screen } from '@testing-library/react-native';
import type { MinhaSolicitacao } from '@/api/solicitacoes';
import type { MinhaVisita } from '@/api/visitas';
import { AcoesDaVisita } from '@/components/AcoesDaVisita';
import { CartaoSolicitacao } from '@/components/CartaoSolicitacao';
import { FormularioReagendamento } from '@/components/FormularioReagendamento';
import { SelosDaVisita } from '@/components/SelosDaVisita';
import { MSG_DATA_ANTERIOR_A_HOJE, MSG_DATA_FORMATO, MSG_DATA_INEXISTENTE } from '@/utils/datas';
import { MSG_MOTIVO_OBRIGATORIO } from '@/utils/solicitacoes';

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

describe('AcoesDaVisita (T126, RQ-01 e 02)', () => {
  const acoes = (v: MinhaVisita, enviando = false) => {
    const aoConfirmar = jest.fn();
    const aoPedirReagendamento = jest.fn();
    return {
      aoConfirmar,
      aoPedirReagendamento,
      elemento: (
        <AcoesDaVisita visita={v} enviando={enviando} aoConfirmar={aoConfirmar} aoPedirReagendamento={aoPedirReagendamento} />
      ),
    };
  };

  it.each([
    [true, true],
    [true, false],
    [false, true],
    [false, false],
  ])('podeConfirmar=%s e podePedirReagendamento=%s mostram só o que o servidor permite', async (confirmar, pedir) => {
    const { elemento } = acoes({ ...visita, podeConfirmar: confirmar, podePedirReagendamento: pedir });

    await render(elemento);

    expect(screen.queryByTestId('botao-confirmar-presenca') !== null).toBe(confirmar);
    expect(screen.queryByTestId('botao-pedir-reagendamento') !== null).toBe(pedir);
  });

  it('os botões chamam as ações com os textos em português', async () => {
    const { elemento, aoConfirmar, aoPedirReagendamento } = acoes(visita);
    await render(elemento);

    await fireEvent.press(screen.getByText('Confirmar presença'));
    await fireEvent.press(screen.getByText('Pedir reagendamento'));

    expect(aoConfirmar).toHaveBeenCalledTimes(1);
    expect(aoPedirReagendamento).toHaveBeenCalledTimes(1);
  });

  it('T139 RQ-07: com retirada pendente os botões somem (servidor) e o texto explica o motivo', async () => {
    const { elemento } = acoes({ ...visita, podeConfirmar: false, podePedirReagendamento: false, retiradaPendente: true });

    await render(elemento);

    expect(screen.getByTestId('aviso-retirada-pendente')).toHaveTextContent(/pedido de retirada deste estudo em análise/);
    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
    expect(screen.queryByTestId('botao-pedir-reagendamento')).toBeNull();
  });

  it('T139 RQ-07: sem retirada pendente e sem ações não mostra nada', async () => {
    const { elemento } = acoes({ ...visita, podeConfirmar: false, podePedirReagendamento: false, retiradaPendente: false });

    await render(elemento);

    expect(screen.queryByTestId('aviso-retirada-pendente')).toBeNull();
  });

  it('durante o envio os botões ficam desabilitados e o texto avisa', async () => {
    const { elemento, aoConfirmar, aoPedirReagendamento } = acoes(visita, true);
    await render(elemento);

    await fireEvent.press(screen.getByTestId('botao-confirmar-presenca'));
    await fireEvent.press(screen.getByTestId('botao-pedir-reagendamento'));

    expect(screen.getByText('Confirmando…')).toBeTruthy();
    expect(aoConfirmar).not.toHaveBeenCalled();
    expect(aoPedirReagendamento).not.toHaveBeenCalled();
  });
});

describe('SelosDaVisita (T126, RQ-05)', () => {
  it('sem confirmação nem pedido, não desenha nada', async () => {
    await render(<SelosDaVisita visita={visita} />);

    expect(screen.queryByTestId('selo-presenca-confirmada')).toBeNull();
    expect(screen.queryByTestId('selo-reagendamento-solicitado')).toBeNull();
  });

  it('mostra os selos em texto, um para cada situação', async () => {
    const completa = {
      ...visita,
      presencaConfirmadaEm: '2026-11-20T10:00:00-03:00',
      pedidoPendente: { id: 'x', motivo: 'Viagem', dataPreferida: null, criadoEm: '2026-11-20T10:00:00-03:00' },
    };

    await render(<SelosDaVisita visita={completa} />);

    expect(screen.getByTestId('selo-presenca-confirmada')).toBeTruthy();
    expect(screen.getByText('Presença confirmada')).toBeTruthy();
    expect(screen.getByTestId('selo-reagendamento-solicitado')).toBeTruthy();
    expect(screen.getByText('Reagendamento solicitado')).toBeTruthy();
  });
});

describe('FormularioReagendamento (T126, RQ-03 e 10)', () => {
  const montar = (extras: { enviando?: boolean; erroMotivo?: string | null; erroData?: string | null } = {}) => {
    const aoEnviar = jest.fn();
    return { aoEnviar, elemento: <FormularioReagendamento aoEnviar={aoEnviar} enviando={false} {...extras} /> };
  };

  it('o contador acompanha o motivo e o campo limita em 500 caracteres', async () => {
    await render(montar().elemento);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Viagem');

    expect(screen.getByTestId('contador-motivo').props.children.join('')).toBe('6/500');
    expect(screen.getByTestId('campo-motivo').props.maxLength).toBe(500);
  });

  it('com o motivo vazio ou curto, enviar não chama a ação e o botão não conta como enviável', async () => {
    const { elemento, aoEnviar } = montar();
    await render(elemento);

    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));
    await fireEvent.changeText(screen.getByTestId('campo-motivo'), '  abc  ');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(aoEnviar).not.toHaveBeenCalled();
  });

  it('o motivo é enviado aparado e, sem data, o campo da data vai nulo', async () => {
    const { elemento, aoEnviar } = montar();
    await render(elemento);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), '   Viagem de trabalho   ');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(aoEnviar).toHaveBeenCalledWith({ motivo: 'Viagem de trabalho', dataPreferida: null });
  });

  it('a data digitada ganha as barras e vai convertida para aaaa-mm-dd', async () => {
    const { elemento, aoEnviar } = montar();
    await render(elemento);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Viagem de trabalho');
    await fireEvent.changeText(screen.getByTestId('campo-data-preferida'), '01012999');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(screen.getByTestId('campo-data-preferida').props.value).toBe('01/01/2999');
    expect(aoEnviar).toHaveBeenCalledWith({ motivo: 'Viagem de trabalho', dataPreferida: '2999-01-01' });
  });

  it.each([
    ['31022999', MSG_DATA_INEXISTENTE],
    ['01012020', MSG_DATA_ANTERIOR_A_HOJE],
  ])('data completa %s é avisada no campo e bloqueia o envio', async (digitos, mensagem) => {
    const { elemento, aoEnviar } = montar();
    await render(elemento);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Viagem de trabalho');
    await fireEvent.changeText(screen.getByTestId('campo-data-preferida'), digitos);
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(screen.getByTestId('erro-data-preferida').props.children).toBe(mensagem);
    expect(aoEnviar).not.toHaveBeenCalled();
  });

  it('data incompleta só é cobrada ao tentar enviar', async () => {
    const { elemento, aoEnviar } = montar();
    await render(elemento);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Viagem de trabalho');
    await fireEvent.changeText(screen.getByTestId('campo-data-preferida'), '0101');
    expect(screen.queryByTestId('erro-data-preferida')).toBeNull();
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(screen.getByTestId('erro-data-preferida').props.children).toBe(MSG_DATA_FORMATO);
    expect(aoEnviar).not.toHaveBeenCalled();
  });

  it('erros devolvidos pelo servidor aparecem nos campos, em texto', async () => {
    await render(montar({ erroMotivo: MSG_MOTIVO_OBRIGATORIO, erroData: 'Data ruim' }).elemento);

    expect(screen.getByTestId('erro-motivo').props.children).toBe(MSG_MOTIVO_OBRIGATORIO);
    expect(screen.getByTestId('erro-data-preferida').props.children).toBe('Data ruim');
  });

  it('durante o envio o botão avisa, não envia de novo e os campos ficam bloqueados', async () => {
    const aoEnviar = jest.fn();
    await render(<FormularioReagendamento aoEnviar={aoEnviar} enviando />);

    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Viagem de trabalho');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));

    expect(screen.getByText('Enviando…')).toBeTruthy();
    expect(aoEnviar).not.toHaveBeenCalled();
    expect(screen.getByTestId('campo-motivo').props.editable).toBe(false);
    expect(screen.getByTestId('campo-data-preferida').props.editable).toBe(false);
  });
});

describe('CartaoSolicitacao (T126, RQ-07)', () => {
  const base: MinhaSolicitacao = {
    id: 's-1',
    tipo: 'REAGENDAMENTO',
    estudoId: 'e-1',
    estudoTitulo: 'Estudo de pressão arterial',
    visitaAgendadaId: 'v-1',
    visitaNome: 'Retorno 30 dias',
    dataHoraVisita: '2026-11-24T09:30:00-03:00',
    motivo: 'Tenho um compromisso',
    dataPreferida: '2026-11-26',
    situacao: 'PENDENTE',
    resposta: null,
    criadoEm: '2026-11-20T10:00:00-03:00',
    respondidoEm: null,
  };

  it('pendente mostra visita, data, motivo, preferência e que aguarda resposta', async () => {
    await render(<CartaoSolicitacao pedido={base} />);

    expect(screen.getByText('Reagendamento')).toBeTruthy();
    expect(screen.getByText('Pendente')).toBeTruthy();
    expect(screen.getByText('Estudo de pressão arterial')).toBeTruthy();
    expect(screen.getByText('Retorno 30 dias')).toBeTruthy();
    expect(screen.getByText('ter, 24/11 às 09:30')).toBeTruthy();
    expect(screen.getByText('Tenho um compromisso')).toBeTruthy();
    expect(screen.getByText('26/11/2026')).toBeTruthy();
    expect(screen.getByText('Aguardando resposta do coordenador.')).toBeTruthy();
    expect(screen.queryByTestId('resposta-coordenador')).toBeNull();
  });

  it.each([
    ['ATENDIDA', 'Atendido', 'Remarcada para o dia pedido.'],
    ['RECUSADA', 'Recusado', 'Não há horário livre.'],
  ])('%s mostra o selo "%s" e a resposta do coordenador', async (situacao, rotulo, resposta) => {
    await render(<CartaoSolicitacao pedido={{ ...base, situacao: situacao as MinhaSolicitacao['situacao'], resposta }} />);

    expect(screen.getByText(rotulo)).toBeTruthy();
    expect(screen.getByTestId('resposta-coordenador')).toBeTruthy();
    expect(screen.getByText(resposta)).toBeTruthy();
    expect(screen.queryByText('Aguardando resposta do coordenador.')).toBeNull();
  });

  it('a descrição lida pelo leitor de tela traz tipo, situação e resposta', async () => {
    await render(<CartaoSolicitacao pedido={{ ...base, situacao: 'RECUSADA', resposta: 'Sem horário' }} />);

    expect(screen.getByTestId('cartao-solicitacao').props.accessibilityLabel).toBe(
      'Reagendamento, estudo Estudo de pressão arterial, visita Retorno 30 dias, recusado, resposta do coordenador: Sem horário',
    );
  });

  it('pedido de retirada não tem dados de visita nem quebra a tela', async () => {
    const retirada = {
      ...base,
      tipo: 'RETIRADA',
      visitaAgendadaId: null,
      visitaNome: null,
      dataHoraVisita: null,
      dataPreferida: null,
      motivo: 'Quero sair do estudo',
    } as MinhaSolicitacao;

    await render(<CartaoSolicitacao pedido={retirada} />);

    expect(screen.getByText('Retirada do estudo')).toBeTruthy();
    expect(screen.getByText('Quero sair do estudo')).toBeTruthy();
    expect(screen.queryByText('Visita')).toBeNull();
    expect(screen.queryByText('Data da visita')).toBeNull();
  });

  it('tipo e situação desconhecidos aparecem como vieram', async () => {
    await render(<CartaoSolicitacao pedido={{ ...base, tipo: 'NOVO_TIPO' as MinhaSolicitacao['tipo'], situacao: 'EM_ANALISE' as MinhaSolicitacao['situacao'] }} />);

    expect(screen.getByText('NOVO_TIPO')).toBeTruthy();
    expect(screen.getByText('EM_ANALISE')).toBeTruthy();
    expect(screen.getByText('Tenho um compromisso')).toBeTruthy();
  });
});
