import { fireEvent, render, screen } from '@testing-library/react-native';
import { ErroApi } from '@/api/erro';
import { estudosApi, type MeuEstudo, type MeuEstudoDetalhe } from '@/api/estudos';
import { solicitacoesApi, type MinhaSolicitacao } from '@/api/solicitacoes';
import { visitasApi, type MinhaVisita } from '@/api/visitas';
import EstudosScreen from '@/app/(tabs)/estudos';
import DetalheEstudoScreen from '@/app/estudos/[estudoId]';
import RetiradaScreen from '@/app/estudos/retirada';
import PedidosScreen from '@/app/pedidos';
import PerfilScreen from '@/app/(tabs)/perfil';
import VisitasScreen from '@/app/(tabs)/visitas';
import LoginScreen from '@/app/login';
import DetalheVisitaScreen from '@/app/visitas/[visitaId]';
import ReagendarScreen from '@/app/visitas/reagendar';
import { definirParametros, reiniciarNavegacao } from '@/test/expo-router';
import { MSG_MOTIVO_OBRIGATORIO } from '@/utils/solicitacoes';

// T159: o fluxo Maestro integrado acha os elementos por identificador e por texto visível. Este teste LÊ o YAML e confere
// que cada identificador e cada texto citado existe em alguma das telas abaixo.
jest.mock('expo-router', () => jest.requireActual('@/test/expo-router'));
jest.mock('@/contexts/sessao', () => ({
  useSessao: () => ({
    usuario: { id: 'u1', nome: 'Pessoa Omega (Ficticia)', email: 'demo.solicitante@clinicalstudy.test', perfil: 'PARTICIPANTE' },
    carregando: false,
    aviso: null,
    entrar: jest.fn(),
    sair: jest.fn(),
  }),
}));

jest.setTimeout(60000);

// O projeto não usa os tipos do Node; `fs` vem do próprio Jest, e o Jest roda na pasta do app
const { readFileSync } = jest.requireActual('fs') as { readFileSync: (caminho: string, codificacao: string) => string };
const PASTA = `${process.cwd()}/.maestro`;
const ARQUIVOS = ['e2e-release2.yaml'];
// Rótulos das abas moram no layout de navegação, que não é renderizado aqui (o fluxo da Sprint 3 já os usa)
const ROTULOS_DAS_ABAS = new Set(['Estudos', 'Visitas', 'Perfil']);

/** Valor entre aspas ou puro, sem o comentário do fim da linha. */
const limpar = (valor: string) => valor.trim().replace(/^"(.*)"$/, '$1').replace(/^'(.*)'$/, '$1');

function lerFluxo() {
  const textos = ARQUIVOS.map((arquivo) => readFileSync(`${PASTA}/${arquivo}`, 'utf8').replace(/\r/g, ''));
  const linhas = textos.flatMap((t) => t.split('\n')).filter((l) => !l.trim().startsWith('#'));

  // variáveis do bloco `env:` do fluxo principal (as de `runFlow` apenas repassam as mesmas)
  const env: Record<string, string> = {};
  let noEnv = false;
  for (const linha of textos[0].split('\n')) {
    if (/^env:\s*$/.test(linha)) noEnv = true;
    else if (noEnv && /^\s{2}\w+:/.test(linha)) {
      const [, chave, valor] = linha.match(/^\s{2}(\w+):\s*(.*)$/)!;
      env[chave] = limpar(valor);
    } else if (noEnv && /^---/.test(linha)) noEnv = false;
  }
  const resolver = (valor: string) => valor.replace(/\$\{(\w+)\}/g, (_, nome) => env[nome] ?? `\${${nome}}`);

  const ids = new Set<string>();
  const textosVisiveis = new Set<string>();
  for (const linha of linhas) {
    const id = linha.match(/^\s*id:\s*(.+)$/);
    if (id) ids.add(resolver(limpar(id[1])));
    const texto = linha.match(/^\s*(?:-\s*)?(?:(?:assertVisible|tapOn):|visible:)\s*(\S.*)$/);
    if (texto) textosVisiveis.add(resolver(limpar(texto[1])));
  }
  return { ids, textos: [...textosVisiveis].filter((t) => !ROTULOS_DAS_ABAS.has(t)) };
}

const fluxo = lerFluxo();
const encontrados = { ids: new Set<string>(), textos: new Set<string>() };

/** Anota o que a tela atual mostra do que o fluxo procura. */
function anotar() {
  for (const id of fluxo.ids) if (screen.queryAllByTestId(id).length > 0) encontrados.ids.add(id);
  for (const texto of fluxo.textos) if (screen.queryAllByText(texto).length > 0) encontrados.textos.add(texto);
}

