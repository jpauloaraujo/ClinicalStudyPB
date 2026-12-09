import { CODIGO_SEM_CONEXAO, ErroApi, MSG_SEM_CONEXAO } from '@/api/erro';
import type { MinhaSolicitacao } from '@/api/solicitacoes';
import type { MinhaVisita } from '@/api/visitas';
import { consumirAviso, publicarAviso } from '@/utils/avisos';
import { MSG_FALHA_GENERICA } from '@/utils/erros';
import {
  EFEITOS_DA_RETIRADA,
  textoRetiradaSolicitada,
  MENSAGEM_POR_CODIGO,
  MSG_DATA_NO_PASSADO,
  MSG_MOTIVO_OBRIGATORIO,
  descricaoDaSolicitacao,
  ehConflito,
  erroDeCampo,
  mensagemDaSolicitacao,
  rotuloSituacaoSolicitacao,
  rotuloTipoSolicitacao,
  selosDaVisita,
  situacaoMudou,
  textoPresencaConfirmada,
  tomSituacaoSolicitacao,
} from '@/utils/solicitacoes';
import { descricaoDaVisita } from '@/utils/visitas';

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
const pendente = { id: 'x', motivo: 'Viagem', dataPreferida: null, criadoEm: '2026-11-20T10:00:00-03:00' };

const conflito = (codigo: string) => new ErroApi('texto do servidor', { status: 409, codigo });

describe('mensagens por código de regra (T126, RQ-08)', () => {
  it.each(Object.entries(MENSAGEM_POR_CODIGO))('%s tem o texto do mapa, e não o do servidor', (codigo, texto) => {
    expect(mensagemDaSolicitacao(conflito(codigo))).toBe(texto);
    expect(texto.length).toBeGreaterThan(10);
  });

  it('o mapa cobre os 7 códigos do RF19 e os 4 do pedido de retirada (RF20, T139)', () => {
    expect(Object.keys(MENSAGEM_POR_CODIGO).sort()).toEqual(
      [
        'CIENCIA_OBRIGATORIA',
        'ESTUDO_ENCERRADO',
        'PARTICIPANTE_JA_RETIRADO',
        'PEDIDO_RETIRADA_PENDENTE',
        'ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO',
        'PARTICIPANTE_RETIRADO',
        'PEDIDO_REAGENDAMENTO_PENDENTE',
        'PRESENCA_JA_CONFIRMADA',
        'RETIRADA_PENDENTE',
        'VISITA_JA_OCORREU',
        'VISITA_NAO_ESTA_AGENDADA',
      ].sort(),
    );
  });

  it('código desconhecido usa a mensagem do servidor', () => {
    expect(mensagemDaSolicitacao(conflito('CODIGO_NOVO'))).toBe('texto do servidor');
  });

  it('sem código e sem mensagem útil do servidor, usa o texto genérico, nunca "Erro 500 na API."', () => {
    expect(mensagemDaSolicitacao(new ErroApi('Erro 500 na API.', { status: 500 }))).toBe(MSG_FALHA_GENERICA);
    expect(mensagemDaSolicitacao(new Error('qualquer'))).toBe(MSG_FALHA_GENERICA);
  });

  it('sem conexão usa o texto de conexão (RQ-09)', () => {
    expect(mensagemDaSolicitacao(new ErroApi('x', { codigo: CODIGO_SEM_CONEXAO }))).toBe(MSG_SEM_CONEXAO);
  });

  it('409 e 404 indicam que a situação mudou; 400, 500 e erro comum não', () => {
    expect(ehConflito(conflito('A'))).toBe(true);
    expect(ehConflito(new ErroApi('x', { status: 400 }))).toBe(false);
    expect(situacaoMudou(conflito('A'))).toBe(true);
    expect(situacaoMudou(new ErroApi('x', { status: 404 }))).toBe(true);
    expect(situacaoMudou(new ErroApi('x', { status: 400 }))).toBe(false);
    expect(situacaoMudou(new ErroApi('x', { status: 500 }))).toBe(false);
    expect(situacaoMudou(new Error('x'))).toBe(false);
  });
});

