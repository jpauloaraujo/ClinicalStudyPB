import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { historicoApi } from '../../../../api/historico'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import type { PaginaSolicitacoes, SolicitacaoResponse } from '../../../../api/tipos'
import { erroHttp, estudoBase, renderizarAba } from '../../../../test/ambiente'
import type { PerfilUsuario } from '../../../../types/usuario'
import { historicoBase } from '../acompanhamento/historicoFixture'
import { AbaSolicitacoes } from './AbaSolicitacoes'

vi.mock('../../../../api/solicitacoes', () => ({
  solicitacoesApi: {
    listar: vi.fn(),
    pendentes: vi.fn(),
    atender: vi.fn(),
    recusar: vi.fn(),
    efetivarRetirada: vi.fn(),
  },
}))
vi.mock('../../../../api/historico', () => ({ historicoApi: { buscar: vi.fn() } }))

const listar = vi.mocked(solicitacoesApi.listar)
const atender = vi.mocked(solicitacoesApi.atender)
const recusar = vi.mocked(solicitacoesApi.recusar)
const efetivarRetirada = vi.mocked(solicitacoesApi.efetivarRetirada)
const buscarHistorico = vi.mocked(historicoApi.buscar)

const estudoExecucao = { ...estudoBase, status: 'EXECUCAO' as const }

function solicitacaoReagendamento(extra: Partial<SolicitacaoResponse> = {}): SolicitacaoResponse {
  return {
    id: 'sol-1',
    tipo: 'REAGENDAMENTO',
    estudoId: estudoExecucao.id,
    participacaoId: 'part-1',
    participanteCodigo: 'CAND-002',
    participanteNome: 'Pessoa Sigma (Ficticia)',
    visitaAgendadaId: 'va-1',
    visitaNome: 'Retorno A',
    dataHoraVisita: '2026-12-08T10:00:00-03:00',
    dataHoraAtual: '2026-12-08T10:00:00-03:00',
    janelaInicio: '2026-12-01',
    janelaFim: '2026-12-15',
    motivo: 'Consulta no mesmo horário',
    dataPreferida: '2026-12-11',
    situacao: 'PENDENTE',
    resposta: null,
    respondidoPor: null,
    criadoEm: '2026-12-01T14:20:00-03:00',
    respondidoEm: null,
    ...extra,
  }
}

function solicitacaoRetirada(extra: Partial<SolicitacaoResponse> = {}): SolicitacaoResponse {
  return {
    id: 'sol-ret-1',
    tipo: 'RETIRADA',
    estudoId: estudoExecucao.id,
    participacaoId: 'part-2',
    participanteCodigo: 'CAND-004',
    participanteNome: 'Pessoa Upsilon (Ficticia)',
    visitaAgendadaId: null,
    visitaNome: null,
    dataHoraVisita: null,
    dataHoraAtual: null,
    janelaInicio: null,
    janelaFim: null,
    motivo: 'Mudança de cidade',
    dataPreferida: null,
    situacao: 'PENDENTE',
    resposta: null,
    respondidoPor: null,
    criadoEm: '2026-12-02T09:15:00-03:00',
    respondidoEm: null,
    ...extra,
  }
}

function pagina(conteudo: SolicitacaoResponse[], extra: Partial<PaginaSolicitacoes> = {}): PaginaSolicitacoes {
  return {
    conteudo,
    pagina: 0,
    tamanho: 20,
    totalElementos: conteudo.length,
    totalPaginas: conteudo.length ? 1 : 0,
    ...extra,
  }
}

function renderizar(perfil: PerfilUsuario = 'COORDENADOR', caminho = '/solicitacoes') {
  return renderizarAba(<AbaSolicitacoes />, {
    perfil,
    estudo: estudoExecucao,
    rota: '/solicitacoes',
    caminho,
  })
}

