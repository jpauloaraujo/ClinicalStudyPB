import { FichaParticipantePage } from '../pages/FichaParticipantePage'
import { ApiE2E, hojeNoFusoDoCentro } from '../support/api'
import { nomeFicticio, sufixoUnico } from '../support/unico'
import { caminhoSessao } from '../support/sessao'
import { expect, test } from '../fixtures'

type CenarioDesfecho = {
  estudoId: string
  participacaoId: string
  visitas: { nome: string; id: string }[]
}

async function prepararCenario(): Promise<CenarioDesfecho> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  try {
    const estudoId = await pesquisador.criarEstudo(`Estudo Desfechos ${sufixoUnico()}`)
    await pesquisador.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await pesquisador.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    const visitaRealizadaId = await pesquisador.criarVisita(estudoId, 'Triagem', 0)
    const visitaAusenteId = await pesquisador.criarVisita(estudoId, 'Retorno ausente', 1, 1)
    const visitaCanceladaId = await pesquisador.criarVisita(estudoId, 'Retorno cancelado', 15)
    await pesquisador.avancar(estudoId, 'RECRUTAMENTO')

    const { participacaoId } = await coordenador.participanteIncluido(
      estudoId,
      nomeFicticio('Participante Desfecho'),
    )
    const visitasDoParticipante = await coordenador.visitasDoParticipante(participacaoId)
    const visitasPlanejadas = [
      { nome: 'Triagem', visitaPlanejadaId: visitaRealizadaId },
      { nome: 'Retorno ausente', visitaPlanejadaId: visitaAusenteId },
      { nome: 'Retorno cancelado', visitaPlanejadaId: visitaCanceladaId },
    ]
    const visitas: { nome: string; id: string }[] = []
    for (const { nome, visitaPlanejadaId } of visitasPlanejadas) {
      const visita = visitasDoParticipante.find((item) => item.visitaPlanejadaId === visitaPlanejadaId)
      expect(visita, `visita prevista ${nome} deve aparecer na agenda do participante`).toBeDefined()
      const dataHora = nome === 'Retorno ausente'
        ? `${hojeNoFusoDoCentro()}T00:00`
        : `${visita!.dataSugerida}T00:00`

      const id = await coordenador.agendar(
        participacaoId,
        visitaPlanejadaId,
        dataHora,
      )
      visitas.push({ nome, id })
    }
    return { estudoId, participacaoId, visitas }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
  }
}

test.describe('desfecho da visita (RF13)', { tag: '@regressao' }, () => {
  test('registra realização, ausência e cancelamento; bloqueia cancelamento sem motivo', async ({ browser }) => {
    const cenario = await prepararCenario()
    const contexto = await browser.newContext({
    storageState: caminhoSessao('COORDENADOR'),
    locale: 'pt-BR',
    timezoneId: 'UTC',
  })
    const page = await contexto.newPage()

    try {
      for (const { nome, id } of cenario.visitas.slice(0, 2)) {
        await page.goto(`/estudos/${cenario.estudoId}/participantes/${cenario.participacaoId}/visitas/${id}`)
        await expect(page.getByRole('heading', { level: 2, name: 'Visita agendada' })).toBeVisible()
        await page.getByRole('button', { name: 'Registrar desfecho' }).click()
        const dialogo = page.getByRole('dialog', { name: 'Registrar desfecho da visita' })
        await dialogo.getByRole('radio', { name: nome === 'Triagem' ? 'Realizada' : 'Ausente' }).check()
        if (nome === 'Retorno ausente') {
          await dialogo.getByLabel('Observação (opcional)').fill('Participante não compareceu')
        }
        await dialogo.getByRole('button', { name: 'Confirmar' }).click()
        await expect(dialogo).toHaveCount(0)
        await expect(page.getByRole('status')).toContainText(
          nome === 'Triagem' ? 'Desfecho registrado: visita realizada.' : 'Desfecho registrado: visita ausente.',
        )
      }

      const visitaCancelada = cenario.visitas[2]
      await page.goto(
        `/estudos/${cenario.estudoId}/participantes/${cenario.participacaoId}/visitas/${visitaCancelada.id}`,
      )
      await page.getByRole('button', { name: 'Registrar desfecho' }).click()
      const dialogo = page.getByRole('dialog', { name: 'Registrar desfecho da visita' })
      await dialogo.getByRole('radio', { name: 'Cancelada' }).check()
      const confirmar = dialogo.getByRole('button', { name: 'Confirmar' })
      await expect(confirmar).toBeDisabled()
      await dialogo.getByLabel('Motivo do cancelamento').fill('Centro sem atendimento neste dia')
      await expect(confirmar).toBeEnabled()
      await confirmar.click()
      await expect(dialogo).toHaveCount(0)
      await expect(page.getByRole('status')).toContainText('Desfecho registrado: visita cancelada.')

      const ficha = new FichaParticipantePage(page)
      await ficha.goto(cenario.estudoId, cenario.participacaoId)
      await ficha.expectResumo({ realizadas: 1, ausentes: 1, canceladas: 1, pendentes: 0 })
      await ficha.expectSituacaoDaVisita('Triagem', 'Realizada')
      await ficha.expectSituacaoDaVisita('Retorno ausente', 'Ausente')
      await ficha.expectSituacaoDaVisita('Retorno cancelado', 'Cancelada')
    } finally {
      await contexto.close()
    }
  })
})
