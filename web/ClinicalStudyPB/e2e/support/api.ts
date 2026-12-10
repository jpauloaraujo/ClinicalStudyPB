import fs from 'node:fs/promises'
import { expect, request, type APIRequestContext } from '@playwright/test'
import { urlApi, type PerfilE2E } from './env'
import { caminhoSessao, CHAVE_TOKEN } from './sessao'
import { sufixoUnico } from './unico'

// Helpers que PREPARAM estado pela API usando a sessão de cada perfil salva no setup (T65). Servem para montar
// o cenário de um teste (por exemplo, um estudo já em recrutamento), nunca para substituir o passo que o teste
// quer provar pela interface.

type Corpo = Record<string, unknown>

let sequenciaContaParticipante = 0

/** Fuso do centro (app.fuso-horario do backend). O runner do CI usa UTC: "hoje" nunca vem do relógio local. */
export const FUSO_DO_CENTRO = 'America/Recife'

/**
 * aaaa-mm-dd daqui a `dias` dias no fuso do centro (T149, ajuste 17). Entre 21h e meia-noite de Recife o dia em UTC
 * já é o seguinte, e uma data calculada no relógio do runner cairia um dia adiante da do servidor.
 */
export function hojeNoFusoDoCentro(dias = 0): string {
  const [ano, mes, dia] = new Intl.DateTimeFormat('en-CA', { timeZone: FUSO_DO_CENTRO })
    .format(new Date())
    .split('-')
    .map(Number)
  return new Date(Date.UTC(ano, mes - 1, dia + dias)).toISOString().slice(0, 10)
}

export type ContaParticipanteE2E = {
  participacaoId: string
  codigo: string
  nome: string
  usuarioId: string
  email: string
  senha: string
}

export type MinhaSolicitacaoApi = {
  id: string
  tipo: 'REAGENDAMENTO' | 'RETIRADA'
  estudoId: string
  estudoTitulo: string
  visitaAgendadaId: string | null
  visitaNome: string | null
  dataHoraVisita: string | null
  motivo: string | null
  dataPreferida: string | null
  situacao: 'PENDENTE' | 'ATENDIDA' | 'RECUSADA'
  resposta: string | null
  criadoEm: string
  respondidoEm: string | null
}

async function lerToken(perfil: PerfilE2E): Promise<string> {
  const estado = JSON.parse(await fs.readFile(caminhoSessao(perfil), 'utf-8')) as {
    origins: { localStorage: { name: string; value: string }[] }[]
  }
  const token = estado.origins.flatMap((o) => o.localStorage).find((i) => i.name === CHAVE_TOKEN)?.value
  if (!token) {
    throw new Error(`Sessão salva de ${perfil} sem token; rode o projeto "setup" (npm run test:e2e).`)
  }
  return token
}

export class ApiE2E {
  private readonly contexto: APIRequestContext
  readonly usuarioId: string

  private constructor(contexto: APIRequestContext, usuarioId: string) {
    this.contexto = contexto
    this.usuarioId = usuarioId
  }

  static async como(perfil: PerfilE2E): Promise<ApiE2E> {
    const contexto = await request.newContext({
      baseURL: urlApi(),
      extraHTTPHeaders: { Authorization: `Bearer ${await lerToken(perfil)}` },
    })
    const eu = await contexto.get('/api/auth/me')
    expect(eu.ok(), `não foi possível identificar o usuário ${perfil} (HTTP ${eu.status()})`).toBeTruthy()
    return new ApiE2E(contexto, ((await eu.json()) as { id: string }).id)
  }

