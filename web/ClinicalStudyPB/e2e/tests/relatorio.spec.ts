import { readFile } from 'node:fs/promises'
import { expect as esperar } from '@playwright/test'
import { ApiE2E, hojeNoFusoDoCentro } from '../support/api'
import { capturar } from '../support/capturas'
import { nomeFicticio, sufixoUnico } from '../support/unico'
import { comoPerfil, expect, test } from '../fixtures'

// Relatório de recrutamento e acompanhamento do estudo (RF22, T156).
// O CI não carrega o perfil demo: o estudo é montado pela API com valores conhecidos (ajuste 16), como no painel.
// A visita atrasada nasce pela API (ajuste 17): agendada para hoje às 00:00 no fuso do centro.
//
// Cenário (três participantes ativos, limite 5):
//   P1  Triagem REALIZADA hoje · Retorno agendado para hoje + 5
//   P2  Triagem AGENDADA hoje 00:00 (atrasada) · Retorno agendado para hoje + 5
//   P3  nenhuma visita agendada (2 não agendadas)
//   + 1 candidato só cadastrado e 1 não elegível
// Tudo é criado hoje: o período [hoje, hoje] mostra os mesmos números do estudo inteiro e um período antigo, nenhum.
// A API é a referência: a tela, o painel e o CSV precisam mostrar os mesmos números.

type Cenario = { estudoId: string; titulo: string }

const BOM = [0xef, 0xbb, 0xbf]

async function montarCenario(): Promise<Cenario> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  try {
    const titulo = `Estudo Relatorio ${sufixoUnico()}`
    const { estudoId, triagemId, retornoId } = await pesquisador.estudoParaAgendamento(titulo, 5)

    const p1 = await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Relatorio A'))
    const p2 = await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Relatorio B'))
    await coordenador.participanteIncluido(estudoId, nomeFicticio('Participante Relatorio C'))
    await coordenador.cadastrarCandidato(estudoId, nomeFicticio('Candidato Cadastrado'))
    const naoElegivel = await coordenador.cadastrarCandidato(estudoId, nomeFicticio('Candidato Nao Elegivel'))
    await coordenador.avaliar(estudoId, naoElegivel, false)

    await coordenador.visitaRealizada(p1.participacaoId, triagemId)
    await coordenador.visitaAtrasada(p2.participacaoId, triagemId)
    for (const participacaoId of [p1.participacaoId, p2.participacaoId]) {
      await coordenador.agendar(participacaoId, retornoId, `${hojeNoFusoDoCentro(5)}T10:00`)
    }

    const relatorio = await coordenador.relatorio(estudoId)
    esperar(relatorio.recrutamento).toMatchObject({ cadastrados: 5, incluidos: 3 })
    esperar(relatorio.acompanhamento.totais).toMatchObject({ realizadas: 1, pendentes: 2, atrasadas: 1, naoAgendadas: 2 })
    return { estudoId, titulo }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
  }
}

function dataBr(iso: string) {
  const [ano, mes, dia] = iso.split('-')
  return `${dia}/${mes}/${ano}`
}