const visita = (extra: Partial<MinhaVisita>): MinhaVisita => ({
  id: 'v-1',
  participacaoId: 'p-1',
  estudoId: 'e-1',
  estudoTitulo: 'Demo - Solicitações do participante',
  visitaNome: 'Retorno A',
  dataHora: '2026-12-07T09:00:00-03:00',
  situacao: 'AGENDADA',
  dataHoraRealizada: null,
  motivo: null,
  atividades: ['Escala de dor', 'Exame físico'],
  presencaConfirmadaEm: null,
  pedidoPendente: null,
  podeConfirmar: true,
  podePedirReagendamento: true,
  retiradaPendente: false,
  ...extra,
});
const retornoA = visita({});
const retornoB = visita({ id: 'v-2', visitaNome: 'Retorno B', dataHora: '2026-12-27T09:00:00-03:00' });
const retornoAConfirmado = visita({ presencaConfirmadaEm: '2026-12-02T08:15:00-03:00', podeConfirmar: false });
const retornoBComPedido = visita({
  id: 'v-2',
  visitaNome: 'Retorno B',
  podePedirReagendamento: false,
  pedidoPendente: { id: 's-1', motivo: 'Consulta no mesmo horário', dataPreferida: null, criadoEm: '2026-12-02T08:20:00-03:00' },
});
const estudo: MeuEstudo = {
  participacaoId: 'p-1',
  estudoId: 'e-1',
  titulo: 'Demo - Solicitações do participante',
  resumo: 'Demonstrar a confirmação de presença e o pedido de reagendamento.',
  statusEstudo: 'EXECUCAO',
  dataInclusao: '2026-12-02',
  situacaoParticipacao: 'ATIVO',
};
const detalheDoEstudo: MeuEstudoDetalhe = {
  ...estudo,
  objetivo: 'Demonstrar o fluxo com dados fictícios.',
  dataInicio: '2026-11-01',
  dataFim: '2027-06-01',
  retirada: null,
  pedidoRetiradaPendente: null,
  podeSolicitarRetirada: true,
} as MeuEstudoDetalhe;
const retornoAComRetiradaPendente = visita({ podeConfirmar: false, podePedirReagendamento: false, retiradaPendente: true });
const pedido: MinhaSolicitacao = {
  id: 's-1',
  tipo: 'REAGENDAMENTO',
  estudoId: 'e-1',
  estudoTitulo: 'Demo - Solicitações do participante',
  visitaAgendadaId: 'v-2',
  visitaNome: 'Retorno B',
  dataHoraVisita: '2026-12-27T09:00:00-03:00',
  motivo: 'Compromisso no horario',
  dataPreferida: null,
  situacao: 'PENDENTE',
  resposta: null,
  criadoEm: '2026-12-02T08:20:00-03:00',
  respondidoEm: null,
};

const abrirDetalhe = (v: MinhaVisita) => {
  definirParametros({ visitaId: v.id, visita: JSON.stringify(v) });
  return render(<DetalheVisitaScreen />);
};