  /**
   * Autentica uma conta de participante pela API (T135, RQ-T135-03): o participante usa o app mobile e nunca
   * entra na web, então a suíte E2E web interage como participante somente pela API.
   */
  static async comoParticipante(email: string, senha: string): Promise<ApiE2E> {
    const anonimo = await request.newContext({ baseURL: urlApi() })
    let token: string
    try {
      const login = await anonimo.post('/api/auth/login', { data: { email, senha } })
      expect(login.ok(), `login por API do participante ${email} falhou (HTTP ${login.status()})`).toBeTruthy()
      token = ((await login.json()) as { token: string }).token
    } finally {
      await anonimo.dispose()
    }

    const contexto = await request.newContext({
      baseURL: urlApi(),
      extraHTTPHeaders: { Authorization: `Bearer ${token}` },
    })
    const eu = await contexto.get('/api/auth/me')
    expect(eu.ok(), `não foi possível identificar o participante ${email} (HTTP ${eu.status()})`).toBeTruthy()
    return new ApiE2E(contexto, ((await eu.json()) as { id: string }).id)
  }

  async encerrar() {
    await this.contexto.dispose()
  }

  async statusDaCriacaoDeCandidato(estudoId: string): Promise<number> {
    const resposta = await this.contexto.post(`/api/estudos/${estudoId}/candidatos`, {
      data: { nomeFicticio: 'Candidato E2E sem permissão', dataNascimento: '1990-04-12' },
    })
    return resposta.status()
  }

  private async chamar(metodo: 'post' | 'put' | 'get', url: string, dados?: Corpo, esperado = [200, 201]) {
    const resposta =
      metodo === 'post'
        ? await this.contexto.post(url, { data: dados })
        : metodo === 'put'
          ? await this.contexto.put(url, { data: dados })
          : await this.contexto.get(url)
    expect(esperado, `${metodo.toUpperCase()} ${url} respondeu HTTP ${resposta.status()}: ${await resposta.text()}`)
      .toContain(resposta.status())
    return resposta
  }

  async criarEstudo(titulo: string, limite = 5): Promise<string> {
    const resposta = await this.chamar('post', '/api/estudos', {
      titulo,
      objetivo: 'Objetivo fictício criado pelo teste E2E.',
      responsavelId: this.usuarioId,
      limiteParticipantes: limite,
      status: 'PLANEJAMENTO',
    })
    return ((await resposta.json()) as { id: string }).id
  }

  async criarCriterio(estudoId: string, tipo: 'INCLUSAO' | 'EXCLUSAO', titulo: string, descricao: string) {
    const resposta = await this.chamar('post', `/api/estudos/${estudoId}/criterios`, { tipo, titulo, descricao })
    return ((await resposta.json()) as { id: string }).id
  }

  async criarVisita(estudoId: string, nome: string, diaPrevisto: number, tolerancia = 0) {
    const resposta = await this.chamar('post', `/api/estudos/${estudoId}/visitas`, { nome, diaPrevisto, tolerancia })
    return ((await resposta.json()) as { id: string }).id
  }

  async avancar(estudoId: string, destino: 'RECRUTAMENTO' | 'EXECUCAO' | 'ENCERRADO') {
    await this.chamar('post', `/api/estudos/${estudoId}/transicoes`, { destino })
  }

  /** Estudo com um critério de inclusão, um de exclusão e uma visita, já em recrutamento. */
  async estudoEmRecrutamento(titulo: string, limite = 5): Promise<string> {
    const estudoId = await this.criarEstudo(titulo, limite)
    await this.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await this.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    await this.criarVisita(estudoId, 'Triagem', 0)
    await this.avancar(estudoId, 'RECRUTAMENTO')
    return estudoId
  }

  async cadastrarCandidato(estudoId: string, nomeFicticio: string): Promise<string> {
    const resposta = await this.chamar('post', `/api/estudos/${estudoId}/candidatos`, {
      nomeFicticio,
      dataNascimento: '1990-04-12',
    })
    return ((await resposta.json()) as { id: string }).id
  }

