import { comoPerfil, expect, test } from '../fixtures'

// TEMPORÁRIO (branch tmp/capturas-rf21): capturas do RF21 sobre o perfil demo, para o README. Não vai para a develop.
const ESTUDO_DEMO = 'd7300000-0000-4000-8000-000000002601'
const ESTUDO_PLANEJAMENTO = 'd6300000-0000-4000-8000-000000000101'

test.use({ ...comoPerfil('COORDENADOR'), viewport: { width: 1280, height: 900 } })

test('capturas do painel com o perfil demo', async ({ page, paginaPainel }) => {
  await paginaPainel.goto(ESTUDO_DEMO)
  await paginaPainel.esperarIndicadores()
  for (const [rotulo, valor] of [
    ['Incluído', 5], ['Ativos', 4], ['Retirados', 1], ['Realizadas', 1], ['Pendentes', 5], ['Atrasadas', 1],
    ['Não agendadas', 5], ['Ausentes', 0], ['Canceladas', 1], ['Reagendamentos pendentes', 2], ['Retiradas pendentes', 1],
  ] as [string, number][]) {
    await paginaPainel.expectCartao(rotulo, valor)
  }
  await paginaPainel.expectVagas('5 de 8 vagas ocupadas')
  await page.locator('.recharts-wrapper').waitFor()
  await page.waitForTimeout(500)
  await page.screenshot({ path: 'test-results/capturas/rf21-painel.png', fullPage: true })

  await paginaPainel.abrir('Atrasadas')
  await expect(page.getByRole('region', { name: 'Agenda do estudo' }).getByRole('link', { name: /^Abrir a visita / })).toHaveCount(1)
  await page.screenshot({ path: 'test-results/capturas/rf21-atrasadas.png', fullPage: true })

  await page.goto('/inicio')
  await expect(page.getByRole('region', { name: 'Visão geral dos estudos' }).getByRole('table')).toBeVisible()
  await page.screenshot({ path: 'test-results/capturas/rf21-visao-geral.png', fullPage: true })

  await paginaPainel.goto(ESTUDO_PLANEJAMENTO)
  await paginaPainel.expectEstudoSemDados()
  await page.screenshot({ path: 'test-results/capturas/rf21-estudo-vazio.png', fullPage: true })
})
