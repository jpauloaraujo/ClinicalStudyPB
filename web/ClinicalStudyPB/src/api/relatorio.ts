import { isAxiosError } from 'axios'
import { api } from '../services/api'
import type { RelatorioEstudoResponse } from './tipos'

// Relatório de recrutamento e acompanhamento (RF22, T154). O conteúdo e as fórmulas estão em
// docs/sprint4/conteudo-do-relatorio.md; os endpoints são as operações 12 a 14 do contrato.

export type PeriodoDoRelatorio = {
  // aaaa-mm-dd, inclusivos; vazio ou ausente = sem limite
  de?: string
  ate?: string
}

export type TipoDeCsv = 'recrutamento' | 'acompanhamento'

export type ArquivoBaixado = {
  nome: string
  blob: Blob
}

// Só envia os limites informados: sem período, o relatório vale para o estudo inteiro
function parametros({ de, ate }: PeriodoDoRelatorio) {
  const params: Record<string, string> = {}
  if (de) params.de = de
  if (ate) params.ate = ate
  return params
}

// Nome do arquivo em Content-Disposition (attachment; filename="..."). O backend expõe o cabeçalho no CORS (T153).
export function nomeDoArquivo(contentDisposition: string | undefined, padrao: string): string {
  if (!contentDisposition) return padrao
  const codificado = /filename\*=UTF-8''([^;]+)/i.exec(contentDisposition)
  if (codificado) {
    try {
      return decodeURIComponent(codificado[1])
    } catch {
      // cai no nome simples
    }
  }
  const simples = /filename="?([^";]+)"?/i.exec(contentDisposition)
  return simples ? simples[1] : padrao
}

// Com responseType 'blob', o corpo do erro (JSON) também chega como Blob: devolve-o já lido, para o tratamento de
// erro comum da tela mostrar a mensagem da API
async function lerErroDoBlob(erro: unknown): Promise<never> {
  if (isAxiosError(erro) && erro.response?.data instanceof Blob) {
    try {
      erro.response.data = JSON.parse(await erro.response.data.text())
    } catch {
      erro.response.data = {}
    }
  }
  throw erro
}

export const relatorioApi = {
  // Operação 12: o relatório em JSON
  gerar: async (estudoId: string, periodo: PeriodoDoRelatorio = {}) =>
    (await api.get<RelatorioEstudoResponse>(`/api/estudos/${estudoId}/relatorio`, { params: parametros(periodo) })).data,

  // Operações 13 e 14: o CSV vem como blob pela API autenticada (o token vai no cabeçalho, nunca na URL)
  baixarCsv: async (estudoId: string, tipo: TipoDeCsv, periodo: PeriodoDoRelatorio = {}): Promise<ArquivoBaixado> => {
    try {
      const resposta = await api.get<Blob>(`/api/estudos/${estudoId}/relatorio/${tipo}.csv`, {
        params: parametros(periodo),
        responseType: 'blob',
        headers: { Accept: 'text/csv' },
      })
      return {
        nome: nomeDoArquivo(resposta.headers['content-disposition'] as string | undefined, `relatorio-${tipo}.csv`),
        blob: resposta.data,
      }
    } catch (erro) {
      return lerErroDoBlob(erro)
    }
  },
}

// Entrega o arquivo ao navegador sem abrir outra página: link temporário para um endereço de objeto, liberado em seguida
export function salvarArquivo({ nome, blob }: ArquivoBaixado) {
  const endereco = URL.createObjectURL(blob)
  try {
    const link = document.createElement('a')
    link.href = endereco
    link.download = nome
    document.body.appendChild(link)
    link.click()
    link.remove()
  } finally {
    URL.revokeObjectURL(endereco)
  }
}
