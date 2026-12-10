import { expect as esperar } from '@playwright/test'
import { ApiE2E, type ContaParticipanteE2E } from '../support/api'
import { capturar } from '../support/capturas'
import { nomeFicticio, sufixoUnico } from '../support/unico'
import { comoPerfil, test } from '../fixtures'

// Atendimento dos pedidos de reagendamento na web (RF19, T135).
// O estado de partida é montado pela API sem depender do perfil demo (RQ-T135-02): para cada participante, o
// administrador cria a conta fictícia, o coordenador vincula (PUT /api/participacoes/{id}/conta) e o próprio
// participante faz login só pela API para abrir o pedido de reagendamento (RQ-T135-03). O coordenador atende um
// pedido e recusa outro pela interface web, e o teste confere pela API — como cada participante em GET /api/me/pedidos
// — a situação e a resposta (RQ-T135-01). Também cobre erro de data fora da janela (RQ-T135-04) e o modo somente
// leitura do pesquisador (RQ-T135-05).

const VISITA = 'Retorno'
const MOTIVO_ATENDER = 'Consulta médica no mesmo horário da visita'
const MOTIVO_RECUSAR = 'Viagem de trabalho prevista para a semana'
const RESPOSTA_RECUSA = 'Sem vaga disponível na janela válida; mantendo a data atual da visita.'

function somarDias(isoData: string, dias: number): string {
  const [ano, mes, dia] = isoData.split('-').map(Number)
  const data = new Date(Date.UTC(ano, mes - 1, dia + dias))
  return data.toISOString().slice(0, 10)
}

function ptBr(isoData: string): string {
  const [ano, mes, dia] = isoData.split('-')
  return `${dia}/${mes}/${ano}`
}

type PedidoPreparado = {
  participante: ContaParticipanteE2E
  visitaAgendadaId: string
  pedidoId: string
  dataOriginal: string
  janelaInicio: string
  janelaFim: string
  dataPreferida?: string
}

type CenarioSolicitacoes = {
  estudoId: string
  primeiro: PedidoPreparado
  segundo: PedidoPreparado
}

async function criarPedidoParaParticipante(
  coordenador: ApiE2E,
  admin: ApiE2E,
  estudoId: string,
  retornoId: string,
  prefixoNome: string,
  motivo: string,
  usarPreferenciaNaJanela: boolean,
): Promise<PedidoPreparado> {
  const participante = await coordenador.participanteComConta(estudoId, nomeFicticio(prefixoNome), admin)
  const visitas = await coordenador.visitasDoParticipante(participante.participacaoId)
  const retorno = visitas.find((v) => v.visitaPlanejadaId === retornoId)
  esperar(retorno, 'a visita Retorno deve aparecer nas visitas do participante').toBeDefined()

  const dataOriginal = retorno!.dataSugerida
  const janelaInicio = retorno!.janelaInicio
  const janelaFim = retorno!.janelaFim
  const visitaAgendadaId = await coordenador.agendar(participante.participacaoId, retornoId, `${dataOriginal}T09:00`)

  const apiParticipante = await ApiE2E.comoParticipante(participante.email, participante.senha)
  try {
    const dataPreferida = usarPreferenciaNaJanela ? janelaFim : undefined
    const pedido = await apiParticipante.pedirReagendamento(visitaAgendadaId, { motivo, dataPreferida })
    return {
      participante,
      visitaAgendadaId,
      pedidoId: pedido.id,
      dataOriginal,
      janelaInicio,
      janelaFim,
      dataPreferida,
    }
  } finally {
    await apiParticipante.encerrar()
  }
}

async function prepararEstudoComDoisPedidos(): Promise<CenarioSolicitacoes> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  const admin = await ApiE2E.como('ADMINISTRADOR')
  try {
    const { estudoId, retornoId } = await pesquisador.estudoParaAgendamento(`Estudo Solicitações ${sufixoUnico()}`)
    const primeiro = await criarPedidoParaParticipante(
      coordenador,
      admin,
      estudoId,
      retornoId,
      'Participante Alfa',
      MOTIVO_ATENDER,
      true,
    )
    const segundo = await criarPedidoParaParticipante(
      coordenador,
      admin,
      estudoId,
      retornoId,
      'Participante Beta',
      MOTIVO_RECUSAR,
      false,
    )
    await pesquisador.avancar(estudoId, 'EXECUCAO')
    return { estudoId, primeiro, segundo }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
    await admin.encerrar()
  }
}

