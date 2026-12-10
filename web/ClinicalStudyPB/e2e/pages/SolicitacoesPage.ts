import { expect, type Locator, type Page } from '@playwright/test'

// Aba Solicitações do estudo (RF19, T132 / T135): lista pedidos dos participantes com contagem de pendentes na aba,
// filtros de tipo e situação, diálogos Atender e Recusar (somente coordenador) e modo somente leitura (pesquisador).
export class SolicitacoesPage {
  private readonly page: Page

  constructor(page: Page) {
    this.page = page
  }

  private readonly abas = () => this.page.getByRole('navigation', { name: 'Seções do estudo' })
  private readonly regiao = () => this.page.getByRole('region', { name: 'Solicitações do estudo' })
  private readonly linha = (codigo: string): Locator => this.regiao().getByRole('row').filter({ hasText: codigo })

  async goto(estudoId: string) {
    await this.page.goto(`/estudos/${estudoId}/solicitacoes`)
    await expect(this.page.getByRole('heading', { level: 2, name: 'Solicitações' })).toBeVisible()
    await expect(this.regiao()).toBeVisible()
  }

  /** Volta a página (e qualquer área rolada) ao topo para que o cabeçalho fixo não sobreponha a captura. */
  async rolarParaOTopo() {
    await this.page.evaluate(() => {
      window.scrollTo(0, 0)
      document.querySelectorAll<HTMLElement>('*').forEach((elemento) => {
        if (elemento.scrollTop > 0) elemento.scrollTop = 0
      })
    })
  }

  /** Confere o rótulo da aba Solicitações: "Solicitações (N)" quando há pendentes, ou "Solicitações" quando zera. */
  async expectContagemNaAba(pendentes: number) {
    const rotulo = pendentes > 0 ? `Solicitações (${pendentes})` : 'Solicitações'
    await expect(this.abas().getByRole('link', { name: rotulo, exact: true })).toBeVisible()
  }

  async expectSolicitacao(
    codigo: string,
    detalhes: {
      nome?: string
      visita?: string
      motivo?: string
      situacao?: 'Pendente' | 'Atendida' | 'Recusada'
      resposta?: string
    },
  ) {
    const linha = this.linha(codigo)
    await expect(linha).toBeVisible()
    if (detalhes.nome) await expect(linha).toContainText(detalhes.nome)
    if (detalhes.visita) await expect(linha).toContainText(detalhes.visita)
    if (detalhes.motivo) await expect(linha).toContainText(detalhes.motivo)
    if (detalhes.situacao) await expect(linha).toContainText(detalhes.situacao)
    if (detalhes.resposta) await expect(linha).toContainText(detalhes.resposta)
  }

  async filtrarTipo(valor: '' | 'REAGENDAMENTO' | 'RETIRADA') {
    await this.regiao().getByLabel('Tipo').selectOption(valor)
    // espera a lista refeita: sem as linhas do outro tipo (a URL guarda o filtro, mas a tabela recarrega depois)
    if (valor) {
      await expect(this.page).toHaveURL(new RegExp(`tipo=${valor}`))
      const outro = valor === 'RETIRADA' ? 'Reagendamento' : 'Retirada'
      await expect(this.regiao().getByRole('row').filter({ has: this.page.locator('.etiqueta', { hasText: outro }) })).toHaveCount(0)
    }
  }

  async filtrarSituacao(valor: '' | 'PENDENTE' | 'ATENDIDA' | 'RECUSADA') {
    await this.regiao().getByLabel('Situação').selectOption(valor)
  }

  async abrirDialogoAtender(codigo: string): Promise<Locator> {
    await this.linha(codigo).getByRole('button', { name: 'Atender' }).click()
    const dialogo = this.page.getByRole('dialog', { name: 'Atender solicitação de reagendamento' })
    await expect(dialogo).toBeVisible()
    return dialogo
  }

  /**
   * Atende o pedido de reagendamento do participante informado: confere a data pré-preenchida quando esperada,
   * ajusta data/hora quando informadas, confirma e devolve o texto da mensagem de confirmação.
   */
  async atender(
    codigo: string,
    opcoes: { dataEsperadaInicial?: string; data?: string; hora?: string } = {},
  ): Promise<string> {
    const dialogo = await this.abrirDialogoAtender(codigo)
    const campoData = dialogo.getByLabel(/^Data/)
    if (opcoes.dataEsperadaInicial) {
      await expect(campoData).toHaveValue(opcoes.dataEsperadaInicial)
    }
    if (opcoes.data) {
      await campoData.fill(opcoes.data)
    }
    if (opcoes.hora) {
      await dialogo.getByLabel(/^Hora/).fill(opcoes.hora)
    }
    await dialogo.getByRole('button', { name: 'Confirmar atendimento' }).click()
    await expect(dialogo).toHaveCount(0)

    const status = this.regiao().getByRole('status').filter({ hasText: `Solicitação de ${codigo} atendida.` })
    await expect(status).toBeVisible()
    return (await status.textContent()) ?? ''
  }