describe('AbaSolicitacoes (T132)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listar.mockResolvedValue(pagina([solicitacaoReagendamento(), solicitacaoRetirada()]))
  })

  it('lista solicitações pendentes por padrão com todas as colunas e trata retirada com visita nula', async () => {
    renderizar()

    const regiao = await screen.findByRole('region', { name: 'Solicitações do estudo' })
    expect(listar).toHaveBeenCalledWith(estudoExecucao.id, {
      tipo: undefined,
      situacao: 'PENDENTE',
      pagina: 0,
      tamanho: 20,
    })

    const linhaReagendamento = within(regiao).getByRole('row', { name: /CAND-002/ })
    expect(within(linhaReagendamento).getByText('Reagendamento')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByText('Retorno A')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByText('08/12/2026 10:00')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByText('Consulta no mesmo horário')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByText('11/12/2026')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByText('Pendente')).toBeInTheDocument()
    expect(within(linhaReagendamento).getByRole('button', { name: 'Atender' })).toBeInTheDocument()
    expect(within(linhaReagendamento).getByRole('button', { name: 'Recusar' })).toBeInTheDocument()

    // RQ-T132-10: retirada com campos de visita nulos não quebra e não exibe ações nesta task
    const linhaRetirada = within(regiao).getByRole('row', { name: /CAND-004/ })
    expect(within(linhaRetirada).getByText('Retirada')).toBeInTheDocument()
    expect(within(linhaRetirada).getByText('Mudança de cidade')).toBeInTheDocument()
    // T140: o pedido de retirada pendente só tem a ação Registrar retirada, nunca Recusar
    expect(within(linhaRetirada).getAllByRole('button').map((b) => b.textContent)).toEqual(['Registrar retirada'])
  })

  it('lê os filtros iniciais da URL e atualiza a consulta ao filtrar e limpar', async () => {
    renderizar('COORDENADOR', '/solicitacoes?tipo=REAGENDAMENTO&situacao=ATENDIDA')

    await screen.findByRole('row', { name: /CAND-002/ })
    expect(screen.getByLabelText('Tipo')).toHaveValue('REAGENDAMENTO')
    expect(screen.getByLabelText('Situação')).toHaveValue('ATENDIDA')
    expect(listar).toHaveBeenCalledWith(estudoExecucao.id, {
      tipo: 'REAGENDAMENTO',
      situacao: 'ATENDIDA',
      pagina: 0,
      tamanho: 20,
    })

    await userEvent.selectOptions(screen.getByLabelText('Situação'), '')
    expect(listar).toHaveBeenLastCalledWith(estudoExecucao.id, {
      tipo: 'REAGENDAMENTO',
      situacao: undefined,
      pagina: 0,
      tamanho: 20,
    })

    await userEvent.click(screen.getByRole('button', { name: 'Limpar filtros' }))
    expect(screen.getByLabelText('Tipo')).toHaveValue('')
    expect(screen.getByLabelText('Situação')).toHaveValue('PENDENTE')
    expect(listar).toHaveBeenLastCalledWith(estudoExecucao.id, {
      tipo: undefined,
      situacao: 'PENDENTE',
      pagina: 0,
      tamanho: 20,
    })
  })

  it('pagina com Próxima e Anterior', async () => {
    listar.mockResolvedValue(pagina([solicitacaoReagendamento()], { totalElementos: 25, totalPaginas: 2 }))
    renderizar()

    expect(await screen.findByText('Página 1 de 2 · 25 solicitações')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()

    listar.mockResolvedValue(pagina([solicitacaoRetirada()], { pagina: 1, totalElementos: 25, totalPaginas: 2 }))
    await userEvent.click(screen.getByRole('button', { name: 'Próxima' }))

    expect(await screen.findByText('Página 2 de 2 · 25 solicitações')).toBeInTheDocument()
    expect(listar).toHaveBeenLastCalledWith(estudoExecucao.id, expect.objectContaining({ pagina: 1, tamanho: 20 }))
    expect(screen.getByRole('button', { name: 'Próxima' })).toBeDisabled()
  })

  it('pesquisador consulta em modo somente leitura, sem botões de ação e com aviso explícito', async () => {
    renderizar('PESQUISADOR')

    await screen.findByRole('row', { name: /CAND-002/ })
    expect(screen.getByText('Seu perfil tem acesso apenas para consulta das solicitações.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Atender' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Recusar' })).not.toBeInTheDocument()
  })

  it('atende reagendamento com preferência dentro da janela, mostra status e recarrega lista e contagem', async () => {
    atender.mockResolvedValue(
      solicitacaoReagendamento({
        situacao: 'ATENDIDA',
        dataHoraAtual: '2026-12-11T10:00:00-03:00',
        dataHoraVisita: '2026-12-11T10:00:00-03:00',
      }),
    )
    const { atualizarPendentes } = renderizar()

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Atender' }))

    const dialogo = screen.getByRole('dialog', { name: 'Atender solicitação de reagendamento' })
    const campoData = within(dialogo).getByLabelText('Data')
    expect(campoData).toHaveFocus()
    expect(campoData).toHaveValue('2026-12-11')
    expect(within(dialogo).getByLabelText('Hora')).toHaveValue('10:00')
    expect(within(dialogo).getByText('Consulta no mesmo horário')).toBeInTheDocument()

    const chamadasAntes = listar.mock.calls.length
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar atendimento' }))

    expect(atender).toHaveBeenCalledWith('sol-1', { dataHora: '2026-12-11T10:00' })
    expect(await screen.findByRole('status')).toHaveTextContent('Solicitação de CAND-002 atendida.')
    expect(listar.mock.calls.length).toBeGreaterThan(chamadasAntes)
    expect(atualizarPendentes).toHaveBeenCalled()
  })

  it('no diálogo Atender, usa data atual quando preferência está fora da janela e exibe erro de janela no campo', async () => {
    listar.mockResolvedValue(
      pagina([solicitacaoReagendamento({ dataPreferida: '2026-12-25', janelaInicio: '2026-12-01', janelaFim: '2026-12-15' })]),
    )
    atender.mockRejectedValueOnce(erroHttp(409, 'Fora da janela', 'DATA_FORA_DA_JANELA'))
    renderizar()

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Atender' }))

    const dialogo = screen.getByRole('dialog', { name: 'Atender solicitação de reagendamento' })
    expect(within(dialogo).getByLabelText('Data')).toHaveValue('2026-12-08')

    await userEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar atendimento' }))
    expect(await within(dialogo).findByText(/A data está fora da janela válida desta visita/)).toBeInTheDocument()

    // Escape fecha o diálogo (RQ-T132-11)
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('recusa reagendamento com validação, confirmação, mensagem de status e recarga', async () => {
    recusar.mockResolvedValue(solicitacaoReagendamento({ situacao: 'RECUSADA', resposta: 'Sem agenda disponível nesta semana.' }))
    const { atualizarPendentes } = renderizar()

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Recusar' }))

    const dialogo = screen.getByRole('dialog', { name: 'Recusar solicitação' })
    const campoResposta = within(dialogo).getByLabelText('Resposta ao participante')
    expect(campoResposta).toHaveFocus()

    await userEvent.type(campoResposta, 'Não')
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Continuar' }))
    expect(within(dialogo).getByText(/ao menos 5 caracteres/)).toBeInTheDocument()

    await userEvent.clear(campoResposta)
    await userEvent.type(campoResposta, 'Sem agenda disponível nesta semana.')
    expect(within(dialogo).getByText(/35\/500/)).toBeInTheDocument()

    await userEvent.click(within(dialogo).getByRole('button', { name: 'Continuar' }))
    const confirmacao = screen.getByRole('dialog', { name: 'Confirmar recusa da solicitação' })
    expect(within(confirmacao).getByText('Sem agenda disponível nesta semana.')).toBeInTheDocument()

    const chamadasAntes = listar.mock.calls.length
    await userEvent.click(within(confirmacao).getByRole('button', { name: 'Confirmar recusa' }))

    expect(recusar).toHaveBeenCalledWith('sol-1', { resposta: 'Sem agenda disponível nesta semana.' })
    expect(await screen.findByRole('status')).toHaveTextContent('Solicitação de CAND-002 recusada.')
    expect(listar.mock.calls.length).toBeGreaterThan(chamadasAntes)
    expect(atualizarPendentes).toHaveBeenCalled()
  })

  it('quando a API devolve SOLICITACAO_JA_RESPONDIDA, exibe a mensagem e recarrega lista e contagem', async () => {
    atender.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const { atualizarPendentes } = renderizar()

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Atender' }))
    const chamadasAntes = listar.mock.calls.length
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar atendimento' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Esta solicitação já foi respondida')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(listar.mock.calls.length).toBeGreaterThan(chamadasAntes)
    expect(atualizarPendentes).toHaveBeenCalled()
  })

  it('trata carregamento, estado vazio e erro com botão Tentar de novo', async () => {
    listar.mockReturnValueOnce(new Promise(() => {}))
    renderizar()
    expect(await screen.findByText('Carregando solicitações…')).toBeInTheDocument()
  })

  it('mostra estado vazio e recupera de erro ao clicar em Tentar de novo', async () => {
    listar.mockRejectedValueOnce(erroHttp(500, 'Erro interno do servidor'))
    renderizar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno do servidor')
    listar.mockResolvedValueOnce(pagina([]))
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByText('Nenhuma solicitação pendente neste estudo.')).toBeInTheDocument()
  })

  it('T134: filtra por tipo, mostra estado vazio filtrado e desabilita Limpar filtros no padrão', async () => {
    renderizar()
    await screen.findByRole('row', { name: /CAND-002/ })

    expect(screen.getByRole('button', { name: 'Limpar filtros' })).toBeDisabled()

    listar.mockResolvedValueOnce(pagina([]))
    await userEvent.selectOptions(screen.getByLabelText('Tipo'), 'RETIRADA')

    expect(listar).toHaveBeenLastCalledWith(estudoExecucao.id, {
      tipo: 'RETIRADA',
      situacao: 'PENDENTE',
      pagina: 0,
      tamanho: 20,
    })
    expect(await screen.findByText('Nenhuma solicitação encontrada para os filtros selecionados.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Limpar filtros' })).toBeEnabled()
  })

  it('T134: exibe resposta e metadados em solicitações respondidas sem botões de ação mesmo para coordenador', async () => {
    listar.mockResolvedValue(
      pagina([
        solicitacaoReagendamento({
          situacao: 'RECUSADA',
          resposta: 'Sem agenda no período solicitado.',
          respondidoPor: 'Coordenador Demo',
          respondidoEm: '2026-12-02T11:30:00-03:00',
        }),
      ]),
    )
    renderizar('COORDENADOR', '/solicitacoes?situacao=RECUSADA')

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    expect(within(linha).getByText('Recusada')).toBeInTheDocument()
    expect(within(linha).getByText('Sem agenda no período solicitado.')).toBeInTheDocument()
    expect(within(linha).getByText('Coordenador Demo · 02/12/2026 11:30')).toBeInTheDocument()
    expect(within(linha).queryByRole('button')).not.toBeInTheDocument()
  })

  it('T134: SOLICITACAO_JA_RESPONDIDA na recusa exibe alerta e recarrega lista e contagem', async () => {
    recusar.mockRejectedValueOnce(erroHttp(409, 'Já respondida', 'SOLICITACAO_JA_RESPONDIDA'))
    const { atualizarPendentes } = renderizar()

    const linha = await screen.findByRole('row', { name: /CAND-002/ })
    await userEvent.click(within(linha).getByRole('button', { name: 'Recusar' }))
    await userEvent.type(screen.getByLabelText('Resposta ao participante'), 'Sem disponibilidade')
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))

    const chamadasAntes = listar.mock.calls.length
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar recusa' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Esta solicitação já foi respondida')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(listar.mock.calls.length).toBeGreaterThan(chamadasAntes)
    expect(atualizarPendentes).toHaveBeenCalled()
  })
  describe('pedido de retirada (T140)', () => {
    const retornoComReagendamento = {
      ...historicoBase.visitas[1],
      solicitacoes: [
        {
          id: 'r-1',
          tipo: 'REAGENDAMENTO' as const,
          situacao: 'PENDENTE' as const,
          motivo: 'Viagem',
          resposta: null,
          criadoEm: '2026-12-01T10:00:00-03:00',
          respondidoEm: null,
        },
      ],
    }

    beforeEach(() => {
      buscarHistorico.mockResolvedValue({
        ...historicoBase,
        visitas: [historicoBase.visitas[0], retornoComReagendamento, historicoBase.visitas[2]],
      })
    })

    it('abre o diálogo preenchido com o pedido, solicitante fixo e a contagem de reagendamentos a recusar', async () => {
      renderizar()

      const linha = await screen.findByRole('row', { name: /CAND-004/ })
      expect(within(linha).queryByRole('button', { name: 'Recusar' })).not.toBeInTheDocument()
      await userEvent.click(within(linha).getByRole('button', { name: 'Registrar retirada' }))

      expect(buscarHistorico).toHaveBeenCalledWith('part-2')
      const dialogo = await screen.findByRole('dialog', { name: 'Registrar retirada' })
      expect(within(dialogo).getByLabelText('Motivo da retirada')).toHaveValue('Mudança de cidade')
      expect(within(dialogo).getByLabelText('Quem solicitou')).toHaveValue('PARTICIPANTE')
      expect(within(dialogo).getByLabelText('Quem solicitou')).toBeDisabled()

      await userEvent.click(within(dialogo).getByRole('button', { name: 'Continuar' }))
      expect(screen.getByRole('dialog')).toHaveTextContent('1 pedido de reagendamento pendente será recusado')
    })

    it('efetiva pela operação 9, mostra o resultado e recarrega lista e contagem', async () => {
      efetivarRetirada.mockResolvedValue({
        id: 'ret-1',
        participacaoId: 'part-2',
        dataRetirada: '2026-12-03',
        motivo: 'Mudança de cidade',
        solicitante: 'PARTICIPANTE',
        registradoPor: 'Coordenador',
        registradoEm: '2026-12-03T10:00:00-03:00',
        visitasCanceladas: 2,
      })
      const { atualizarPendentes } = renderizar()

      const linha = await screen.findByRole('row', { name: /CAND-004/ })
      await userEvent.click(within(linha).getByRole('button', { name: 'Registrar retirada' }))
      const dialogo = await screen.findByRole('dialog', { name: 'Registrar retirada' })
      await userEvent.click(within(dialogo).getByRole('button', { name: 'Continuar' }))
      const chamadasAntes = listar.mock.calls.length
      await userEvent.click(screen.getByRole('button', { name: 'Confirmar retirada' }))

      expect(efetivarRetirada).toHaveBeenCalledWith('sol-ret-1', {
        motivo: 'Mudança de cidade',
        dataRetirada: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      })
      expect(await screen.findByRole('status')).toHaveTextContent(
        'Retirada de CAND-004 registrada. 2 visitas futuras agendadas foram canceladas.',
      )
      expect(listar.mock.calls.length).toBeGreaterThan(chamadasAntes)
      expect(atualizarPendentes).toHaveBeenCalled()
    })

    it('mostra erro e não abre o diálogo quando o histórico não carrega', async () => {
      buscarHistorico.mockRejectedValueOnce(erroHttp(500, 'Falha'))
      renderizar()

      const linha = await screen.findByRole('row', { name: /CAND-004/ })
      await userEvent.click(within(linha).getByRole('button', { name: 'Registrar retirada' }))

      expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os dados do participante')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })

    it('com o estudo encerrado a ação fica desabilitada com explicação', async () => {
      renderizarAba(<AbaSolicitacoes />, {
        perfil: 'COORDENADOR',
        estudo: { ...estudoExecucao, status: 'ENCERRADO' },
        rota: '/solicitacoes',
        caminho: '/solicitacoes',
      })

      const linha = await screen.findByRole('row', { name: /CAND-004/ })
      const botao = within(linha).getByRole('button', { name: 'Registrar retirada' })
      expect(botao).toBeDisabled()
      expect(botao).toHaveAttribute('title', expect.stringMatching(/encerrado/))
    })

    it('o pesquisador não tem ação sobre o pedido', async () => {
      renderizar('PESQUISADOR')

      await screen.findByRole('row', { name: /CAND-004/ })
      expect(screen.queryByRole('button', { name: 'Registrar retirada' })).not.toBeInTheDocument()
    })
  })
})