async function prepararEstudoComUmPedido(): Promise<{ estudoId: string; pedido: PedidoPreparado }> {
  const pesquisador = await ApiE2E.como('PESQUISADOR')
  const coordenador = await ApiE2E.como('COORDENADOR')
  const admin = await ApiE2E.como('ADMINISTRADOR')
  try {
    const { estudoId, retornoId } = await pesquisador.estudoParaAgendamento(`Estudo Solicitação ${sufixoUnico()}`)
    const pedido = await criarPedidoParaParticipante(
      coordenador,
      admin,
      estudoId,
      retornoId,
      'Participante Gama',
      MOTIVO_ATENDER,
      true,
    )
    await pesquisador.avancar(estudoId, 'EXECUCAO')
    return { estudoId, pedido }
  } finally {
    await pesquisador.encerrar()
    await coordenador.encerrar()
    await admin.encerrar()
  }
}

test.describe('coordenador atende e recusa solicitações de reagendamento (RF19)', { tag: '@regressao' }, () => {
  test.use(comoPerfil('COORDENADOR'))

  test('atende um pedido e recusa outro, e cada participante vê a situação e a resposta pela API', async ({
    page,
    paginaSolicitacoes,
  }) => {
    let cenario!: CenarioSolicitacoes
    await test.step('Partida pela API: estudo em execução com dois participantes com conta e pedidos pendentes', async () => {
      cenario = await prepararEstudoComDoisPedidos()
    })
    const { estudoId, primeiro, segundo } = cenario

    await test.step('Coordenador abre a aba Solicitações e vê a contagem e os dois pedidos pendentes', async () => {
      await paginaSolicitacoes.goto(estudoId)
      await paginaSolicitacoes.expectContagemNaAba(2)
      await paginaSolicitacoes.expectSolicitacao(primeiro.participante.codigo, {
        nome: primeiro.participante.nome,
        visita: VISITA,
        motivo: MOTIVO_ATENDER,
        situacao: 'Pendente',
      })
      await paginaSolicitacoes.expectSolicitacao(segundo.participante.codigo, {
        nome: segundo.participante.nome,
        visita: VISITA,
        motivo: MOTIVO_RECUSAR,
        situacao: 'Pendente',
      })
      await paginaSolicitacoes.rolarParaOTopo()
      await capturar(page, 'rf19-solicitacoes')
    })

    const novaData = primeiro.dataPreferida!
    await test.step('Coordenador atende o primeiro pedido com a data preferida dentro da janela', async () => {
      const confirmacao = await paginaSolicitacoes.atender(primeiro.participante.codigo, {
        dataEsperadaInicial: novaData,
        hora: '14:30',
      })
      esperar(confirmacao).toContain(ptBr(novaData))
      await paginaSolicitacoes.expectContagemNaAba(1)
      await paginaSolicitacoes.rolarParaOTopo()
      await capturar(page, 'rf19-atendimento')
    })

    await test.step('Coordenador recusa o segundo pedido com resposta obrigatória e confere todas na lista', async () => {
      await paginaSolicitacoes.recusar(segundo.participante.codigo, RESPOSTA_RECUSA)
      await paginaSolicitacoes.expectContagemNaAba(0)

      await paginaSolicitacoes.filtrarSituacao('')
      await paginaSolicitacoes.expectSolicitacao(primeiro.participante.codigo, {
        visita: VISITA,
        situacao: 'Atendida',
      })
      await paginaSolicitacoes.expectSolicitacao(segundo.participante.codigo, {
        visita: VISITA,
        situacao: 'Recusada',
        resposta: RESPOSTA_RECUSA,
      })
      await paginaSolicitacoes.rolarParaOTopo()
      await capturar(page, 'rf19-recusa')
    })

    await test.step('Conferência pela API como cada participante (GET /api/me/pedidos): situação e resposta', async () => {
      const apiPrimeiro = await ApiE2E.comoParticipante(primeiro.participante.email, primeiro.participante.senha)
      try {
        const pedidos = await apiPrimeiro.meusPedidos()
        const atendido = pedidos.find((p) => p.id === primeiro.pedidoId)
        esperar(atendido, 'o primeiro participante deve ver seu pedido em GET /api/me/pedidos').toBeDefined()
        esperar(atendido!.situacao).toBe('ATENDIDA')
        esperar(atendido!.resposta).toBeNull()
        esperar(atendido!.respondidoEm).not.toBeNull()
        esperar(atendido!.dataHoraVisita).toMatch(new RegExp(`^${novaData}T14:30`))
      } finally {
        await apiPrimeiro.encerrar()
      }

      const apiSegundo = await ApiE2E.comoParticipante(segundo.participante.email, segundo.participante.senha)
      try {
        const pedidos = await apiSegundo.meusPedidos()
        const recusado = pedidos.find((p) => p.id === segundo.pedidoId)
        esperar(recusado, 'o segundo participante deve ver seu pedido em GET /api/me/pedidos').toBeDefined()
        esperar(recusado!.situacao).toBe('RECUSADA')
        esperar(recusado!.resposta).toBe(RESPOSTA_RECUSA)
        esperar(recusado!.respondidoEm).not.toBeNull()
        esperar(recusado!.dataHoraVisita).toMatch(new RegExp(`^${segundo.dataOriginal}T09:00`))
      } finally {
        await apiSegundo.encerrar()
      }
    })
  })

  test('data fora da janela exibe o erro no diálogo e mantém o pedido pendente', async ({
    page,
    paginaSolicitacoes,
  }) => {
    const { estudoId, pedido } = await prepararEstudoComUmPedido()
    const janelaPtBr = `${ptBr(pedido.janelaInicio)} a ${ptBr(pedido.janelaFim)}`
    const dataForaDaJanela = somarDias(pedido.janelaFim, 5)

    await paginaSolicitacoes.goto(estudoId)
    await paginaSolicitacoes.expectContagemNaAba(1)

    await paginaSolicitacoes.tentarAtenderForaDaJanela(pedido.participante.codigo, dataForaDaJanela, janelaPtBr)
    await paginaSolicitacoes.rolarParaOTopo()
    await capturar(page, 'rf19-erro-janela', { fullPage: false })

    await paginaSolicitacoes.cancelarDialogoAtender()
    await paginaSolicitacoes.expectContagemNaAba(1)
    await paginaSolicitacoes.expectSolicitacao(pedido.participante.codigo, { situacao: 'Pendente' })

    const apiParticipante = await ApiE2E.comoParticipante(pedido.participante.email, pedido.participante.senha)
    try {
      const pedidos = await apiParticipante.meusPedidos()
      const pendente = pedidos.find((p) => p.id === pedido.pedidoId)
      esperar(pendente).toBeDefined()
      esperar(pendente!.situacao).toBe('PENDENTE')
      esperar(pendente!.respondidoEm).toBeNull()
      esperar(pendente!.dataHoraVisita).toMatch(new RegExp(`^${pedido.dataOriginal}T09:00`))
    } finally {
      await apiParticipante.encerrar()
    }
  })
})

test.describe('pesquisador consulta solicitações em modo somente leitura (RF19)', { tag: '@regressao' }, () => {
  test.use(comoPerfil('PESQUISADOR'))

  test('abre a aba Solicitações, vê o pedido pendente e não vê botões de ação', async ({ paginaSolicitacoes }) => {
    const { estudoId, pedido } = await prepararEstudoComUmPedido()

    await paginaSolicitacoes.goto(estudoId)
    await paginaSolicitacoes.expectContagemNaAba(1)
    await paginaSolicitacoes.expectSolicitacao(pedido.participante.codigo, {
      nome: pedido.participante.nome,
      visita: VISITA,
      motivo: MOTIVO_ATENDER,
      situacao: 'Pendente',
    })
    await paginaSolicitacoes.expectSomenteLeitura()
  })
})
