import { converterErro } from '../../../../api/erros'
import type { SolicitacaoResponse } from '../../../../api/tipos'
import type { PerfilUsuario } from '../../../../types/usuario'
import { dataHoraParaData, dataHoraParaHora } from '../../../../utils/datas'
import { mensagemDeAgendamento, type JanelaDaVisita } from '../acompanhamento/mensagensAcompanhamento'

export const RESPOSTA_RECUSA_MINIMO = 5
export const RESPOSTA_RECUSA_MAXIMO = 500

export type AcaoSolicitacao = 'ATENDER' | 'RECUSAR' | 'REGISTRAR_RETIRADA'

/**
 * Ponto de encaixe único (RQ-T132-10) que decide quais ações aparecem em cada linha da aba Solicitações.
 * O pesquisador só consulta (sempre retorna lista vazia); pedidos já respondidos também não têm ações.
 * Pedido pendente de RETIRADA só tem a ação "Registrar retirada" (T140): nunca "Recusar" (RETIRADA_NAO_PODE_SER_RECUSADA).
 */
export function acoesDaSolicitacao(
  solicitacao: Pick<SolicitacaoResponse, 'tipo' | 'situacao'>,
  perfil: PerfilUsuario,
): AcaoSolicitacao[] {
  if (perfil !== 'COORDENADOR' || solicitacao.situacao !== 'PENDENTE') {
    return []
  }
  if (solicitacao.tipo === 'REAGENDAMENTO') {
    return ['ATENDER', 'RECUSAR']
  }
  return ['REGISTRAR_RETIRADA']
}

export function janelaDaSolicitacao(
  solicitacao: Pick<SolicitacaoResponse, 'janelaInicio' | 'janelaFim'>,
): JanelaDaVisita | undefined {
  if (solicitacao.janelaInicio && solicitacao.janelaFim) {
    return { inicio: solicitacao.janelaInicio, fim: solicitacao.janelaFim }
  }
  return undefined
}

export function preferenciaEstaNaJanela(
  solicitacao: Pick<SolicitacaoResponse, 'dataPreferida' | 'janelaInicio' | 'janelaFim'>,
): boolean {
  const { dataPreferida, janelaInicio, janelaFim } = solicitacao
  if (!dataPreferida) return false
  if (janelaInicio && dataPreferida < janelaInicio) return false
  if (janelaFim && dataPreferida > janelaFim) return false
  return true
}

/**
 * RQ-T132-05: a data inicial do diálogo Atender é a data preferida do participante se estiver dentro da
 * janela válida da visita; caso contrário, usa a data atual do agendamento.
 */
export function dataInicialDoAtendimento(
  solicitacao: Pick<SolicitacaoResponse, 'dataPreferida' | 'janelaInicio' | 'janelaFim' | 'dataHoraAtual' | 'dataHoraVisita'>,
): string {
  if (solicitacao.dataPreferida && preferenciaEstaNaJanela(solicitacao)) {
    return solicitacao.dataPreferida
  }
  const atual = solicitacao.dataHoraAtual ?? solicitacao.dataHoraVisita
  return atual ? dataHoraParaData(atual) : ''
}

export function horaInicialDoAtendimento(
  solicitacao: Pick<SolicitacaoResponse, 'dataHoraAtual' | 'dataHoraVisita'>,
): string {
  const atual = solicitacao.dataHoraAtual ?? solicitacao.dataHoraVisita
  return atual ? dataHoraParaHora(atual) : '09:00'
}

const MENSAGENS_SOLICITACAO: Record<string, string> = {
  SOLICITACAO_JA_RESPONDIDA: 'Esta solicitação já foi respondida por outra pessoa. A lista foi atualizada.',
  RESPOSTA_OBRIGATORIA: `Informe a resposta da recusa, com ao menos ${RESPOSTA_RECUSA_MINIMO} caracteres.`,
  TIPO_DE_SOLICITACAO_INCOMPATIVEL: 'Este tipo de solicitação não pode ser atendido por esta ação.',
  RETIRADA_NAO_PODE_SER_RECUSADA: 'Pedidos de retirada não podem ser recusados.',
  VISITA_NAO_ESTA_AGENDADA: 'A visita vinculada não está mais agendada e não pode ser reagendada.',
  ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO:
    'O estudo não está em recrutamento nem em execução: não é possível atender reagendamentos.',
  PARTICIPANTE_RETIRADO: 'O participante foi retirado do estudo: não é possível atender esta solicitação.',
  DATA_NO_PASSADO: 'A nova data da visita não pode ser anterior a hoje.',
}

/** Mensagem traduzida pelo código da regra das solicitações; cai nas regras de agendamento ou no texto da API. */
export function mensagemDeSolicitacao(
  codigo: string | undefined,
  mensagemDoServidor: string,
  janela?: JanelaDaVisita,
): string {
  if (codigo === 'DATA_FORA_DA_JANELA') {
    return mensagemDeAgendamento(codigo, mensagemDoServidor, janela)
  }
  return (codigo && MENSAGENS_SOLICITACAO[codigo]) || mensagemDeAgendamento(codigo, mensagemDoServidor, janela)
}

export type ErroAtendimento = {
  geral: string | null
  data: string | null
  jaRespondida: boolean
}

export function interpretarErroDeAtendimento(falha: unknown, janela?: JanelaDaVisita): ErroAtendimento {
  const convertido = converterErro(falha)
  const mensagem = mensagemDeSolicitacao(convertido.codigo, convertido.mensagem, janela)
  if (convertido.codigo === 'SOLICITACAO_JA_RESPONDIDA') {
    return { geral: mensagem, data: null, jaRespondida: true }
  }
  if (convertido.codigo === 'DATA_FORA_DA_JANELA' || convertido.codigo === 'DATA_NO_PASSADO') {
    return { geral: null, data: mensagem, jaRespondida: false }
  }
  if (convertido.campos.dataHora) {
    return { geral: null, data: convertido.campos.dataHora, jaRespondida: false }
  }
  return { geral: mensagem, data: null, jaRespondida: false }
}

export type ErroRecusa = {
  geral: string | null
  resposta: string | null
  jaRespondida: boolean
}

export function interpretarErroDeRecusa(falha: unknown): ErroRecusa {
  const convertido = converterErro(falha)
  const mensagem = mensagemDeSolicitacao(convertido.codigo, convertido.mensagem)
  if (convertido.codigo === 'SOLICITACAO_JA_RESPONDIDA') {
    return { geral: mensagem, resposta: null, jaRespondida: true }
  }
  if (convertido.codigo === 'RESPOSTA_OBRIGATORIA') {
    return { geral: null, resposta: mensagem, jaRespondida: false }
  }
  if (convertido.campos.resposta) {
    return { geral: null, resposta: convertido.campos.resposta, jaRespondida: false }
  }
  return { geral: mensagem, resposta: null, jaRespondida: false }
}
