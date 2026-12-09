import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { painelApi } from '../../../../api/painel'
import { erroHttp, estudoBase, renderizarAba } from '../../../../test/ambiente'
import type { PerfilUsuario } from '../../../../types/usuario'
import { PainelEstudo } from './PainelEstudo'
import { painelDemo, painelVazio } from './painelFixture'

vi.mock('../../../../api/painel', () => ({ painelApi: { doEstudo: vi.fn(), resumoDosEstudos: vi.fn() } }))

const doEstudo = vi.mocked(painelApi.doEstudo)
const HOJE = new Date(2026, 10, 30, 10, 0)
const base = `/estudos/${estudoBase.id}`

function renderizar(perfil: PerfilUsuario = 'COORDENADOR') {
  renderizarAba(<PainelEstudo estudoId={estudoBase.id} hoje={HOJE} dimensoesDoGrafico={{ largura: 600, altura: 240 }} />, {
    perfil,
  })
}

function cartao(rotulo: string) {
  return screen.getByRole('link', { name: new RegExp(`^${rotulo}: \\d+\\. Abrir a lista$`) })
}

describe('PainelEstudo (T146)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    doEstudo.mockResolvedValue(painelDemo)
  })

  it('RQ-T146-01: mostra os grupos e os números iguais aos da API', async () => {
    renderizar()

    expect(await screen.findByRole('heading', { name: 'Indicadores' })).toBeInTheDocument()
    expect(doEstudo).toHaveBeenCalledWith(estudoBase.id)
    for (const grupo of ['Recrutamento', 'Participantes', 'Visitas', 'Pedidos e confirmações']) {
      expect(screen.getByRole('region', { name: grupo })).toBeInTheDocument()
    }
    expect(cartao('Candidatos')).toHaveTextContent('5')
    expect(cartao('Incluído')).toHaveTextContent('5')
    expect(cartao('Ativos')).toHaveTextContent('4')
    expect(cartao('Retirados')).toHaveTextContent('1')
    expect(cartao('Realizadas')).toHaveTextContent('1')
    expect(cartao('Pendentes')).toHaveTextContent('5')
    expect(cartao('Atrasadas')).toHaveTextContent('1')
    expect(cartao('Não agendadas')).toHaveTextContent('5')
    expect(cartao('Canceladas')).toHaveTextContent('1')
    expect(cartao('Reagendamentos pendentes')).toHaveTextContent('2')
    expect(cartao('Retiradas pendentes')).toHaveTextContent('1')
    expect(cartao('Presenças confirmadas')).toHaveTextContent('0')
    expect(screen.getByText('Vagas restantes').closest('div')).toHaveTextContent('3')
    expect(screen.getByText(/Atualizado em 30\/11\/2026/)).toBeInTheDocument()
  })

  it('RQ-T154-01: o painel tem o botão "Gerar relatório", que abre o relatório do estudo sem aba nova', async () => {
    renderizar()

    const link = await screen.findByRole('link', { name: 'Gerar relatório' })
    expect(link).toHaveAttribute('href', `${base}/relatorio`)
    expect(link).not.toHaveAttribute('target')
  })

  it('RQ-T146-05: cada indicador abre a lista filtrada', async () => {
    renderizar()
    await screen.findByRole('heading', { name: 'Indicadores' })

    expect(cartao('Candidatos')).toHaveAttribute('href', `${base}/candidatos`)
    expect(cartao('Em avaliação')).toHaveAttribute('href', `${base}/candidatos?situacao=EM_AVALIACAO`)
    expect(cartao('Ativos')).toHaveAttribute('href', `${base}/participantes?situacao=ATIVO`)
    expect(cartao('Retirados')).toHaveAttribute('href', `${base}/participantes?situacao=RETIRADO`)
    expect(cartao('Não agendadas')).toHaveAttribute('href', `${base}/participantes?situacao=ATIVO`)
    expect(cartao('Pendentes')).toHaveAttribute('href', `${base}/agenda?atrasada=false`)
    expect(cartao('Atrasadas')).toHaveAttribute('href', `${base}/agenda?atrasada=true`)
    expect(cartao('Realizadas')).toHaveAttribute('href', `${base}/agenda?situacao=REALIZADA`)
    expect(cartao('Ausentes')).toHaveAttribute('href', `${base}/agenda?situacao=AUSENTE`)
    expect(cartao('Canceladas')).toHaveAttribute('href', `${base}/agenda?situacao=CANCELADA`)
    expect(cartao('Reagendamentos pendentes')).toHaveAttribute(
      'href', `${base}/solicitacoes?situacao=PENDENTE&tipo=REAGENDAMENTO`,
    )
    expect(cartao('Retiradas pendentes')).toHaveAttribute('href', `${base}/solicitacoes?situacao=PENDENTE&tipo=RETIRADA`)
    expect(cartao('Presenças confirmadas')).toHaveAttribute(
      'href', `${base}/agenda?confirmada=true&atrasada=false&ate=2026-12-07`,
    )
  })

  it('RQ-T146-06: para o pesquisador, os candidatos aparecem sem link; o resto continua com link', async () => {
    renderizar('PESQUISADOR')
    const recrutamento = await screen.findByRole('region', { name: 'Recrutamento' })

    expect(within(recrutamento).queryAllByRole('link')).toHaveLength(0)
    expect(within(recrutamento).getByText('Candidatos')).toBeInTheDocument()
    expect(cartao('Atrasadas')).toHaveAttribute('href', `${base}/agenda?atrasada=true`)
  })

  it('RQ-T146-02: barra de vagas com o texto e o progressbar com os valores', async () => {
    renderizar()

    const barra = await screen.findByRole('progressbar', { name: 'Vagas ocupadas' })
    expect(screen.getByText('5 de 8 vagas ocupadas')).toBeInTheDocument()
    expect(barra).toHaveAttribute('aria-valuemin', '0')
    expect(barra).toHaveAttribute('aria-valuemax', '8')
    expect(barra).toHaveAttribute('aria-valuenow', '5')
  })

  it('RQ-T146-03: funil de recrutamento com o número de cada etapa em texto', async () => {
    renderizar()

    const funil = await screen.findByRole('figure', { name: 'Funil de recrutamento' })
    const etapas = within(funil).getAllByRole('listitem').map((item) => item.textContent)
    expect(etapas).toEqual(['Cadastrados5', 'Avaliados5', 'Elegíveis5', 'Com consentimento5', 'Incluídos5'])
  })

  it('RQ-T146-04: gráfico das visitas com tabela equivalente (não depende de cor)', async () => {
    renderizar()

    const tabela = await screen.findByRole('table', { name: 'Visitas por situação' })
    const linhas = within(tabela).getAllByRole('row').slice(1).map((linha) => linha.textContent)
    expect(linhas).toEqual(['Realizadas1', 'Pendentes5', 'Atrasadas1', 'Não agendadas5', 'Ausentes0', 'Canceladas1'])
    expect(document.querySelector('.recharts-wrapper')).not.toBeNull()
  })

  it('RQ-T146-10: estudo sem dados mostra a mensagem, sem cartões nem gráfico vazio', async () => {
    doEstudo.mockResolvedValue(painelVazio)
    renderizar()

    expect(await screen.findByText(/ainda não tem candidatos nem participantes/)).toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Visitas por situação' })).not.toBeInTheDocument()
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
  })

  it('RQ-T146-10: participantes sem nenhuma visita prevista ou agendada não mostram gráfico vazio', async () => {
    doEstudo.mockResolvedValue({ ...painelVazio, candidatos: { ...painelVazio.candidatos, total: 1, incluido: 1 },
      participantes: { ativos: 1, retirados: 0, limite: 8, vagasRestantes: 7 } })
    renderizar()

    expect(await screen.findByText('Nenhuma visita prevista ou agendada para os participantes ainda.')).toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Visitas por situação' })).not.toBeInTheDocument()
  })

  it('RQ-T146-10: indica o carregamento e, no erro, permite tentar de novo', async () => {
    doEstudo.mockRejectedValueOnce(erroHttp(500, 'Falha no servidor'))
    renderizar()

    expect(screen.getByText('Carregando indicadores…')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os indicadores.')
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('heading', { name: 'Indicadores' })).toBeInTheDocument()
    expect(doEstudo).toHaveBeenCalledTimes(2)
  })

  it('Atualizar busca os indicadores de novo', async () => {
    renderizar()
    await userEvent.click(await screen.findByRole('button', { name: 'Atualizar' }))

    expect(doEstudo).toHaveBeenCalledTimes(2)
  })
})
