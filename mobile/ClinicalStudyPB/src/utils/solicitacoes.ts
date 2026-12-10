import type { MinhaSolicitacao } from '@/api/solicitacoes';
import type { MinhaVisita } from '@/api/visitas';
import type { TomSelo } from '@/components/Selo';
import { ErroApi } from '@/api/erro';
import { formatarData, formatarDataHora } from './datas';
import { mensagemDaConsulta } from './erros';

// Regras do RF19 no app (T126). Aqui só há texto e classificação: quem decide o que é permitido é o servidor
// (`podeConfirmar`, `podePedirReagendamento` e os códigos de erro 409/400).

// ---- Mensagens por código de regra (RQ-T126-08) ----
// O app usa o CÓDIGO, nunca o texto do servidor. Código novo é uma linha aqui; código desconhecido cai na
// mensagem do servidor (ver `mensagemDaSolicitacao`).
export const MENSAGEM_POR_CODIGO: Record<string, string> = {
  VISITA_NAO_ESTA_AGENDADA: 'Esta visita não está mais agendada.',
  VISITA_JA_OCORREU: 'A data e a hora desta visita já passaram.',
  ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO: 'O estudo não está em recrutamento ou execução.',
  PARTICIPANTE_RETIRADO: 'Sua participação neste estudo foi encerrada.',
  RETIRADA_PENDENTE: 'Há um pedido de retirada em análise; por isso esta ação está bloqueada.',
  PRESENCA_JA_CONFIRMADA: 'Sua presença nesta visita já foi confirmada.',
  PEDIDO_REAGENDAMENTO_PENDENTE: 'Já existe um pedido de reagendamento aguardando resposta para esta visita.',
  // RF20 (T139): pedido de retirada
  ESTUDO_ENCERRADO: 'Este estudo foi encerrado; não é possível pedir a retirada.',
  PARTICIPANTE_JA_RETIRADO: 'Sua participação neste estudo já foi encerrada.',
  PEDIDO_RETIRADA_PENDENTE: 'Você já tem um pedido de retirada aguardando resposta.',
  CIENCIA_OBRIGATORIA: 'Marque que você entende os efeitos para enviar o pedido.',
};

/** Conflito de regra (409): a situação da visita mudou e a tela precisa ser atualizada. */
export function ehConflito(erro: unknown): boolean {
  return erro instanceof ErroApi && erro.status === 409;
}

/** A situação da visita mudou no servidor (409) ou a visita sumiu (404): a tela precisa recarregá-la. */
export function situacaoMudou(erro: unknown): boolean {
  return erro instanceof ErroApi && (erro.status === 409 || erro.status === 404);
}

/** Texto da ação recusada: o do mapa pelo código; senão o do servidor, a falta de conexão ou o genérico. */
export function mensagemDaSolicitacao(erro: unknown): string {
  if (erro instanceof ErroApi && erro.codigo && MENSAGEM_POR_CODIGO[erro.codigo]) {
    return MENSAGEM_POR_CODIGO[erro.codigo];
  }
  return mensagemDaConsulta(erro);
}

// ---- Erro que pertence a um campo do formulário (RQ-T126-09) ----
export type CampoDoPedido = 'motivo' | 'dataPreferida';
export type ErroDeCampo = { campo: CampoDoPedido; mensagem: string };

export const MSG_MOTIVO_OBRIGATORIO = 'Informe o motivo com pelo menos 5 caracteres.';
export const MSG_DATA_NO_PASSADO = 'A data preferida não pode ser anterior a hoje.';

const CAMPO_POR_CODIGO: Record<string, ErroDeCampo> = {
  MOTIVO_OBRIGATORIO: { campo: 'motivo', mensagem: MSG_MOTIVO_OBRIGATORIO },
  DATA_PREFERIDA_NO_PASSADO: { campo: 'dataPreferida', mensagem: MSG_DATA_NO_PASSADO },
};

/** O erro de validação (400) que aparece no campo; `null` para qualquer outro erro, que vira aviso da tela. */
export function erroDeCampo(erro: unknown): ErroDeCampo | null {
  if (!(erro instanceof ErroApi) || erro.status !== 400) return null;
  if (erro.codigo && CAMPO_POR_CODIGO[erro.codigo]) return CAMPO_POR_CODIGO[erro.codigo];
  const doCampo = erro.errosCampo.find((item) => item.campo === 'motivo' || item.campo === 'dataPreferida');
  return doCampo ? { campo: doCampo.campo as CampoDoPedido, mensagem: doCampo.erro } : null;
}

