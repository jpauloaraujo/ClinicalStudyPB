import { expect as esperar } from '@playwright/test'
import { ApiE2E, hojeNoFusoDoCentro } from '../support/api'
import { capturar } from '../support/capturas'
import { nomeFicticio, sufixoUnico } from '../support/unico'
import { comoPerfil, expect, test } from '../fixtures'

// Painel de indicadores do estudo e visão geral da página inicial (RF21, T149).
// O CI não carrega o perfil demo: o estudo é montado pela API com valores conhecidos (ajuste 16). A visita atrasada
// também nasce pela API (ajuste 17): Triagem no dia 0 com tolerância 0, agendada para hoje às 00:00 no fuso do centro
// — o servidor só recusa datas anteriores a hoje, então o agendamento é aceito e já está no passado.
//
// Cenário (três participantes ativos, limite 5):
//   P1  Triagem REALIZADA hoje · Retorno agendado para hoje + 5
//   P2  Triagem AGENDADA hoje 00:00 (atrasada) · Retorno agendado para hoje + 5
//   P3  nenhuma visita agendada (2 não agendadas)
//   + 1 candidato só cadastrado e 1 não elegível
// Números esperados: candidatos 5 (cadastrado 1, não elegível 1, incluído 3); ativos 3, retirados 0, 3 de 5 vagas;
// visitas realizadas 1, pendentes 2, atrasadas 1, não agendadas 2, ausentes 0, canceladas 0; pedidos 0.

type Cenario = {
  estudoId: string
  titulo: string
  codigoAtrasada: string
  estudoVazioId: string
}

async function montarCenario(): Promise<Cenario> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  try {
    const titulo = `Estudo Painel ${sufixoUnico()}`
    const { estudoId, triagemId, retornoId } = await pesquisador.estudoParaAgendamento(titulo, 5)

    const p1 = await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Painel A'))
    const p2 = await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Painel B'))
    await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Painel C'))
    await coordenador.cadastrarCandidato(estudoId, nomeFicticio('Candidato Cadastrado'))
    const naoElegivel = await coordenador.cadastrarCandidato(estudoId, nomeFicticio('Candidato Nao Elegivel'))
    await coordenador.avaliar(estudoId, naoElegivel, false)

    await coordenador.visitaRealizada(p1.participacaoId, triagemId)
    await coordenador.visitaAtrasada(p2.participacaoId, triagemId)
    for (const participacaoId of [p1.participacaoId, p2.participacaoId]) {
      await coordenador.agendar(participacaoId, retornoId, `${hojeNoFusoDoCentro(5)}T10:00`)
    }

    const estudoVazioId = await pesquisador.criarEstudo(`Estudo Painel Vazio ${sufixoUnico()}`, 4)

    // A API é a referência: se os números divergirem aqui, o problema é do cenário, não da tela
    const painel = await coordenador.painel(estudoId)
    esperar(painel.visitas).toMatchObject({ realizadas: 1, pendentes: 2, atrasadas: 1, naoAgendadas: 2 })
    return { estudoId, titulo, codigoAtrasada: p2.codigo, estudoVazioId }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
  }
}