describe('erro que pertence a um campo (T126, RQ-09)', () => {
  it('MOTIVO_OBRIGATORIO vai para o motivo', () => {
    const erro = new ErroApi('x', { status: 400, codigo: 'MOTIVO_OBRIGATORIO' });
    expect(erroDeCampo(erro)).toEqual({ campo: 'motivo', mensagem: MSG_MOTIVO_OBRIGATORIO });
  });

  it('DATA_PREFERIDA_NO_PASSADO vai para a data preferida', () => {
    const erro = new ErroApi('x', { status: 400, codigo: 'DATA_PREFERIDA_NO_PASSADO' });
    expect(erroDeCampo(erro)).toEqual({ campo: 'dataPreferida', mensagem: MSG_DATA_NO_PASSADO });
  });

  it('VALIDACAO_CAMPOS usa o campo e o texto de errosCampo', () => {
    const erro = new ErroApi('x', {
      status: 400,
      codigo: 'VALIDACAO_CAMPOS',
      errosCampo: [{ campo: 'motivo', erro: 'tamanho deve ser entre 0 e 500' }],
    });
    expect(erroDeCampo(erro)).toEqual({ campo: 'motivo', mensagem: 'tamanho deve ser entre 0 e 500' });
  });

  it('campo desconhecido, 409, 500 e erro comum não são de campo', () => {
    const outroCampo = new ErroApi('x', { status: 400, errosCampo: [{ campo: 'outro', erro: 'ruim' }] });
    expect(erroDeCampo(outroCampo)).toBeNull();
    expect(erroDeCampo(conflito('PRESENCA_JA_CONFIRMADA'))).toBeNull();
    expect(erroDeCampo(new ErroApi('x', { status: 500 }))).toBeNull();
    expect(erroDeCampo(new Error('x'))).toBeNull();
  });
});

describe('selos da visita (T126, RQ-05)', () => {
  it('sem confirmação nem pedido, não há selos', () => {
    expect(selosDaVisita(visita)).toEqual([]);
  });

  it('presença confirmada: selo de sucesso', () => {
    const selos = selosDaVisita({ ...visita, presencaConfirmadaEm: '2026-11-20T10:00:00-03:00' });
    expect(selos).toEqual([{ id: 'presenca-confirmada', rotulo: 'Presença confirmada', tom: 'sucesso' }]);
  });

  it('pedido pendente: selo de aviso', () => {
    const selos = selosDaVisita({ ...visita, pedidoPendente: pendente });
    expect(selos).toEqual([{ id: 'reagendamento-solicitado', rotulo: 'Reagendamento solicitado', tom: 'aviso' }]);
  });

  it('os dois selos aparecem juntos, na mesma ordem sempre', () => {
    const selos = selosDaVisita({ ...visita, presencaConfirmadaEm: '2026-11-20T10:00:00-03:00', pedidoPendente: pendente });
    expect(selos.map((s) => s.id)).toEqual(['presenca-confirmada', 'reagendamento-solicitado']);
  });

  it('a descrição lida pelo leitor de tela inclui os selos (a informação não depende da cor)', () => {
    const completa = { ...visita, presencaConfirmadaEm: '2026-11-20T10:00:00-03:00', pedidoPendente: pendente };
    expect(descricaoDaVisita(completa)).toBe(`${descricaoDaVisita(visita)}, presença confirmada, reagendamento solicitado`);
  });

  it('"Presença confirmada em <data e hora>" só existe depois da confirmação', () => {
    expect(textoPresencaConfirmada(visita)).toBeNull();
    expect(textoPresencaConfirmada({ ...visita, presencaConfirmadaEm: '2026-11-20T10:05:00-03:00' })).toBe(
      'Presença confirmada em sex, 20/11 às 10:05',
    );
  });
});