  /** Avalia o candidato como elegível (inclusões "se aplica", exclusões "não se aplica") ou como não elegível. */
  async avaliar(estudoId: string, candidatoId: string, elegivel = true) {
    const criterios = (await (await this.chamar('get', `/api/estudos/${estudoId}/criterios`)).json()) as {
      id: string
      tipo: string
    }[]
    const respostas = criterios.map((c) => ({
      criterioId: c.id,
      aplica: elegivel ? c.tipo === 'INCLUSAO' : c.tipo === 'EXCLUSAO',
    }))
    await this.chamar('post', `/api/candidatos/${candidatoId}/avaliacoes`, { respostas })
  }

  async consentir(candidatoId: string) {
    await this.chamar('post', `/api/candidatos/${candidatoId}/consentimento`, {})
  }

  async incluir(estudoId: string, candidatoId: string) {
    await this.chamar('post', `/api/estudos/${estudoId}/participantes`, { candidatoId })
  }

  /** (Como coordenador) candidato pronto para ser incluído: cadastrado, elegível e com consentimento. */
  async candidatoPronto(estudoId: string, nomeFicticio: string): Promise<string> {
    const id = await this.cadastrarCandidato(estudoId, nomeFicticio)
    await this.avaliar(estudoId, id, true)
    await this.consentir(id)
    return id
  }

  async criarAtividade(visitaId: string, nome: string, categoria = 'AVALIACAO_CLINICA'): Promise<string> {
    const resposta = await this.chamar('post', `/api/visitas/${visitaId}/acoes`, { nome, categoria })
    return ((await resposta.json()) as { id: string }).id
  }

  /**
   * (Como pesquisador) estudo já em recrutamento para o fluxo de acompanhamento (T99): um critério de inclusão, um de
   * exclusão e UMA visita prevista (dia 0, tolerância 0, então a janela é o dia da inclusão) com uma atividade de avaliação.
   */
  async estudoParaAcompanhamento(titulo: string, limite = 5) {
    const estudoId = await this.criarEstudo(titulo, limite)
    await this.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await this.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    const visitaId = await this.criarVisita(estudoId, 'Triagem', 0)
    const acaoId = await this.criarAtividade(visitaId, 'Pressão arterial')
    await this.avancar(estudoId, 'RECRUTAMENTO')
    return { estudoId, visitaId, acaoId }
  }

  /**
   * Estudo em recrutamento para o agendamento (T79): critérios, a triagem (dia 0, tolerância 0) e o retorno (dia 5,
   * tolerância 2). Para um participante incluído hoje, a janela do retorno vai de hoje + 3 a hoje + 7.
   */
  async estudoParaAgendamento(titulo: string, limite = 5) {
    const estudoId = await this.criarEstudo(titulo, limite)
    await this.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await this.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    const triagemId = await this.criarVisita(estudoId, 'Triagem', 0)
    const retornoId = await this.criarVisita(estudoId, 'Retorno', 5, 2)
    await this.avancar(estudoId, 'RECRUTAMENTO')
    return { estudoId, triagemId, retornoId }
  }

  /** (Como coordenador) candidato pronto e incluído no estudo; devolve o id da participação e o código do candidato. */
  async participanteIncluido(estudoId: string, nomeFicticio: string) {
    const candidatoId = await this.candidatoPronto(estudoId, nomeFicticio)
    await this.incluir(estudoId, candidatoId)
    const lista = (await (await this.chamar('get', `/api/estudos/${estudoId}/participantes`)).json()) as {
      id: string
      candidatoId: string
      codigo: string
    }[]
    const participacao = lista.find((p) => p.candidatoId === candidatoId)
    expect(participacao, 'a participação recém-criada deve aparecer na lista do estudo').toBeDefined()
    return { participacaoId: participacao!.id, codigo: participacao!.codigo }
  }

  /** (Como coordenador) agenda a visita prevista; devolve o id da visita agendada. */
  async agendar(participacaoId: string, visitaPlanejadaId: string, dataHora: string): Promise<string> {
    const resposta = await this.chamar('post', `/api/participacoes/${participacaoId}/visitas-agendadas`, {
      visitaPlanejadaId,
      dataHora,
    })
    return ((await resposta.json()) as { id: string }).id
  }

