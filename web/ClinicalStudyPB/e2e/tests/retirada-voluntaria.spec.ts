import { expect as esperar } from '@playwright/test'
import { FichaParticipantePage } from '../pages/FichaParticipantePage'
import { ApiE2E, type ContaParticipanteE2E } from '../support/api'
import { capturar } from '../support/capturas'
import { nomeFicticio, sufixoUnico } from '../support/unico'
import { comoPerfil, test } from '../fixtures'

// Retirada voluntária pelo app, efetivada na web (RF20, T142).
// A partida é montada pela API, sem depender do perfil demo: o administrador cria a conta do participante, o
// coordenador a vincula, agenda a visita e o próprio participante (só pela API, ele usa o app) pede um reagendamento
// e depois a retirada. O coordenador efetiva o pedido pela aba Solicitações e o teste confere, pela API como o
// participante, a participação RETIRADO, o pedido de retirada ATENDIDA e o reagendamento recusado pelo fechamento.
// O pesquisador só consulta: vê o pedido e não tem ação.

const MOTIVO_PEDIDO = 'Mudança de cidade e falta de tempo para as visitas'

type Cenario = {
  estudoId: string
  participante: ContaParticipanteE2E
  retiradaId: string
  reagendamentoId: string
}

async function prepararPedidoDeRetirada(): Promise<Cenario> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  const admin = await ApiE2E.como('ADMINISTRADOR')
  try {
    const { estudoId, retornoId } = await pesquisador.estudoParaAgendamento(`Estudo Retirada Voluntária ${sufixoUnico()}`)
    const participante = await coordenador.participanteComConta(estudoId, nomeFicticio('Participante Retirante'), admin)
    const visitas = await coordenador.visitasDoParticipante(participante.participacaoId)
    const retorno = visitas.find((v) => v.visitaPlanejadaId === retornoId)
    esperar(retorno, 'a visita Retorno deve aparecer nas visitas do participante').toBeDefined()
    const visitaAgendadaId = await coordenador.agendar(
      participante.participacaoId,
      retornoId,
      `${retorno!.dataSugerida}T09:00`,
    )
    await pesquisador.avancar(estudoId, 'EXECUCAO')

    const comoParticipante = await ApiE2E.comoParticipante(participante.email, participante.senha)
    try {
      // o reagendamento vem antes: depois do pedido de retirada o RF19 fica bloqueado para o participante
      const reagendamento = await comoParticipante.pedirReagendamento(visitaAgendadaId, {
        motivo: 'Compromisso de trabalho no dia da visita',
      })
      const retirada = await comoParticipante.pedirRetirada(estudoId, MOTIVO_PEDIDO)
      return { estudoId, participante, retiradaId: retirada.id, reagendamentoId: reagendamento.id }
    } finally {
      await comoParticipante.encerrar()
    }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
    await admin.encerrar()
  }
}