beforeEach(() => {
  reiniciarNavegacao();
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe('Identificadores do fluxo E2E mobile Release 2 (T159)', () => {
  it('o fluxo cita identificadores e textos (o leitor do YAML funciona)', () => {
    expect(fluxo.ids.size).toBeGreaterThanOrEqual(10);
    expect(fluxo.ids).toContain('botao-confirmar-presenca');
    expect(fluxo.ids).toContain('campo-email');
    expect(fluxo.textos).toContain('Retorno A');
    expect(fluxo.textos).toContain('Demo - Solicitações do participante');
    expect(fluxo.textos.some((t) => t.includes('${'))).toBe(false);
  });

  it('login: campos e botão do subfluxo de entrada', async () => {
    await render(<LoginScreen />);
    anotar();
  });

  it('Visitas: os dois cartões e, depois da confirmação, o selo na lista', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([retornoA, retornoB]);
    await render(<VisitasScreen />);
    await screen.findAllByTestId('cartao-visita');
    anotar();
  });

  it('Visitas: o selo de presença confirmada e de reagendamento solicitado no cartão', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([retornoAConfirmado, retornoBComPedido]);
    await render(<VisitasScreen />);
    await screen.findAllByTestId('cartao-visita');
    anotar();
  });

  it('Visitas: histórico e resumo de comparecimento do fluxo consolidado', async () => {
    jest.spyOn(visitasApi, 'proximas').mockResolvedValue([retornoAConfirmado, retornoBComPedido]);
    jest.spyOn(visitasApi, 'historico').mockResolvedValue({
      resumo: { realizadas: 1, ausentes: 0, canceladas: 0 },
      conteudo: [
        visita({
          id: 'v-historica',
          visitaNome: 'Triagem',
          situacao: 'REALIZADA',
          dataHoraRealizada: '2026-12-01T09:10:00-03:00',
        }),
      ],
      pagina: 0,
      tamanho: 20,
      totalElementos: 1,
      totalPaginas: 1,
    });
    await render(<VisitasScreen />);
    await fireEvent.press(screen.getByTestId('segmento-historico'));
    await screen.findByText('comparecimento: 1 de 1 visitas');
    anotar();
  });

  it('Detalhe: botões das duas ações e as atividades previstas', async () => {
    await abrirDetalhe(retornoA);
    anotar();
  });

  it('Detalhe: presença confirmada (texto e sem o botão de confirmar)', async () => {
    await abrirDetalhe(retornoAConfirmado);
    anotar();
    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
  });

  it('Detalhe: pedido pendente (selo e sem o botão de pedir)', async () => {
    await abrirDetalhe(retornoBComPedido);
    anotar();
    expect(screen.queryByTestId('botao-pedir-reagendamento')).toBeNull();
  });

  it('Pedir reagendamento: motivo curto desabilita o botão e a data no passado mostra o erro na tela', async () => {
    definirParametros({ visitaId: 'v-2', visita: JSON.stringify(retornoB) });
    await render(<ReagendarScreen />);
    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'abc');
    expect(screen.getByTestId('botao-enviar-pedido').props.accessibilityState?.disabled).toBe(true);
    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Consulta no mesmo horário');
    await fireEvent.changeText(screen.getByTestId('campo-data-preferida'), '01012020');
    await screen.findByTestId('erro-data-preferida');
    anotar();
  });

  it('Pedir reagendamento: o erro do servidor no motivo continua no campo (rede de segurança do formulário)', async () => {
    jest
      .spyOn(solicitacoesApi, 'pedirReagendamento')
      .mockRejectedValue(new ErroApi('x', { status: 400, codigo: 'MOTIVO_OBRIGATORIO' }));
    definirParametros({ visitaId: 'v-2', visita: JSON.stringify(retornoB) });
    await render(<ReagendarScreen />);
    await fireEvent.changeText(screen.getByTestId('campo-motivo'), 'Consulta no mesmo horário');
    await fireEvent.press(screen.getByTestId('botao-enviar-pedido'));
    await screen.findByTestId('erro-motivo');
    expect(screen.getByTestId('erro-motivo').props.children).toBe(MSG_MOTIVO_OBRIGATORIO);
  });

  it('RF20 · Estudos: o cartão do estudo que o fluxo abre', async () => {
    jest.spyOn(estudosApi, 'listar').mockResolvedValue([estudo]);
    await render(<EstudosScreen />);
    await screen.findAllByTestId('cartao-estudo');
    anotar();
  });

  it('RF20 · Detalhe do estudo: botão de solicitar retirada', async () => {
    jest.spyOn(estudosApi, 'buscar').mockResolvedValue(detalheDoEstudo);
    await render(<DetalheEstudoScreen />);
    await screen.findByTestId('botao-solicitar-retirada');
    anotar();
  });

  it('RF20 · Detalhe do estudo: com o pedido pendente mostra o aviso e some o botão', async () => {
    jest.spyOn(estudosApi, 'buscar').mockResolvedValue({
      ...detalheDoEstudo,
      pedidoRetiradaPendente: { id: 's-9', criadoEm: '2026-12-08T12:00:00-03:00' },
      podeSolicitarRetirada: false,
    });
    await render(<DetalheEstudoScreen />);
    await screen.findByTestId('texto-retirada-solicitada');
    anotar();
    expect(screen.queryByTestId('botao-solicitar-retirada')).toBeNull();
  });

  it('RF20 · Retirada: ciência obrigatória, motivo, envio e confirmação', async () => {
    definirParametros({ estudoId: 'e-1', titulo: 'Demo - Solicitações do participante' });
    await render(<RetiradaScreen />);
    expect(screen.getByTestId('botao-enviar-retirada').props.accessibilityState?.disabled).toBe(true);
    await fireEvent.press(screen.getByTestId('caixa-ciencia'));
    await fireEvent.changeText(screen.getByTestId('campo-motivo-retirada'), 'Mudança de cidade');
    anotar();
    await fireEvent.press(screen.getByTestId('botao-enviar-retirada'));
    await screen.findByTestId('botao-confirmar-retirada');
    anotar();
  });

  it('RF20 · Detalhe da visita com retirada pendente: aviso e sem os botões do RF19', async () => {
    await abrirDetalhe(retornoAComRetiradaPendente);
    anotar();
    expect(screen.queryByTestId('botao-pedir-reagendamento')).toBeNull();
    expect(screen.queryByTestId('botao-confirmar-presenca')).toBeNull();
  });

  it('Meus pedidos: o cartão do pedido pendente', async () => {
    jest.spyOn(solicitacoesApi, 'listar').mockResolvedValue([pedido]);
    await render(<PedidosScreen />);
    await screen.findAllByTestId('cartao-solicitacao');
    anotar();
  });

  it('Perfil: e-mail da conta, link para Meus pedidos e botão de sair', async () => {
    await render(<PerfilScreen />);
    anotar();
  });

  it('nenhum identificador nem texto do fluxo ficou sem tela', () => {
    const idsSemTela = [...fluxo.ids].filter((id) => !encontrados.ids.has(id));
    const textosSemTela = fluxo.textos.filter((t) => !encontrados.textos.has(t));

    expect({ idsSemTela, textosSemTela }).toEqual({ idsSemTela: [], textosSemTela: [] });
  });
});