  /** (Como coordenador) registra o desfecho da visita agendada. */
  async registrarDesfecho(visitaAgendadaId: string, corpo: Corpo) {
    await this.chamar('post', `/api/visitas-agendadas/${visitaAgendadaId}/desfecho`, corpo)
  }

  /** (Como pesquisador) registra o resultado de uma atividade de avaliação de uma visita realizada. */
  async registrarResultado(visitaAgendadaId: string, acaoId: string, valor: string, unidade?: string) {
    await this.chamar('put', `/api/visitas-agendadas/${visitaAgendadaId}/resultados/${acaoId}`, { valor, unidade })
  }

  /** Consulta os resultados de uma visita agendada (RF14), para conferir pela API o que foi ou não gravado. */
  async resultados(visitaAgendadaId: string) {
    const resposta = await this.chamar('get', `/api/visitas-agendadas/${visitaAgendadaId}/resultados`)
    return (await resposta.json()) as {
      total: number
      registrados: number
      pendentes: number
      atividades: { acaoId: string; nome: string; resultado: { valor: string; unidade: string | null } | null }[]
    }
  }

  /**
   * (Como pesquisador) estudo em recrutamento para os cenários de resultados (T93, RF14): Triagem (dia 0, tolerância
   * 0, então a janela é o dia da inclusão) com duas atividades de avaliação e uma coleta de sangue, que é de outra
   * categoria e por isso não deve aparecer na aba Avaliações.
   */
  async estudoParaResultados(titulo: string, limite = 5) {
    const estudoId = await this.criarEstudo(titulo, limite)
    await this.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await this.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    const triagemId = await this.criarVisita(estudoId, 'Triagem', 0)
    const pressaoId = await this.criarAtividade(triagemId, 'Pressão arterial')
    const dorId = await this.criarAtividade(triagemId, 'Escala de dor')
    await this.criarAtividade(triagemId, 'Coleta de sangue', 'EXAME_LABORATORIAL')
    await this.avancar(estudoId, 'RECRUTAMENTO')
    return { estudoId, triagemId, pressaoId, dorId }
  }

  /**
   * (Como coordenador) agenda a visita prevista na data sugerida pelo servidor (para a Triagem do dia 0, o dia da
   * inclusão, ou seja, hoje no fuso do servidor) e registra que foi realizada; devolve o id da visita agendada.
   */
  async visitaRealizada(participacaoId: string, visitaPlanejadaId: string): Promise<string> {
    const visitas = await this.visitasDoParticipante(participacaoId)
    const prevista = visitas.find((v) => v.visitaPlanejadaId === visitaPlanejadaId)
    expect(prevista, `visita prevista ${visitaPlanejadaId} deve aparecer na agenda do participante`).toBeDefined()
    const visitaAgendadaId = await this.agendar(participacaoId, visitaPlanejadaId, `${prevista!.dataSugerida}T09:00`)
    await this.registrarDesfecho(visitaAgendadaId, { tipo: 'REALIZADA' })
    return visitaAgendadaId
  }

  /**
   * (Como pesquisador) estudo em recrutamento preparado para os cenários de retirada (T107): Triagem (dia 0, com
   * atividade de avaliação), duas visitas futuras (Retorno 15 e Retorno 30) e uma visita adicional (Retorno 60).
   */
  async estudoParaRetirada(titulo: string, limite = 2) {
    const estudoId = await this.criarEstudo(titulo, limite)
    await this.criarCriterio(estudoId, 'INCLUSAO', 'Idade adulta', 'Candidato com 18 anos ou mais')
    await this.criarCriterio(estudoId, 'EXCLUSAO', 'Gestante', 'Candidata em gestação confirmada')
    const triagemId = await this.criarVisita(estudoId, 'Triagem', 0, 0)
    const acaoId = await this.criarAtividade(triagemId, 'Pressão arterial')
    const retorno15Id = await this.criarVisita(estudoId, 'Retorno 15', 15, 3)
    const retorno30Id = await this.criarVisita(estudoId, 'Retorno 30', 30, 5)
    const retorno60Id = await this.criarVisita(estudoId, 'Retorno 60', 60, 5)
    await this.avancar(estudoId, 'RECRUTAMENTO')
    return { estudoId, triagemId, retorno15Id, retorno30Id, retorno60Id, acaoId }
  }