test.describe('coordenador efetiva o pedido de retirada do participante (RF20)', { tag: '@regressao' }, () => {
  test.use(comoPerfil('COORDENADOR'))

  test('efetiva pela aba Solicitações e o participante passa a RETIRADO, com o reagendamento pendente recusado', async ({
    page,
    paginaSolicitacoes,
  }) => {
    let cenario!: Cenario
    await test.step('Partida pela API: participante com conta, reagendamento e pedido de retirada pendentes', async () => {
      cenario = await prepararPedidoDeRetirada()
    })
    const { estudoId, participante, retiradaId, reagendamentoId } = cenario

    await test.step('Coordenador vê os dois pedidos pendentes; o de retirada só tem "Registrar retirada"', async () => {
      await paginaSolicitacoes.goto(estudoId)
      await paginaSolicitacoes.expectContagemNaAba(2)
      // o mesmo participante tem as duas linhas: o filtro por tipo separa o pedido de retirada
      await paginaSolicitacoes.filtrarTipo('RETIRADA')
      await paginaSolicitacoes.expectSolicitacao(participante.codigo, {
        nome: participante.nome,
        motivo: MOTIVO_PEDIDO,
        situacao: 'Pendente',
      })
      await paginaSolicitacoes.expectSoRegistrarRetirada(participante.codigo)
      await paginaSolicitacoes.rolarParaOTopo()
      await capturar(page, 'rf20-solicitacao-web')
    })

    await test.step('Coordenador efetiva: diálogo preenchido, solicitante fixo e aviso do reagendamento recusado', async () => {
      const confirmacao = await paginaSolicitacoes.efetivarRetirada(participante.codigo, {
        motivoEsperado: MOTIVO_PEDIDO,
        reagendamentos: 1,
      })
      esperar(confirmacao).toContain('1 visita futura agendada foi cancelada')
      await paginaSolicitacoes.expectContagemNaAba(0)
    })

    await test.step('A ficha do participante mostra RETIRADO e os dados da retirada', async () => {
      const ficha = new FichaParticipantePage(page)
      await ficha.goto(estudoId, participante.participacaoId)
      await page.getByText('Participante retirado do estudo').waitFor()
      await esperar(page.getByRole('region', { name: 'Dados da retirada' })).toContainText(MOTIVO_PEDIDO)
      await esperar(page.getByRole('region', { name: 'Dados da retirada' })).toContainText('Participante')
      await esperar(page.getByRole('region', { name: 'Pedido de retirada' })).toHaveCount(0)
      await esperar(page.getByRole('button', { name: 'Registrar retirada' })).toHaveCount(0)
      await capturar(page, 'rf20-efetivada')
    })

    await test.step('Conferência pela API como o participante: RETIRADO, retirada ATENDIDA e reagendamento RECUSADA', async () => {
      const api = await ApiE2E.comoParticipante(participante.email, participante.senha)
      try {
        const estudo = await api.meuEstudo(estudoId)
        esperar(estudo.situacaoParticipacao).toBe('RETIRADO')
        esperar(estudo.pedidoRetiradaPendente).toBeNull()
        esperar(estudo.podeSolicitarRetirada).toBe(false)

        const pedidos = await api.meusPedidos()
        const retirada = pedidos.find((p) => p.id === retiradaId)
        esperar(retirada, 'o pedido de retirada deve aparecer em GET /api/me/pedidos').toBeDefined()
        esperar(retirada!.situacao).toBe('ATENDIDA')
        esperar(retirada!.respondidoEm).not.toBeNull()
        const reagendamento = pedidos.find((p) => p.id === reagendamentoId)
        esperar(reagendamento, 'o reagendamento deve aparecer em GET /api/me/pedidos').toBeDefined()
        esperar(reagendamento!.situacao).toBe('RECUSADA')
        esperar(reagendamento!.resposta).toBe('participante retirado')
      } finally {
        await api.encerrar()
      }
    })
  })
})

test.describe('pesquisador consulta o pedido de retirada sem ação (RF20)', { tag: '@regressao' }, () => {
  test.use(comoPerfil('PESQUISADOR'))

  test('vê o pedido pendente na aba e na ficha, sem botões para efetivar', async ({ page, paginaSolicitacoes }) => {
    const { estudoId, participante } = await prepararPedidoDeRetirada()

    await paginaSolicitacoes.goto(estudoId)
    await paginaSolicitacoes.filtrarTipo('RETIRADA')
    await paginaSolicitacoes.expectSolicitacao(participante.codigo, { nome: participante.nome, situacao: 'Pendente' })
    await paginaSolicitacoes.expectSomenteLeitura()

    await new FichaParticipantePage(page).goto(estudoId, participante.participacaoId)
    await esperar(page.getByRole('region', { name: 'Pedido de retirada' })).toContainText(
      'Retirada solicitada pelo participante em',
    )
    await esperar(page.getByRole('region', { name: 'Pedido de retirada' })).toContainText(MOTIVO_PEDIDO)
    await esperar(page.getByRole('button', { name: 'Registrar retirada' })).toHaveCount(0)
  })
})