// ---- Selos da visita (RQ-T126-05) ----
export type SeloDaVisita = { id: string; rotulo: string; tom: TomSelo };

export const ROTULO_PRESENCA_CONFIRMADA = 'Presença confirmada';
export const ROTULO_REAGENDAMENTO_SOLICITADO = 'Reagendamento solicitado';

/** Selos extras da visita, na ordem de exibição. Selo novo é um item novo aqui, sem mexer nos cartões. */
export function selosDaVisita(visita: MinhaVisita): SeloDaVisita[] {
  const selos: SeloDaVisita[] = [];
  if (visita.presencaConfirmadaEm) {
    selos.push({ id: 'presenca-confirmada', rotulo: ROTULO_PRESENCA_CONFIRMADA, tom: 'sucesso' });
  }
  if (visita.pedidoPendente) {
    selos.push({ id: 'reagendamento-solicitado', rotulo: ROTULO_REAGENDAMENTO_SOLICITADO, tom: 'aviso' });
  }
  return selos;
}

/** "Presença confirmada em ter, 24/11 às 09:30" (RQ-T126-02). */
export function textoPresencaConfirmada(visita: MinhaVisita): string | null {
  return visita.presencaConfirmadaEm
    ? `${ROTULO_PRESENCA_CONFIRMADA} em ${formatarDataHora(visita.presencaConfirmadaEm)}`
    : null;
}

export const MSG_PEDIDO_ENVIADO = 'Pedido enviado. Aguarde a resposta do coordenador.';
export const MSG_VISITA_FORA_DAS_PROXIMAS = 'Esta visita não está mais entre as próximas.';

// ---- Retirada voluntária (RF20, T139) ----
// Texto neutro: não incentiva o participante a desistir nem a continuar (cuidado da T139).
export const EFEITOS_DA_RETIRADA = [
  'As visitas futuras agendadas serão canceladas.',
  'Sua participação no estudo será encerrada.',
  'O histórico das visitas e dos resultados já registrados é mantido.',
  'A retirada só vale depois que o coordenador do estudo a efetivar.',
];
export const MSG_RETIRADA_ENVIADA = 'Pedido de retirada enviado. O coordenador vai analisá-lo.';
export const MSG_RETIRADA_EM_ANALISE_NA_VISITA =
  'Há um pedido de retirada deste estudo em análise; por isso confirmar presença e pedir reagendamento estão indisponíveis.';

/** "Retirada solicitada em 24/11/2026" (RQ-T139-06). Só a data do pedido; o motivo nunca aparece (RQ-T137-03). */
export function textoRetiradaSolicitada(pedido: { criadoEm: string }): string {
  return `Retirada solicitada em ${formatarData(pedido.criadoEm)}`;
}

// ---- Pedidos (RQ-T126-07). Valor desconhecido aparece como veio, sem quebrar a tela. ----
const ROTULO_TIPO: Record<string, string> = { REAGENDAMENTO: 'Reagendamento', RETIRADA: 'Retirada do estudo' };
const ROTULO_SITUACAO: Record<string, string> = { PENDENTE: 'Pendente', ATENDIDA: 'Atendido', RECUSADA: 'Recusado' };
const TOM_SITUACAO: Record<string, TomSelo> = { PENDENTE: 'aviso', ATENDIDA: 'sucesso', RECUSADA: 'perigo' };

export const rotuloTipoSolicitacao = (tipo: string) => ROTULO_TIPO[tipo] ?? tipo;
export const rotuloSituacaoSolicitacao = (situacao: string) => ROTULO_SITUACAO[situacao] ?? situacao;
export const tomSituacaoSolicitacao = (situacao: string): TomSelo => TOM_SITUACAO[situacao] ?? 'neutro';

/** Texto lido pelo leitor de tela; a situação nunca depende só da cor. */
export function descricaoDaSolicitacao(pedido: MinhaSolicitacao): string {
  const partes = [rotuloTipoSolicitacao(pedido.tipo), `estudo ${pedido.estudoTitulo}`];
  if (pedido.visitaNome) partes.push(`visita ${pedido.visitaNome}`);
  partes.push(rotuloSituacaoSolicitacao(pedido.situacao).toLowerCase());
  if (pedido.resposta) partes.push(`resposta do coordenador: ${pedido.resposta}`);
  return partes.join(', ');
}
