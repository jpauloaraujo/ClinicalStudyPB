import { expect, type Locator, type Page } from '@playwright/test'

// Relatório de recrutamento e acompanhamento do estudo (RF22, T154). Aberto pelo botão "Gerar relatório" do painel;
// o período vive na URL (?de=&ate=) e as tabelas têm caption.
export class RelatorioPage {
  private readonly page: Page

  constructor(page: Page) {
    this.page = page
  }

  readonly relatorio = () => this.page.getByRole('region', { name: 'Relatório de recrutamento e acompanhamento' })

  /** Parte do painel (aba Resumo), como o usuário faz: pelo botão "Gerar relatório". */
  async abrirPeloPainel(estudoId: string) {
    await this.page.goto(`/estudos/${estudoId}/resumo`)
    await this.page.getByRole('link', { name: 'Gerar relatório' }).click()
    await this.esperarRelatorio()
  }

  async esperarRelatorio() {
    await expect(this.page.getByRole('heading', { level: 2, name: 'Relatório de recrutamento e acompanhamento' })).toBeVisible()
    await expect(this.tabela('Dados do estudo e de quem gerou o relatório')).toBeVisible()
  }

  tabela(titulo: string): Locator {
    return this.page.getByRole('table', { name: titulo })
  }

  /** Aplica o período pelo formulário; datas no formato aaaa-mm-dd. */
  async filtrar(de: string, ate: string) {
    const filtro = this.page.getByRole('form', { name: 'Período do relatório' })
    await filtro.getByLabel('De', { exact: true }).fill(de)
    await filtro.getByLabel('Até', { exact: true }).fill(ate)
    await filtro.getByRole('button', { name: 'Gerar' }).click()
  }

  /** Valor da linha de uma tabela chave-valor (Identificação) ou a quantidade de uma linha do funil. */
  async valorDaLinha(titulo: string, linha: string): Promise<string> {
    const celulas = this.tabela(titulo).getByRole('row', { name: new RegExp(`^${linha}(\\s|$)`) }).locator('td')
    return (await celulas.first().innerText()).trim()
  }

  async expectFunil(valores: Record<string, number>) {
    for (const [etapa, quantidade] of Object.entries(valores)) {
      await expect(this.tabela('Funil de recrutamento').getByRole('row', { name: `${etapa} ${quantidade}` })).toBeAttached()
    }
  }

  async expectSemDadosNoPeriodo() {
    await expect(this.page.getByText(/Não há dados neste período/)).toBeVisible()
  }

  /** Clica no botão e devolve o arquivo baixado (evento `download` do navegador). */
  async exportar(botao: 'Exportar recrutamento' | 'Exportar acompanhamento') {
    const [download] = await Promise.all([
      this.page.waitForEvent('download'),
      this.page.getByRole('button', { name: botao }).click(),
    ])
    return download
  }
}
