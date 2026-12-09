import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { relatorioApi, salvarArquivo } from '../../../../api/relatorio'
import { erroHttp, estudoBase, renderizarAba } from '../../../../test/ambiente'
import type { PerfilUsuario } from '../../../../types/usuario'
import { RelatorioPage } from './RelatorioPage'
import { relatorioDemo, relatorioVazio } from './relatorioFixture'

vi.mock('../../../../api/relatorio', () => ({
  relatorioApi: { gerar: vi.fn(), baixarCsv: vi.fn() },
  salvarArquivo: vi.fn(),
}))

const gerar = vi.mocked(relatorioApi.gerar)
const baixarCsv = vi.mocked(relatorioApi.baixarCsv)
const salvar = vi.mocked(salvarArquivo)
const base = `/estudos/${estudoBase.id}`

function renderizar(consulta = '', perfil: PerfilUsuario = 'COORDENADOR') {
  renderizarAba(<RelatorioPage />, {
    perfil,
    rota: '/estudos/:estudoId/relatorio',
    caminho: `${base}/relatorio${consulta}`,
  })
}

function tabela(nome: string) {
  return screen.getByRole('table', { name: nome })
}

describe('RelatorioPage (T154)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    gerar.mockResolvedValue(relatorioDemo)
    baixarCsv.mockResolvedValue({ nome: 'relatorio-recrutamento-3f6c1a52-2026-11-30.csv', blob: new Blob(['x']) })
  })

  it('RQ-T154-03: cabeçalho, recrutamento, acompanhamento, retiradas e pedidos em tabelas com caption', async () => {
    renderizar()

    expect(await screen.findByRole('heading', { name: 'Recrutamento' })).toBeInTheDocument()
    expect(gerar).toHaveBeenCalledWith(estudoBase.id, { de: '', ate: '' })

    const funil = within(tabela('Funil de recrutamento')).getAllByRole('row').slice(1).map((l) => l.textContent)
    expect(funil).toEqual(['Cadastrados5', 'Avaliados5', 'Elegíveis5', 'Com consentimento5', 'Incluídos5'])

    const criterios = within(tabela('Critérios que causaram inelegibilidade')).getAllByRole('row').slice(1).map((l) => l.textContent)
    expect(criterios).toEqual(['IdadeInclusão3', 'GestanteExclusão1'])

    const visitas = within(tabela('Visitas por visita prevista')).getAllByRole('row').slice(1).map((l) => l.textContent)
    expect(visitas).toEqual(['Triagem100010', 'Retorno001505', 'Total101515'])

    expect(within(tabela('Comparecimento')).getByText('100%')).toBeInTheDocument()
    expect(within(tabela('Retiradas de participantes')).getAllByRole('row')[1]).toHaveTextContent(
      'CAND-00528/11/2026Mudança de cidadeParticipante',
    )
    const pedidos = within(tabela('Pedidos por tipo e situação')).getAllByRole('row').slice(1).map((l) => l.textContent)
    expect(pedidos).toEqual(['Reagendamento200', 'Retirada110'])
  })

  it('RQ-T154-08: mostra quem gerou, quando, o período e o aviso de dados fictícios', async () => {
    renderizar()

    const identificacao = within(await screen.findByRole('table', { name: 'Dados do estudo e de quem gerou o relatório' }))
    expect(identificacao.getByText('Demo - Solicitações do participante')).toBeInTheDocument()
    expect(identificacao.getByText('Coordenador Demo')).toBeInTheDocument()
    expect(identificacao.getByText('30/11/2026 10:05')).toBeInTheDocument()
    expect(identificacao.getByText('Estudo inteiro')).toBeInTheDocument()
    expect(screen.getByRole('note')).toHaveTextContent('Dados fictícios, gerados para fins acadêmicos.')
  })

  it('RQ-T154-01: o relatório tem o caminho de volta ao painel, na aba Resumo', async () => {
    renderizar()

    expect(await screen.findByRole('link', { name: '← Voltar ao painel' })).toHaveAttribute('href', `${base}/resumo`)
  })

  it('RQ-T154-02: os valores do período vêm da URL, entram nos campos e na chamada', async () => {
    renderizar('?de=2026-11-01&ate=2026-11-30')

    await screen.findByRole('heading', { name: 'Recrutamento' })
    expect(gerar).toHaveBeenCalledWith(estudoBase.id, { de: '2026-11-01', ate: '2026-11-30' })
    expect(screen.getByLabelText('De')).toHaveValue('2026-11-01')
    expect(screen.getByLabelText('Até')).toHaveValue('2026-11-30')
  })

  it('RQ-T154-02: "Gerar" aplica o período, guarda na URL e chama a API de novo', async () => {
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    await usuario.type(screen.getByLabelText('De'), '2026-11-01')
    await usuario.type(screen.getByLabelText('Até'), '2026-11-30')
    await usuario.click(screen.getByRole('button', { name: 'Gerar' }))

    await waitFor(() => expect(gerar).toHaveBeenLastCalledWith(estudoBase.id, { de: '2026-11-01', ate: '2026-11-30' }))
    expect(gerar).toHaveBeenCalledTimes(2)
    // com período, a tela explica por que o funil pode não ser decrescente
    expect(await screen.findByText(/o funil pode não ser decrescente/)).toBeInTheDocument()
  })

  it('RQ-T154-02: período invertido mostra a mensagem e não chama a API', async () => {
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })
    gerar.mockClear()

    await usuario.type(screen.getByLabelText('De'), '2026-12-01')
    await usuario.type(screen.getByLabelText('Até'), '2026-11-30')
    await usuario.click(screen.getByRole('button', { name: 'Gerar' }))

    expect(screen.getByRole('alert')).toHaveTextContent('A data inicial do período não pode ser posterior à data final.')
    expect(gerar).not.toHaveBeenCalled()
  })

  it('RQ-T154-02: período invertido na URL também não chama a API', async () => {
    renderizar('?de=2026-12-01&ate=2026-11-30')

    expect(await screen.findByRole('alert')).toHaveTextContent('não pode ser posterior à data final')
    expect(gerar).not.toHaveBeenCalled()
  })

  it('RQ-T154-04: Exportar recrutamento baixa o blob da API autenticada e entrega o arquivo', async () => {
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    await usuario.click(screen.getByRole('button', { name: 'Exportar recrutamento' }))

    await waitFor(() => expect(salvar).toHaveBeenCalledOnce())
    expect(baixarCsv).toHaveBeenCalledWith(estudoBase.id, 'recrutamento', { de: '', ate: '' })
    expect(salvar).toHaveBeenCalledWith({ nome: 'relatorio-recrutamento-3f6c1a52-2026-11-30.csv', blob: expect.any(Blob) })
  })

  it('RQ-T154-04/05: Exportar acompanhamento usa o mesmo período mostrado na tela', async () => {
    const usuario = userEvent.setup()
    renderizar('?de=2026-11-01&ate=2026-11-30')
    await screen.findByRole('heading', { name: 'Recrutamento' })

    // um valor digitado e ainda não enviado não vale para o download
    await usuario.clear(screen.getByLabelText('Até'))
    await usuario.type(screen.getByLabelText('Até'), '2026-12-31')
    await usuario.click(screen.getByRole('button', { name: 'Exportar acompanhamento' }))

    await waitFor(() => expect(baixarCsv).toHaveBeenCalledOnce())
    expect(baixarCsv).toHaveBeenCalledWith(estudoBase.id, 'acompanhamento', { de: '2026-11-01', ate: '2026-11-30' })
  })

  it('RQ-T154-04: erro no download aparece na tela e não entrega arquivo', async () => {
    const usuario = userEvent.setup()
    baixarCsv.mockRejectedValue(erroHttp(404, 'Estudo não encontrado', 'RECURSO_NAO_ENCONTRADO'))
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    await usuario.click(screen.getByRole('button', { name: 'Exportar recrutamento' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível exportar o CSV. Estudo não encontrado')
    expect(salvar).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Exportar recrutamento' })).toBeEnabled()
  })

  it('RQ-T154-06: Imprimir chama window.print()', async () => {
    const usuario = userEvent.setup()
    const imprimir = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    await usuario.click(screen.getByRole('button', { name: 'Imprimir' }))

    expect(imprimir).toHaveBeenCalledOnce()
    imprimir.mockRestore()
  })

  it('RQ-T154-09: mostra o carregamento enquanto gera', () => {
    gerar.mockReturnValue(new Promise(() => undefined))
    renderizar()

    expect(screen.getByText('Gerando o relatório…')).toBeInTheDocument()
  })

  it('RQ-T154-09: erro mostra a mensagem e "Tentar de novo" chama a API outra vez', async () => {
    const usuario = userEvent.setup()
    gerar.mockRejectedValueOnce(erroHttp(500, 'Falha interna')).mockResolvedValue(relatorioDemo)
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível gerar o relatório.')
    await usuario.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('heading', { name: 'Recrutamento' })).toBeInTheDocument()
    expect(gerar).toHaveBeenCalledTimes(2)
  })

  it('RQ-T154-09: período sem dados mostra a mensagem e esconde as seções de números', async () => {
    gerar.mockResolvedValue(relatorioVazio)
    renderizar('?de=2026-01-01&ate=2026-01-31')

    expect(await screen.findByText(/Não há dados neste período/)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Recrutamento' })).not.toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Dados do estudo e de quem gerou o relatório' })).toBeInTheDocument()
  })

  it('RQ-T154-09: estudo sem nenhum dado e sem período tem a sua própria mensagem', async () => {
    gerar.mockResolvedValue({ ...relatorioVazio, cabecalho: { ...relatorioVazio.cabecalho, periodoDe: null, periodoAte: null } })
    renderizar()

    expect(await screen.findByText(/ainda não tem candidatos, visitas, retiradas nem pedidos/)).toBeInTheDocument()
  })

  it('taxa de comparecimento nula aparece como —', async () => {
    gerar.mockResolvedValue({ ...relatorioDemo, acompanhamento: { ...relatorioDemo.acompanhamento, taxaComparecimento: null } })
    renderizar()

    expect(within(await screen.findByRole('table', { name: 'Comparecimento' })).getByText('—')).toBeInTheDocument()
  })

  it('RQ-T154-10: explica, em texto curto, as datas que o período usa', async () => {
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    const nota = screen.getByText(/O período filtra cada número pela data do fato contado/)
    for (const trecho of ['cadastro do candidato', 'inclusão', 'data agendada', 'data sugerida', 'data da retirada', 'data do pedido', 'sem data de cadastro']) {
      expect(nota).toHaveTextContent(trecho)
    }
  })

  it('o relatório nunca mostra o nome do participante, só o código', async () => {
    renderizar()
    await screen.findByRole('heading', { name: 'Recrutamento' })

    expect(screen.getByText('CAND-005')).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/\(Ficticia\)/)
  })
})