test.describe('relatório do estudo (RF22)', { tag: '@regressao' }, () => {
  let cenario: Cenario

  test.beforeAll(async () => {
    cenario = await montarCenario()
  })

  test.describe('coordenador', () => {
    test.use(comoPerfil('COORDENADOR'))

    test('abre pelo painel e mostra os mesmos números da API e do painel, com quem gerou e quando', async ({
      page,
      paginaRelatorio,
    }) => {
      await paginaRelatorio.abrirPeloPainel(cenario.estudoId)
      await expect(page).toHaveURL(new RegExp(`/estudos/${cenario.estudoId}/relatorio$`))

      const coordenador = await ApiE2E.como('COORDENADOR')
      try {
        const relatorio = await coordenador.relatorio(cenario.estudoId)
        const painel = await coordenador.painel(cenario.estudoId)
        const { recrutamento, acompanhamento } = relatorio

        await paginaRelatorio.expectFunil({
          Cadastrados: recrutamento.cadastrados,
          Avaliados: recrutamento.avaliados,
          Elegíveis: recrutamento.elegiveis,
          'Com consentimento': recrutamento.comConsentimento,
          Incluídos: recrutamento.incluidos,
        })
        // Igualdade com o painel (RQ-T156-04): candidatos e participantes
        expect(recrutamento.cadastrados).toBe(painel.candidatos.total)
        expect(recrutamento.incluidos).toBe(painel.candidatos.incluido)

        const t = acompanhamento.totais
        await expect(
          paginaRelatorio
            .tabela('Visitas por visita prevista')
            .getByRole('row', { name: `Total ${t.realizadas} ${t.ausentes} ${t.canceladas} ${t.pendentes} ${t.atrasadas} ${t.naoAgendadas}` }),
        ).toBeAttached()
        for (const campo of ['realizadas', 'ausentes', 'canceladas', 'pendentes', 'atrasadas', 'naoAgendadas']) {
          expect(t[campo], campo).toBe(painel.visitas[campo])
        }

        const identificacao = 'Dados do estudo e de quem gerou o relatório'
        expect(await paginaRelatorio.valorDaLinha(identificacao, 'Estudo')).toBe(cenario.titulo)
        expect(await paginaRelatorio.valorDaLinha(identificacao, 'Período do relatório')).toBe('Estudo inteiro')
        expect(await paginaRelatorio.valorDaLinha(identificacao, 'Gerado por')).toBe(relatorio.cabecalho.geradoPor)
        expect(await paginaRelatorio.valorDaLinha(identificacao, 'Gerado em')).toMatch(/^\d{2}\/\d{2}\/\d{4} \d{2}:\d{2}$/)
        await expect(page.getByRole('note')).toContainText('Dados fictícios')
        await capturar(page, 'rf22-relatorio')
      } finally {
        await coordenador.encerrar()
      }
    })

    test('aplica um período: a URL guarda as datas e os números são os do período; período antigo não tem dados', async ({
      page,
      paginaRelatorio,
    }) => {
      const hoje = hojeNoFusoDoCentro()
      await paginaRelatorio.abrirPeloPainel(cenario.estudoId)

      await paginaRelatorio.filtrar(hoje, hoje)
      await expect(page).toHaveURL(new RegExp(`/relatorio\\?de=${hoje}&ate=${hoje}$`))
      const identificacao = 'Dados do estudo e de quem gerou o relatório'
      await expect.poll(() => paginaRelatorio.valorDaLinha(identificacao, 'Período do relatório')).toBe(
        `${dataBr(hoje)} a ${dataBr(hoje)}`,
      )
      const coordenador = await ApiE2E.como('COORDENADOR')
      try {
        const doPeriodo = await coordenador.relatorio(cenario.estudoId, { de: hoje, ate: hoje })
        await paginaRelatorio.expectFunil({
          Cadastrados: doPeriodo.recrutamento.cadastrados,
          Incluídos: doPeriodo.recrutamento.incluidos,
        })
      } finally {
        await coordenador.encerrar()
      }

      await paginaRelatorio.filtrar(hojeNoFusoDoCentro(-30), hojeNoFusoDoCentro(-10))
      await paginaRelatorio.expectSemDadosNoPeriodo()
    })

    test('baixa os dois CSV com o período da tela: nome, BOM e linhas de dados', async ({ page, paginaRelatorio }) => {
      const hoje = hojeNoFusoDoCentro()
      await page.goto(`/estudos/${cenario.estudoId}/relatorio?de=${hoje}&ate=${hoje}`)
      await paginaRelatorio.esperarRelatorio()

      const recrutamento = await paginaRelatorio.exportar('Exportar recrutamento')
      expect(recrutamento.suggestedFilename()).toBe(
        `relatorio-recrutamento-${cenario.estudoId.slice(0, 8)}-${hoje}.csv`,
      )
      const bytes = await readFile(await recrutamento.path())
      expect([...bytes.subarray(0, 3)]).toEqual(BOM)
      const texto = bytes.subarray(3).toString('utf8')
      expect(texto).toContain('Dados fictícios, gerados para fins acadêmicos.')
      expect(texto).toContain(`Período;${dataBr(hoje)} a ${dataBr(hoje)}`)
      expect(texto).toContain('seção;item;quantidade')
      expect(texto).toContain('Funil;Cadastrados;5')
      expect(texto).toContain('Funil;Incluídos;3')
      expect(texto).not.toMatch(/Participante Relatorio/) // só o código do participante, nunca o nome

      const acompanhamento = await paginaRelatorio.exportar('Exportar acompanhamento')
      expect(acompanhamento.suggestedFilename()).toBe(
        `relatorio-acompanhamento-${cenario.estudoId.slice(0, 8)}-${hoje}.csv`,
      )
      const csv = (await readFile(await acompanhamento.path())).subarray(3).toString('utf8')
      expect(csv).toContain('visita;realizadas;ausentes;canceladas;pendentes;atrasadas;não agendadas')
      // Período [hoje, hoje]: as visitas de hoje + 5 ficam de fora; a Triagem de P3 (sugerida para hoje) é não agendada
      expect(csv).toContain('Total;1;0;0;0;1;1')
      expect(csv).toContain('Taxa de comparecimento;100%')
    })

    test('período invertido mostra a mensagem e não chama a API', async ({ page, paginaRelatorio }) => {
      await paginaRelatorio.abrirPeloPainel(cenario.estudoId)
      const chamadas: string[] = []
      page.on('request', (requisicao) => {
        if (requisicao.url().includes('/relatorio')) chamadas.push(requisicao.url())
      })

      await paginaRelatorio.filtrar(hojeNoFusoDoCentro(), hojeNoFusoDoCentro(-5))

      await expect(page.getByRole('alert')).toContainText('A data inicial do período não pode ser posterior à data final.')
      await expect(page).not.toHaveURL(/de=/)
      expect(chamadas).toEqual([])
      await capturar(page, 'rf22-erro-periodo')
    })

    test('a versão para impressão esconde menu, abas, filtros e botões e mantém o aviso e as tabelas', async ({
      page,
      paginaRelatorio,
    }) => {
      await paginaRelatorio.abrirPeloPainel(cenario.estudoId)
      await page.emulateMedia({ media: 'print' })

      await expect(page.getByRole('button', { name: 'Imprimir' })).toBeHidden()
      await expect(page.getByRole('button', { name: 'Exportar recrutamento' })).toBeHidden()
      await expect(page.getByRole('form', { name: 'Período do relatório' })).toBeHidden()
      await expect(page.getByRole('link', { name: 'Gerar relatório' })).toHaveCount(0)
      await expect(page.getByRole('navigation')).toBeHidden()
      await expect(page.getByRole('note')).toBeVisible()
      await expect(paginaRelatorio.tabela('Funil de recrutamento')).toBeVisible()
      await expect(paginaRelatorio.tabela('Visitas por visita prevista')).toBeVisible()
      await capturar(page, 'rf22-impressao')
    })
  })

  test.describe('pesquisador', () => {
    test.use(comoPerfil('PESQUISADOR'))

    test('também gera o relatório e vê os mesmos números', async ({ paginaRelatorio }) => {
      await paginaRelatorio.abrirPeloPainel(cenario.estudoId)
      await paginaRelatorio.expectFunil({ Cadastrados: 5, Incluídos: 3 })
      await expect(paginaRelatorio.tabela('Visitas por visita prevista').getByRole('row', { name: 'Total 1 0 0 2 1 2' })).toBeAttached()
    })
  })
})