describe('pedidos: rótulos, tons e descrição (T126, RQ-07)', () => {
  it('situações em português, com tom que não é só cor', () => {
    expect(rotuloSituacaoSolicitacao('PENDENTE')).toBe('Pendente');
    expect(rotuloSituacaoSolicitacao('ATENDIDA')).toBe('Atendido');
    expect(rotuloSituacaoSolicitacao('RECUSADA')).toBe('Recusado');
    expect(tomSituacaoSolicitacao('PENDENTE')).toBe('aviso');
    expect(tomSituacaoSolicitacao('ATENDIDA')).toBe('sucesso');
    expect(tomSituacaoSolicitacao('RECUSADA')).toBe('perigo');
  });

  it('valor desconhecido aparece como veio, sem quebrar', () => {
    expect(rotuloSituacaoSolicitacao('NOVA')).toBe('NOVA');
    expect(tomSituacaoSolicitacao('NOVA')).toBe('neutro');
    expect(rotuloTipoSolicitacao('OUTRO')).toBe('OUTRO');
    expect(rotuloTipoSolicitacao('REAGENDAMENTO')).toBe('Reagendamento');
    expect(rotuloTipoSolicitacao('RETIRADA')).toBe('Retirada do estudo');
  });

  it('descrição com tipo, estudo, visita, situação e a resposta do coordenador', () => {
    const pedido = {
      id: 'p',
      tipo: 'REAGENDAMENTO',
      estudoId: 'e',
      estudoTitulo: 'Estudo A',
      visitaNome: 'Triagem',
      situacao: 'RECUSADA',
      resposta: 'Sem horário livre',
      criadoEm: '2026-11-20T10:00:00-03:00',
    } as MinhaSolicitacao;
    expect(descricaoDaSolicitacao(pedido)).toBe(
      'Reagendamento, estudo Estudo A, visita Triagem, recusado, resposta do coordenador: Sem horário livre',
    );
    expect(descricaoDaSolicitacao({ ...pedido, visitaNome: null, resposta: null, situacao: 'PENDENTE', tipo: 'RETIRADA' })).toBe(
      'Retirada do estudo, estudo Estudo A, pendente',
    );
  });
});

describe('aviso entre telas (T126)', () => {
  it('é lido uma única vez', () => {
    expect(consumirAviso()).toBeNull();
    publicarAviso('Pedido enviado.');
    expect(consumirAviso()).toBe('Pedido enviado.');
    expect(consumirAviso()).toBeNull();
  });
});

describe('retirada voluntária no app (T139)', () => {
  it('textoRetiradaSolicitada mostra só a data do pedido, no formato dd/mm/aaaa', () => {
    expect(textoRetiradaSolicitada({ criadoEm: '2026-12-08T12:00:00-03:00' })).toBe('Retirada solicitada em 08/12/2026');
  });

  it('data inválida não quebra a tela', () => {
    expect(textoRetiradaSolicitada({ criadoEm: 'ontem' })).toBe('Retirada solicitada em —');
  });

  it('os efeitos citam visitas canceladas, participação encerrada, histórico mantido e efetivação pelo coordenador', () => {
    const texto = EFEITOS_DA_RETIRADA.join(' ');
    expect(EFEITOS_DA_RETIRADA).toHaveLength(4);
    expect(texto).toMatch(/visitas futuras.*canceladas/);
    expect(texto).toMatch(/participação.*encerrada/);
    expect(texto).toMatch(/histórico/);
    expect(texto).toMatch(/coordenador.*efetivar/);
  });

  it('as mensagens de retirada não pressionam o participante nem repetem o texto do servidor', () => {
    for (const codigo of ['ESTUDO_ENCERRADO', 'PARTICIPANTE_JA_RETIRADO', 'PEDIDO_RETIRADA_PENDENTE', 'CIENCIA_OBRIGATORIA']) {
      expect(mensagemDaSolicitacao(conflito(codigo))).toBe(MENSAGEM_POR_CODIGO[codigo]);
    }
  });
});
