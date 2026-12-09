import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../services/api'
import { nomeDoArquivo, relatorioApi, salvarArquivo } from './relatorio'

vi.mock('../services/api', () => ({ api: { get: vi.fn() } }))

const get = vi.mocked(api.get)
const ESTUDO = '3f6c1a52-0d1e-4c8b-9a77-5b2e8d4f1c90'

describe('relatorioApi (T154)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('gerar chama a operação 12 sem parâmetros quando não há período', async () => {
    get.mockResolvedValue({ data: { cabecalho: {} } })

    await relatorioApi.gerar(ESTUDO)

    expect(get).toHaveBeenCalledWith(`/api/estudos/${ESTUDO}/relatorio`, { params: {} })
  })

  it('gerar envia só os limites informados (de e ate, ou só um deles)', async () => {
    get.mockResolvedValue({ data: {} })

    await relatorioApi.gerar(ESTUDO, { de: '2026-11-01', ate: '2026-11-30' })
    await relatorioApi.gerar(ESTUDO, { de: '2026-11-01', ate: '' })
    await relatorioApi.gerar(ESTUDO, { ate: '2026-11-30' })

    expect(get.mock.calls.map((chamada) => chamada[1])).toEqual([
      { params: { de: '2026-11-01', ate: '2026-11-30' } },
      { params: { de: '2026-11-01' } },
      { params: { ate: '2026-11-30' } },
    ])
  })

  it.each(['recrutamento', 'acompanhamento'] as const)(
    'baixarCsv de %s pede o blob pela API autenticada, com o período, e lê o nome do Content-Disposition',
    async (tipo) => {
      const blob = new Blob(['conteudo'], { type: 'text/csv' })
      get.mockResolvedValue({
        data: blob,
        headers: { 'content-disposition': `attachment; filename="relatorio-${tipo}-3f6c1a52-2026-11-30.csv"` },
      })

      const arquivo = await relatorioApi.baixarCsv(ESTUDO, tipo, { de: '2026-11-01', ate: '2026-11-30' })

      expect(arquivo).toEqual({ nome: `relatorio-${tipo}-3f6c1a52-2026-11-30.csv`, blob })
      const [url, opcoes] = get.mock.calls[0]
      expect(url).toBe(`/api/estudos/${ESTUDO}/relatorio/${tipo}.csv`)
      expect(opcoes).toMatchObject({ params: { de: '2026-11-01', ate: '2026-11-30' }, responseType: 'blob' })
      // O token vai no cabeçalho do Axios, nunca na URL nem nos parâmetros (seção 8 do design)
      expect(url).not.toMatch(/token|bearer|authorization/i)
      expect(JSON.stringify(opcoes)).not.toMatch(/token|bearer/i)
    },
  )

  it('baixarCsv usa um nome padrão quando o Content-Disposition não vem', async () => {
    get.mockResolvedValue({ data: new Blob(['x']), headers: {} })

    expect((await relatorioApi.baixarCsv(ESTUDO, 'recrutamento')).nome).toBe('relatorio-recrutamento.csv')
  })

  it('baixarCsv lê o erro JSON que chega como Blob, para a tela mostrar a mensagem da API', async () => {
    const corpo = new Blob([JSON.stringify({ erro: 'Estudo não encontrado: x', codigo: 'RECURSO_NAO_ENCONTRADO' })])
    const resposta = { status: 404, statusText: '', data: corpo, headers: {}, config: { headers: new AxiosHeaders() } } as AxiosResponse
    get.mockRejectedValue(new AxiosError('falha', 'ERR_BAD_REQUEST', undefined, undefined, resposta))

    await expect(relatorioApi.baixarCsv(ESTUDO, 'acompanhamento')).rejects.toMatchObject({
      response: { status: 404, data: { erro: 'Estudo não encontrado: x', codigo: 'RECURSO_NAO_ENCONTRADO' } },
    })
  })
})

describe('nomeDoArquivo', () => {
  it('lê o nome entre aspas, sem aspas e na forma filename*', () => {
    expect(nomeDoArquivo('attachment; filename="a.csv"', 'x')).toBe('a.csv')
    expect(nomeDoArquivo('attachment; filename=b.csv', 'x')).toBe('b.csv')
    expect(nomeDoArquivo("attachment; filename*=UTF-8''relat%C3%B3rio.csv", 'x')).toBe('relatório.csv')
  })

  it('devolve o padrão quando o cabeçalho falta ou não traz o nome', () => {
    expect(nomeDoArquivo(undefined, 'padrao.csv')).toBe('padrao.csv')
    expect(nomeDoArquivo('attachment', 'padrao.csv')).toBe('padrao.csv')
  })
})

describe('salvarArquivo', () => {
  it('cria o endereço do objeto, clica no link com o nome do arquivo e libera o endereço', () => {
    const criar = vi.fn(() => 'blob:endereco-1')
    const liberar = vi.fn()
    vi.stubGlobal('URL', { createObjectURL: criar, revokeObjectURL: liberar })
    const clique = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      expect(this.download).toBe('relatorio.csv')
      expect(this.href).toBe('blob:endereco-1')
    })
    const blob = new Blob(['x'])

    salvarArquivo({ nome: 'relatorio.csv', blob })

    expect(criar).toHaveBeenCalledWith(blob)
    expect(clique).toHaveBeenCalledOnce()
    expect(liberar).toHaveBeenCalledWith('blob:endereco-1')
    expect(document.querySelector('a[download]')).toBeNull()
    vi.unstubAllGlobals()
    clique.mockRestore()
  })
})
