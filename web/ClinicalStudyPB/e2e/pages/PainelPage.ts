import { expect, type Locator, type Page } from '@playwright/test'

// Painel de indicadores do estudo na aba Resumo (RF21, T146). Cada cartão com link tem o nome acessível
// "<rótulo>: <valor>. Abrir a lista"; sem link (candidatos para o pesquisador), o cartão é só texto.
export class PainelPage {
  private readonly page: Page

  constructor(page: Page) {
    this.page = page
  }

  readonly painel = () => this.page.getByRole('region', { name: 'Indicadores' })

  async goto(estudoId: string) {
    await this.page.goto(`/estudos/${estudoId}/resumo`)
    await expect(this.page.getByRole('heading', { level: 2, name: 'Resumo' })).toBeVisible()
  }

  /** Espera os indicadores carregarem (o painel tem a hora em que os números foram calculados). */
  async esperarIndicadores() {
    await expect(this.painel().getByText(/^Atualizado em/)).toBeVisible()
  }

  cartao(rotulo: string): Locator {
    return this.painel().getByRole('link', { name: new RegExp(`^${rotulo}: \\d+\\. Abrir a lista$`) })
  }

  grupo(nome: string): Locator {
    return this.painel().getByRole('region', { name: nome })
  }

  /** O cartão (com link) mostra exatamente este número. */
  async expectCartao(rotulo: string, valor: number) {
    await expect(this.cartao(rotulo)).toHaveAccessibleName(`${rotulo}: ${valor}. Abrir a lista`)
  }

  async abrir(rotulo: string) {
    await this.cartao(rotulo).click()
  }

  async expectVagas(texto: string) {
    await expect(this.painel().getByText(texto)).toBeVisible()
    await expect(this.painel().getByRole('progressbar', { name: 'Vagas ocupadas' })).toBeVisible()
  }

  async expectTabelaDeVisitas(linhas: [string, number][]) {
    const tabela = this.painel().getByRole('table', { name: 'Visitas por situação' })
    for (const [situacao, valor] of linhas) {
      await expect(tabela.getByRole('row', { name: `${situacao} ${valor}` })).toBeAttached()
    }
  }

  async expectEstudoSemDados() {
    await expect(this.painel().getByText(/ainda não tem candidatos nem participantes/)).toBeVisible()
  }
}