test.describe('painel de indicadores do estudo (RF21)', { tag: '@regressao' }, () => {
  let cenario: Cenario

  test.beforeAll(async () => {
    cenario = await montarCenario()
  })

  test.describe('coordenador', () => {
    test.use(comoPerfil('COORDENADOR'))

    test('vê os números do estudo e o cartão de atrasadas abre a agenda com exatamente essa visita', { tag: '@smoke' }, async ({
      page,
      paginaPainel,
    }) => {
      await paginaPainel.goto(cenario.estudoId)
      await paginaPainel.esperarIndicadores()

      await paginaPainel.expectCartao('Candidatos', 5)
      await paginaPainel.expectCartao('Cadastrado', 1)
      await paginaPainel.expectCartao('Não elegível', 1)
      await paginaPainel.expectCartao('Incluído', 3)
      await paginaPainel.expectCartao('Ativos', 3)
      await paginaPainel.expectCartao('Retirados', 0)
      await paginaPainel.expectVagas('3 de 5 vagas ocupadas')
      await paginaPainel.expectCartao('Realizadas', 1)
      await paginaPainel.expectCartao('Pendentes', 2)
      await paginaPainel.expectCartao('Atrasadas', 1)
      await paginaPainel.expectCartao('Não agendadas', 2)
      await paginaPainel.expectCartao('Ausentes', 0)
      await paginaPainel.expectCartao('Canceladas', 0)
      await paginaPainel.expectCartao('Reagendamentos pendentes', 0)
      await paginaPainel.expectCartao('Retiradas pendentes', 0)
      await paginaPainel.expectTabelaDeVisitas([
        ['Realizadas', 1],
        ['Pendentes', 2],
        ['Atrasadas', 1],
        ['Não agendadas', 2],
      ])
      await capturar(page, 'rf21-painel')

      await paginaPainel.abrir('Atrasadas')
      await expect(page).toHaveURL(new RegExp(`/estudos/${cenario.estudoId}/agenda\\?atrasada=true$`))
      const agenda = page.getByRole('region', { name: 'Agenda do estudo' })
      await expect(page.getByRole('status')).toContainText('Somente visitas atrasadas')
      await expect(agenda.getByRole('link', { name: /^Abrir a visita / })).toHaveCount(1)
      await expect(agenda.getByRole('link', { name: `Abrir a visita Triagem de ${cenario.codigoAtrasada}` })).toBeVisible()
      await expect(agenda.getByText('1 visita', { exact: false })).toBeVisible()
      await capturar(page, 'rf21-atrasadas')
    })

    test('o cartão de pendentes abre a agenda com as duas visitas a partir de agora', async ({ page, paginaPainel }) => {
      await paginaPainel.goto(cenario.estudoId)
      await paginaPainel.esperarIndicadores()

      await paginaPainel.abrir('Pendentes')
      await expect(page).toHaveURL(/agenda\?atrasada=false$/)
      await expect(
        page.getByRole('region', { name: 'Agenda do estudo' }).getByRole('link', { name: /^Abrir a visita Retorno / }),
      ).toHaveCount(2)
    })

    test('a página inicial lista o estudo com as pendências e leva ao painel', async ({ page }) => {
      await page.goto('/inicio')
      const visaoGeral = page.getByRole('region', { name: 'Visão geral dos estudos' })
      // Não depende dos totais globais: só a linha do estudo deste teste
      const linha = visaoGeral.getByRole('row', { name: new RegExp(cenario.titulo) })
      await expect(linha).toContainText('3 de 5')
      await expect(linha.getByRole('cell').nth(2)).toHaveText('1')
      await expect(linha).toContainText('Requer atenção')
      await capturar(page, 'rf21-visao-geral')

      await linha.getByRole('link', { name: `Abrir o painel de ${cenario.titulo}` }).click()
      await expect(page).toHaveURL(new RegExp(`/estudos/${cenario.estudoId}/resumo$`))
    })

    test('estudo sem dados mostra a mensagem, sem gráfico vazio', async ({ page, paginaPainel }) => {
      await paginaPainel.goto(cenario.estudoVazioId)
      await paginaPainel.expectEstudoSemDados()
      await expect(paginaPainel.painel().getByRole('table', { name: 'Visitas por situação' })).toHaveCount(0)
      await capturar(page, 'rf21-estudo-vazio')
    })
  })

  test.describe('pesquisador', () => {
    test.use(comoPerfil('PESQUISADOR'))

    test('vê os mesmos números; os candidatos aparecem sem link', async ({ paginaPainel }) => {
      await paginaPainel.goto(cenario.estudoId)
      await paginaPainel.esperarIndicadores()

      await expect(paginaPainel.grupo('Recrutamento').getByRole('link')).toHaveCount(0)
      await expect(paginaPainel.grupo('Recrutamento')).toContainText('Candidatos')
      await paginaPainel.expectCartao('Atrasadas', 1)
      await paginaPainel.expectCartao('Ativos', 3)
    })
  })
})