  /**
   * Tenta atender o pedido com uma data fora da janela válida e confere o erro no campo Data, mantendo o diálogo
   * aberto para captura e posterior cancelamento.
   */
  async tentarAtenderForaDaJanela(codigo: string, dataForaDaJanela: string, janelaPtBr: string) {
    const dialogo = await this.abrirDialogoAtender(codigo)
    await dialogo.getByLabel(/^Data/).fill(dataForaDaJanela)
    await dialogo.getByRole('button', { name: 'Confirmar atendimento' }).click()
    await expect(dialogo.getByText(`fora da janela válida desta visita (${janelaPtBr})`)).toBeVisible()
    await expect(this.regiao().getByRole('status').filter({ hasText: `Solicitação de ${codigo} atendida.` })).toHaveCount(
      0,
    )
  }

  async cancelarDialogoAtender() {
    const dialogo = this.page.getByRole('dialog', { name: 'Atender solicitação de reagendamento' })
    await dialogo.getByRole('button', { name: 'Cancelar' }).click()
    await expect(dialogo).toHaveCount(0)
  }

  /** Recusa o pedido de reagendamento passando pelas duas etapas (resposta obrigatória e confirmação explícita). */
  async recusar(codigo: string, resposta: string): Promise<string> {
    await this.linha(codigo).getByRole('button', { name: 'Recusar' }).click()
    const etapaFormulario = this.page.getByRole('dialog', { name: 'Recusar solicitação' })
    await expect(etapaFormulario).toBeVisible()
    await etapaFormulario.getByLabel(/^Resposta ao participante/).fill(resposta)
    await etapaFormulario.getByRole('button', { name: 'Continuar' }).click()

    const etapaConfirmacao = this.page.getByRole('dialog', { name: 'Confirmar recusa da solicitação' })
    await expect(etapaConfirmacao).toBeVisible()
    await expect(etapaConfirmacao).toContainText(resposta)
    await etapaConfirmacao.getByRole('button', { name: 'Confirmar recusa' }).click()
    await expect(etapaConfirmacao).toHaveCount(0)

    const status = this.regiao().getByRole('status').filter({ hasText: `Solicitação de ${codigo} recusada.` })
    await expect(status).toBeVisible()
    return (await status.textContent()) ?? ''
  }

  /** Abre o diálogo "Registrar retirada" do pedido de retirada do participante (RF20, T140). */
  async abrirDialogoRetirada(codigo: string): Promise<Locator> {
    await this.linha(codigo).getByRole('button', { name: 'Registrar retirada' }).click()
    const dialogo = this.page.getByRole('dialog', { name: 'Registrar retirada' })
    await expect(dialogo).toBeVisible()
    return dialogo
  }

  /** O pedido de retirada pendente só tem "Registrar retirada": nunca Atender nem Recusar. */
  async expectSoRegistrarRetirada(codigo: string) {
    const linha = this.linha(codigo)
    await expect(linha.getByRole('button', { name: 'Registrar retirada' })).toBeVisible()
    await expect(linha.getByRole('button', { name: 'Recusar' })).toHaveCount(0)
    await expect(linha.getByRole('button', { name: 'Atender' })).toHaveCount(0)
  }

  /** Efetiva o pedido pelas duas etapas do diálogo e devolve a mensagem de confirmação da aba. */
  async efetivarRetirada(codigo: string, opcoes: { motivoEsperado: string; reagendamentos?: number }): Promise<string> {
    const formulario = await this.abrirDialogoRetirada(codigo)
    await expect(formulario.getByLabel(/^Motivo da retirada/)).toHaveValue(opcoes.motivoEsperado)
    await expect(formulario.getByLabel('Quem solicitou')).toHaveValue('PARTICIPANTE')
    await expect(formulario.getByLabel('Quem solicitou')).toBeDisabled()
    await formulario.getByRole('button', { name: 'Continuar' }).click()

    const confirmacao = this.page.getByRole('dialog', { name: 'Confirmar retirada do participante' })
    await expect(confirmacao).toBeVisible()
    if (opcoes.reagendamentos) {
      await expect(confirmacao).toContainText(/pedidos? de reagendamento pendentes? (será|serão) recusados?/)
    }
    await confirmacao.getByRole('button', { name: 'Confirmar retirada' }).click()
    await expect(confirmacao).toHaveCount(0)

    const status = this.regiao().getByRole('status').filter({ hasText: `Retirada de ${codigo} registrada.` })
    await expect(status).toBeVisible()
    return (await status.textContent()) ?? ''
  }

  /** Pesquisador consulta em modo somente leitura: aviso visível e nenhum botão de ação. */
  async expectSomenteLeitura() {
    await expect(this.page.getByText('Seu perfil tem acesso apenas para consulta das solicitações.')).toBeVisible()
    await expect(this.regiao().getByRole('button', { name: 'Atender' })).toHaveCount(0)
    await expect(this.regiao().getByRole('button', { name: 'Recusar' })).toHaveCount(0)
    await expect(this.regiao().getByRole('button', { name: 'Registrar retirada' })).toHaveCount(0)
  }
}