  /** Consulta as visitas previstas do participante com as datas sugeridas calculadas pelo servidor. */
  async visitasDoParticipante(participacaoId: string) {
    const resposta = await this.chamar('get', `/api/participacoes/${participacaoId}/visitas`)
    return (await resposta.json()) as {
      visitaPlanejadaId: string
      nome: string
      dataSugerida: string
      janelaInicio: string
      janelaFim: string
      agendamento: { id: string; situacao: string } | null
    }[]
  }

  /** (Como administrador) cria uma conta fictícia de perfil PARTICIPANTE. */
  async criarUsuarioParticipante(nome: string, email: string, senha: string): Promise<string> {
    const resposta = await this.chamar('post', '/api/usuarios', {
      nome,
      email,
      senha,
      perfil: 'PARTICIPANTE',
    })
    return ((await resposta.json()) as { id: string }).id
  }

  /** (Como coordenador) vincula uma conta de perfil PARTICIPANTE à participação do estudo (RF17). */
  async vincularConta(participacaoId: string, usuarioId: string) {
    await this.chamar('put', `/api/participacoes/${participacaoId}/conta`, { usuarioId })
  }

  /**
   * (Como coordenador) inclui um participante no estudo e vincula a ele uma nova conta fictícia de perfil
   * PARTICIPANTE criada pelo administrador (RQ-T135-03).
   */
  async participanteComConta(
    estudoId: string,
    nomeFicticio: string,
    adminExterno?: ApiE2E,
  ): Promise<ContaParticipanteE2E> {
    const admin = adminExterno ?? (await ApiE2E.como('ADMINISTRADOR'))
    try {
      sequenciaContaParticipante += 1
      const email = `e2e.participante.${sufixoUnico()}.${sequenciaContaParticipante}@clinicalstudy.test`
      const senha = `senha-e2e-${sufixoUnico()}`
      const usuarioId = await admin.criarUsuarioParticipante(nomeFicticio, email, senha)
      const { participacaoId, codigo } = await this.participanteIncluido(estudoId, nomeFicticio)
      await this.vincularConta(participacaoId, usuarioId)
      return { participacaoId, codigo, nome: nomeFicticio, usuarioId, email, senha }
    } finally {
      if (!adminExterno) {
        await admin.encerrar()
      }
    }
  }

  /** (Como participante) solicita o reagendamento de uma visita agendada (RF19). */
  async pedirReagendamento(
    visitaAgendadaId: string,
    dados: { motivo: string; dataPreferida?: string },
  ): Promise<MinhaSolicitacaoApi> {
    const corpo: Corpo = dados.dataPreferida
      ? { motivo: dados.motivo, dataPreferida: dados.dataPreferida }
      : { motivo: dados.motivo }
    const resposta = await this.chamar('post', `/api/me/visitas/${visitaAgendadaId}/pedidos-reagendamento`, corpo)
    return (await resposta.json()) as MinhaSolicitacaoApi
  }

  /** (Como participante) consulta os próprios pedidos com a situação e a resposta do coordenador (RF19). */
  async meusPedidos(): Promise<MinhaSolicitacaoApi[]> {
    const resposta = await this.chamar('get', '/api/me/pedidos')
    return (await resposta.json()) as MinhaSolicitacaoApi[]
  }

