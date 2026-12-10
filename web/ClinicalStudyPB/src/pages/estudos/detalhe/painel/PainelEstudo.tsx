import { lazy, Suspense, useCallback } from 'react'
import { Link } from 'react-router'
import { painelApi } from '../../../../api/painel'
import { rotulosSituacao, situacoesCandidato } from '../../../../api/tipos'
import { useUsuarioLogado } from '../../../../contexts/sessao'
import { useCarregamento } from '../../../../hooks/useCarregamento'
import { formatarDataHora } from '../../../../utils/datas'
import { BarraVagas } from './BarraVagas'
import { CartaoIndicador } from './CartaoIndicador'
import { FunilRecrutamento } from './FunilRecrutamento'
import { rotasDoPainel } from './indicadores'
import '../acompanhamento/acompanhamento.css'
import './painel.css'

// O Recharts é carregado só quando o gráfico aparece, para não pesar no pacote inicial da web
const GraficoVisitas = lazy(() => import('./GraficoVisitas').then((modulo) => ({ default: modulo.GraficoVisitas })))

type Props = {
  estudoId: string
  // Para os testes: dimensão fixa do gráfico (o jsdom não mede o ResponsiveContainer) e a data de "hoje"
  dimensoesDoGrafico?: { largura: number; altura: number }
  hoje?: Date
}

// Painel de indicadores do estudo (RF21, T146), na aba Resumo. Os números vêm prontos da API (operação 10) e cada
// um abre a lista filtrada correspondente. Os candidatos aparecem sem link para o pesquisador, que não acessa a aba
// Candidatos.
export function PainelEstudo({ estudoId, dimensoesDoGrafico, hoje }: Props) {
  const usuario = useUsuarioLogado()
  const veCandidatos = usuario.perfil === 'COORDENADOR'
  const carregar = useCallback(() => painelApi.doEstudo(estudoId), [estudoId])
  const { dados: painel, erro, carregando, recarregar } = useCarregamento(carregar)

  if (carregando) {
    return <p className="carregando">Carregando indicadores…</p>
  }
  if (erro || !painel) {
    return (
      <div className="pilha">
        <p className="alerta alerta--erro" role="alert">
          Não foi possível carregar os indicadores. {erro}
        </p>
        <div>
          <button type="button" className="botao botao--secundario botao--pequeno" onClick={recarregar}>
            Tentar de novo
          </button>
        </div>
      </div>
    )
  }

  const rotas = rotasDoPainel(estudoId, hoje ?? new Date())
  const { candidatos, participantes, visitas, pedidos } = painel
  const incluidos = participantes.ativos + participantes.retirados
  const semDados = candidatos.total === 0 && incluidos === 0
  const totalDeVisitas =
    visitas.realizadas + visitas.pendentes + visitas.atrasadas + visitas.naoAgendadas + visitas.ausentes + visitas.canceladas

  return (
    <section className="painel" aria-labelledby="titulo-painel">
      <div className="barra-titulo">
        <h3 id="titulo-painel">Indicadores</h3>
        <Link to={`/estudos/${estudoId}/relatorio`} className="botao botao--secundario botao--pequeno">
          Gerar relatório
        </Link>
        <span className="texto-suave painel__atualizado">
          Atualizado em {formatarDataHora(painel.geradoEm)}{' '}
          <button type="button" className="botao botao--secundario botao--pequeno" onClick={recarregar}>
            Atualizar
          </button>
        </span>
      </div>

      {semDados ? (
        <p className="texto-suave">
          Este estudo ainda não tem candidatos nem participantes. Os indicadores aparecem aqui assim que o recrutamento
          começar.
        </p>
      ) : (
        <>
          <section className="painel__grupo" aria-labelledby="painel-recrutamento">
            <h4 id="painel-recrutamento">Recrutamento</h4>
            <ul className="painel__cartoes">
              <CartaoIndicador rotulo="Candidatos" valor={candidatos.total} para={veCandidatos ? rotas.candidatos : undefined} />
              {situacoesCandidato.map((situacao) => (
                <CartaoIndicador
                  key={situacao}
                  rotulo={rotulosSituacao[situacao]}
                  valor={candidatos[campoDaSituacao[situacao]]}
                  para={veCandidatos ? rotas.candidatosNaSituacao(situacao) : undefined}
                />
              ))}
            </ul>
            <FunilRecrutamento candidatos={candidatos} />
          </section>

          <section className="painel__grupo" aria-labelledby="painel-participantes">
            <h4 id="painel-participantes">Participantes</h4>
            <ul className="painel__cartoes">
              <CartaoIndicador rotulo="Ativos" valor={participantes.ativos} para={rotas.ativos} />
              <CartaoIndicador rotulo="Retirados" valor={participantes.retirados} para={rotas.retirados} />
              <CartaoIndicador rotulo="Vagas restantes" valor={participantes.vagasRestantes} />
            </ul>
            <BarraVagas ocupadas={incluidos} limite={participantes.limite} />
          </section>

          <section className="painel__grupo" aria-labelledby="painel-visitas">
            <h4 id="painel-visitas">Visitas</h4>
            <ul className="painel__cartoes">
              <CartaoIndicador rotulo="Realizadas" valor={visitas.realizadas} para={rotas.realizadas} />
              <CartaoIndicador rotulo="Pendentes" valor={visitas.pendentes} para={rotas.pendentes} detalhe="agendadas, a partir de agora" />
              <CartaoIndicador rotulo="Atrasadas" valor={visitas.atrasadas} para={rotas.atrasadas} detalhe="horário passou sem desfecho" destaque="alerta" />
              <CartaoIndicador rotulo="Não agendadas" valor={visitas.naoAgendadas} para={rotas.naoAgendadas} detalhe="de participantes ativos" />
              <CartaoIndicador rotulo="Ausentes" valor={visitas.ausentes} para={rotas.ausentes} />
              <CartaoIndicador rotulo="Canceladas" valor={visitas.canceladas} para={rotas.canceladas} />
            </ul>
            {totalDeVisitas > 0 ? (
              <Suspense fallback={<p className="carregando">Carregando gráfico…</p>}>
                <GraficoVisitas visitas={visitas} dimensoes={dimensoesDoGrafico} />
              </Suspense>
            ) : (
              <p className="texto-suave">Nenhuma visita prevista ou agendada para os participantes ainda.</p>
            )}
          </section>

          <section className="painel__grupo" aria-labelledby="painel-pedidos">
            <h4 id="painel-pedidos">Pedidos e confirmações</h4>
            <ul className="painel__cartoes">
              <CartaoIndicador
                rotulo="Reagendamentos pendentes"
                valor={pedidos.reagendamentoPendentes}
                para={rotas.reagendamentos}
                destaque="alerta"
              />
              <CartaoIndicador
                rotulo="Retiradas pendentes"
                valor={pedidos.retiradaPendentes}
                para={rotas.retiradas}
                destaque="alerta"
              />
              <CartaoIndicador
                rotulo="Presenças confirmadas"
                valor={visitas.presencasConfirmadasProximos7Dias}
                para={rotas.confirmacoes}
                detalhe="nos próximos 7 dias"
              />
            </ul>
          </section>
        </>
      )}
    </section>
  )
}

// Campo do bloco de candidatos para cada situação
const campoDaSituacao = {
  CADASTRADO: 'cadastrado',
  EM_AVALIACAO: 'emAvaliacao',
  ELEGIVEL: 'elegivel',
  NAO_ELEGIVEL: 'naoElegivel',
  CONSENTIDO: 'consentido',
  INCLUIDO: 'incluido',
} as const