  /** (Como participante) pede a retirada voluntária do estudo, ciente dos efeitos (RF20, T137). */
  async pedirRetirada(estudoId: string, motivo?: string): Promise<MinhaSolicitacaoApi> {
    const corpo: Corpo = motivo ? { cienteDosEfeitos: true, motivo } : { cienteDosEfeitos: true }
    const resposta = await this.chamar('post', `/api/me/estudos/${estudoId}/pedido-retirada`, corpo)
    return (await resposta.json()) as MinhaSolicitacaoApi
  }

  /** (Como participante) detalhe do próprio estudo: situação da participação e pedido de retirada pendente (RF20). */
  async meuEstudo(estudoId: string) {
    const resposta = await this.chamar('get', `/api/me/estudos/${estudoId}`)
    return (await resposta.json()) as {
      estudoId: string
      situacaoParticipacao: 'ATIVO' | 'RETIRADO'
      podeSolicitarRetirada: boolean
      pedidoRetiradaPendente: { id: string; criadoEm: string } | null
    }
  }

  /** (Como coordenador) registra a retirada do participante (RF16). */
  async retirar(
    participacaoId: string,
    dados: {
      motivo: string
      solicitante: 'PARTICIPANTE' | 'PESQUISADOR' | 'COORDENACAO'
      dataRetirada: string
    },
  ) {
    const resposta = await this.chamar('post', `/api/participacoes/${participacaoId}/retirada`, dados)
    return (await resposta.json()) as {
      id: string
      participacaoId: string
      motivo: string
      solicitante: string
      dataRetirada: string
      visitasCanceladas: number
    }
  }

  /**
   * (Como coordenador) cria uma visita atrasada pela própria API (T149, ajuste 17): agenda a visita prevista para hoje
   * às 00:00 no fuso do centro. O servidor só recusa datas anteriores a hoje, então o agendamento é aceito e já nasce
   * com data e hora passadas. A visita prevista precisa ter a janela no dia da inclusão (dia 0, tolerância 0).
   */
  async visitaAtrasada(participacaoId: string, visitaPlanejadaId: string): Promise<string> {
    return this.agendar(participacaoId, visitaPlanejadaId, `${hojeNoFusoDoCentro()}T00:00`)
  }

  /** (Pesquisador ou coordenador) indicadores do estudo, para o teste comparar a tela com a API (RF21). */
  async painel(estudoId: string) {
    const resposta = await this.chamar('get', `/api/estudos/${estudoId}/painel`)
    return (await resposta.json()) as {
      candidatos: Record<string, number>
      participantes: { ativos: number; retirados: number; limite: number; vagasRestantes: number }
      visitas: Record<string, number>
      pedidos: { reagendamentoPendentes: number; retiradaPendentes: number }
    }
  }

  /** (Pesquisador ou coordenador) relatório do estudo, para o teste comparar a tela com a API (RF22). */
  async relatorio(estudoId: string, periodo?: { de?: string; ate?: string }) {
    const consulta = new URLSearchParams()
    if (periodo?.de) consulta.set('de', periodo.de)
    if (periodo?.ate) consulta.set('ate', periodo.ate)
    const sufixo = consulta.size > 0 ? `?${consulta}` : ''
    const resposta = await this.chamar('get', `/api/estudos/${estudoId}/relatorio${sufixo}`)
    return (await resposta.json()) as {
      cabecalho: { titulo: string; geradoPor: string; periodoDe: string | null; periodoAte: string | null }
      recrutamento: {
        cadastrados: number
        avaliados: number
        elegiveis: number
        comConsentimento: number
        incluidos: number
      }
      acompanhamento: { totais: Record<string, number>; taxaComparecimento: number | null }
    }
  }

  /** Consulta o status HTTP de GET /api/participacoes/{id}/retirada (útil para provar 404 quando não foi gravada). */
  async statusDaRetirada(participacaoId: string): Promise<number> {
    const resposta = await this.contexto.get(`/api/participacoes/${participacaoId}/retirada`)
    return resposta.status()
  }
}
