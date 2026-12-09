import { useCallback, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { relatorioApi, salvarArquivo, type PeriodoDoRelatorio, type TipoDeCsv } from '../../../../api/relatorio'
import type { RelatorioEstudoResponse } from '../../../../api/tipos'
import { Campo } from '../../../../components/ui/Campo'
import { useCarregamento } from '../../../../hooks/useCarregamento'
import { extrairErro } from '../../../../services/erros'
import { rotulosStatus } from '../../../../types/estudo'
import { formatarData, formatarDataHora } from '../../../../utils/datas'
import './relatorio.css'

const ROTULO_DO_SOLICITANTE = { PARTICIPANTE: 'Participante', PESQUISADOR: 'Pesquisador', COORDENACAO: 'Coordenação' } as const
const ROTULO_DO_TIPO = { INCLUSAO: 'Inclusão', EXCLUSAO: 'Exclusão' } as const

const MENSAGEM_PERIODO_INVERTIDO = 'A data inicial do período não pode ser posterior à data final.'

function periodoInvertido({ de, ate }: PeriodoDoRelatorio) {
  return Boolean(de && ate && de > ate)
}

// Relatório de recrutamento e acompanhamento do estudo (RF22, T154), aberto pelo painel. O período fica na URL
// (?de=aaaa-mm-dd&ate=aaaa-mm-dd), então o relatório pode ser recarregado, compartilhado e acessado pelo "voltar".
export function RelatorioPage() {
  const { estudoId = '' } = useParams()
  const [parametros, setParametros] = useSearchParams()
  const periodo: PeriodoDoRelatorio = { de: parametros.get('de') ?? '', ate: parametros.get('ate') ?? '' }

  const gerar = (novo: PeriodoDoRelatorio) => {
    const proximo: Record<string, string> = {}
    if (novo.de) proximo.de = novo.de
    if (novo.ate) proximo.ate = novo.ate
    setParametros(proximo)
  }

  return (
    <section className="relatorio" aria-labelledby="titulo-relatorio">
      <div className="relatorio__navegacao">
        <Link to={`/estudos/${estudoId}/resumo`} className="botao botao--secundario botao--pequeno">
          ← Voltar ao painel
        </Link>
      </div>
      <h2 id="titulo-relatorio">Relatório de recrutamento e acompanhamento</h2>

      {/* A chave refaz os campos quando o período da URL muda por fora (botão "voltar", link compartilhado) */}
      <FiltroDePeriodo key={`${periodo.de}|${periodo.ate}`} periodo={periodo} aoGerar={gerar} />
      <p className="texto-suave relatorio__nota" id="nota-do-periodo">
        O período filtra cada número pela data do fato contado: cadastro do candidato (funil e critérios de inelegibilidade),
        inclusão (incluídos), data agendada (visitas), data sugerida (visitas não agendadas: inclusão do participante mais o dia
        previsto), data da retirada e data do pedido. Sem período, vale o estudo inteiro e os números são os do painel.
        Candidatos antigos, sem data de cadastro, só aparecem no relatório sem período.
      </p>

      {periodoInvertido(periodo) ? (
        <p className="alerta alerta--erro" role="alert">
          {MENSAGEM_PERIODO_INVERTIDO}
        </p>
      ) : (
        <ConteudoDoRelatorio key={`${estudoId}|${periodo.de}|${periodo.ate}`} estudoId={estudoId} periodo={periodo} />
      )}
    </section>
  )
}

function FiltroDePeriodo({ periodo, aoGerar }: { periodo: PeriodoDoRelatorio; aoGerar: (periodo: PeriodoDoRelatorio) => void }) {
  const [de, setDe] = useState(periodo.de ?? '')
  const [ate, setAte] = useState(periodo.ate ?? '')
  const [erro, setErro] = useState('')

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    // Período invertido é barrado aqui: a API não é chamada (o backend também recusaria, com 400)
    if (periodoInvertido({ de, ate })) {
      setErro(MENSAGEM_PERIODO_INVERTIDO)
      return
    }
    setErro('')
    aoGerar({ de, ate })
  }

  return (
    <form className="relatorio__filtros" onSubmit={enviar} aria-label="Período do relatório" noValidate>
      <Campo rotulo="De">
        <input type="date" value={de} onChange={(e) => setDe(e.target.value)} />
      </Campo>
      <Campo rotulo="Até">
        <input type="date" value={ate} onChange={(e) => setAte(e.target.value)} />
      </Campo>
      <button type="submit" className="botao">
        Gerar
      </button>
      {erro && (
        <p className="alerta alerta--erro relatorio__erro-periodo" role="alert">
          {erro}
        </p>
      )}
    </form>
  )
}

function ConteudoDoRelatorio({ estudoId, periodo }: { estudoId: string; periodo: PeriodoDoRelatorio }) {
  const { de, ate } = periodo
  const carregar = useCallback(() => relatorioApi.gerar(estudoId, { de, ate }), [estudoId, de, ate])
  const { dados: relatorio, erro, carregando, recarregar } = useCarregamento(carregar)
  const [baixando, setBaixando] = useState<TipoDeCsv | null>(null)
  const [erroDoDownload, setErroDoDownload] = useState('')

  async function exportar(tipo: TipoDeCsv) {
    setBaixando(tipo)
    setErroDoDownload('')
    try {
      // O mesmo período que está na tela (RQ-T154-05): vem da URL, não dos campos ainda não enviados
      salvarArquivo(await relatorioApi.baixarCsv(estudoId, tipo, { de, ate }))
    } catch (falha) {
      setErroDoDownload(`Não foi possível exportar o CSV. ${extrairErro(falha).mensagem}`)
    } finally {
      setBaixando(null)
    }
  }

  if (carregando) {
    return <p className="carregando">Gerando o relatório…</p>
  }
  if (erro || !relatorio) {
    return (
      <div className="pilha">
        <p className="alerta alerta--erro" role="alert">
          Não foi possível gerar o relatório. {erro}
        </p>
        <div>
          <button type="button" className="botao botao--secundario botao--pequeno" onClick={recarregar}>
            Tentar de novo
          </button>
        </div>
      </div>
    )
  }

  return (
    <div className="relatorio__corpo">
      <div className="relatorio__acoes">
        <button type="button" className="botao botao--secundario" disabled={baixando !== null} onClick={() => exportar('recrutamento')}>
          Exportar recrutamento
        </button>
        <button type="button" className="botao botao--secundario" disabled={baixando !== null} onClick={() => exportar('acompanhamento')}>
          Exportar acompanhamento
        </button>
        <button type="button" className="botao botao--secundario" onClick={() => window.print()}>
          Imprimir
        </button>
        {baixando && <span className="texto-suave" role="status">Preparando o arquivo…</span>}
      </div>
      {erroDoDownload && (
        <p className="alerta alerta--erro" role="alert">
          {erroDoDownload}
        </p>
      )}

      <Relatorio relatorio={relatorio} comPeriodo={Boolean(de || ate)} />
    </div>
  )
}

function periodoPorExtenso(de: string | null, ate: string | null) {
  if (de && ate) return `${formatarData(de)} a ${formatarData(ate)}`
  if (de) return `a partir de ${formatarData(de)}`
  if (ate) return `até ${formatarData(ate)}`
  return 'Estudo inteiro'
}

function semNenhumDado({ recrutamento, acompanhamento }: RelatorioEstudoResponse) {
  const { totais, retiradas, pedidos } = acompanhamento
  const pedidosTotal = Object.values(pedidos).reduce((soma, p) => soma + p.pendentes + p.atendidos + p.recusados, 0)
  const visitas = totais.realizadas + totais.ausentes + totais.canceladas + totais.pendentes + totais.atrasadas + totais.naoAgendadas
  return recrutamento.cadastrados === 0 && recrutamento.incluidos === 0 && visitas === 0 && retiradas.length === 0 && pedidosTotal === 0
}

function Relatorio({ relatorio, comPeriodo }: { relatorio: RelatorioEstudoResponse; comPeriodo: boolean }) {
  const { cabecalho, recrutamento, acompanhamento } = relatorio
  const { totais, taxaComparecimento, retiradas, pedidos } = acompanhamento

  return (
    <article className="relatorio__documento">
      {/* O aviso aparece também na impressão (RQ-T154-07) */}
      <p className="relatorio__aviso" role="note">
        {cabecalho.aviso}
      </p>

      <section className="relatorio__secao" aria-labelledby="rel-cabecalho">
        <h3 id="rel-cabecalho">Identificação</h3>
        <div className="tabela-container">
          <table className="tabela tabela--chave-valor">
            <caption>Dados do estudo e de quem gerou o relatório</caption>
            <tbody>
              <tr><th scope="row">Estudo</th><td>{cabecalho.titulo}</td></tr>
              <tr><th scope="row">Estado</th><td>{rotulosStatus[cabecalho.status]}</td></tr>
              <tr><th scope="row">Responsável</th><td>{cabecalho.responsavel}</td></tr>
              <tr><th scope="row">Início e fim do estudo</th><td>{formatarData(cabecalho.dataInicio)} a {formatarData(cabecalho.dataFim)}</td></tr>
              <tr><th scope="row">Período do relatório</th><td>{periodoPorExtenso(cabecalho.periodoDe, cabecalho.periodoAte)}</td></tr>
              <tr><th scope="row">Gerado por</th><td>{cabecalho.geradoPor}</td></tr>
              <tr><th scope="row">Gerado em</th><td>{formatarDataHora(cabecalho.geradoEm)}</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      {semNenhumDado(relatorio) ? (
        <p className="texto-suave relatorio__sem-dados">
          {comPeriodo
            ? 'Não há dados neste período. Tente um período maior ou gere o relatório sem período.'
            : 'Este estudo ainda não tem candidatos, visitas, retiradas nem pedidos para o relatório.'}
        </p>
      ) : (
        <>
          <section className="relatorio__secao" aria-labelledby="rel-recrutamento">
            <h3 id="rel-recrutamento">Recrutamento</h3>
            <div className="tabela-container">
              <table className="tabela">
                <caption>Funil de recrutamento</caption>
                <thead>
                  <tr><th scope="col">Etapa</th><th scope="col" className="numero">Quantidade</th></tr>
                </thead>
                <tbody>
                  <tr><th scope="row">Cadastrados</th><td className="numero">{recrutamento.cadastrados}</td></tr>
                  <tr><th scope="row">Avaliados</th><td className="numero">{recrutamento.avaliados}</td></tr>
                  <tr><th scope="row">Elegíveis</th><td className="numero">{recrutamento.elegiveis}</td></tr>
                  <tr><th scope="row">Com consentimento</th><td className="numero">{recrutamento.comConsentimento}</td></tr>
                  <tr><th scope="row">Incluídos</th><td className="numero">{recrutamento.incluidos}</td></tr>
                </tbody>
              </table>
            </div>
            {comPeriodo && (
              <p className="texto-suave relatorio__nota">
                Com período, o funil pode não ser decrescente: os incluídos são contados pela data de inclusão, mesmo os
                candidatos que foram cadastrados antes do período.
              </p>
            )}

            {recrutamento.criteriosDeInelegibilidade.length > 0 ? (
              <div className="tabela-container">
                <table className="tabela">
                  <caption>Critérios que causaram inelegibilidade</caption>
                  <thead>
                    <tr><th scope="col">Critério</th><th scope="col">Tipo</th><th scope="col" className="numero">Quantidade</th></tr>
                  </thead>
                  <tbody>
                    {recrutamento.criteriosDeInelegibilidade.map((criterio) => (
                      <tr key={criterio.criterioId}>
                        <th scope="row">{criterio.titulo}</th>
                        <td>{ROTULO_DO_TIPO[criterio.tipo]}</td>
                        <td className="numero">{criterio.quantidade}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="texto-suave">Nenhum candidato foi considerado inelegível{comPeriodo ? ' neste período' : ''}.</p>
            )}
          </section>

          <section className="relatorio__secao" aria-labelledby="rel-acompanhamento">
            <h3 id="rel-acompanhamento">Acompanhamento</h3>
            <div className="tabela-container">
              <table className="tabela">
                <caption>Visitas por visita prevista</caption>
                <thead>
                  <tr>
                    <th scope="col">Visita</th>
                    <th scope="col" className="numero">Realizadas</th>
                    <th scope="col" className="numero">Ausentes</th>
                    <th scope="col" className="numero">Canceladas</th>
                    <th scope="col" className="numero">Pendentes</th>
                    <th scope="col" className="numero">Atrasadas</th>
                    <th scope="col" className="numero">Não agendadas</th>
                  </tr>
                </thead>
                <tbody>
                  {acompanhamento.visitas.map((visita) => (
                    <tr key={visita.visitaPlanejadaId}>
                      <th scope="row">{visita.nome}</th>
                      <td className="numero">{visita.realizadas}</td>
                      <td className="numero">{visita.ausentes}</td>
                      <td className="numero">{visita.canceladas}</td>
                      <td className="numero">{visita.pendentes}</td>
                      <td className="numero">{visita.atrasadas}</td>
                      <td className="numero">{visita.naoAgendadas}</td>
                    </tr>
                  ))}
                </tbody>
                <tfoot>
                  <tr>
                    <th scope="row">Total</th>
                    <td className="numero">{totais.realizadas}</td>
                    <td className="numero">{totais.ausentes}</td>
                    <td className="numero">{totais.canceladas}</td>
                    <td className="numero">{totais.pendentes}</td>
                    <td className="numero">{totais.atrasadas}</td>
                    <td className="numero">{totais.naoAgendadas}</td>
                  </tr>
                </tfoot>
              </table>
            </div>

            <div className="tabela-container">
              <table className="tabela tabela--chave-valor">
                <caption>Comparecimento</caption>
                <tbody>
                  <tr>
                    <th scope="row">Taxa de comparecimento</th>
                    <td>{taxaComparecimento === null ? '—' : `${taxaComparecimento}%`}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p className="texto-suave relatorio__nota">
              Realizadas ÷ (realizadas + ausentes). Visitas canceladas, pendentes e atrasadas não entram na taxa.
            </p>

            <h4 className="relatorio__subtitulo">Retiradas</h4>
            {retiradas.length > 0 ? (
              <div className="tabela-container">
                <table className="tabela">
                  <caption>Retiradas de participantes</caption>
                  <thead>
                    <tr>
                      <th scope="col">Participante</th>
                      <th scope="col">Data da retirada</th>
                      <th scope="col">Motivo</th>
                      <th scope="col">Solicitante</th>
                    </tr>
                  </thead>
                  <tbody>
                    {retiradas.map((retirada) => (
                      <tr key={`${retirada.participanteCodigo}-${retirada.dataRetirada}`}>
                        <th scope="row">{retirada.participanteCodigo}</th>
                        <td>{formatarData(retirada.dataRetirada)}</td>
                        <td>{retirada.motivo}</td>
                        <td>{ROTULO_DO_SOLICITANTE[retirada.solicitante]}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="texto-suave">Nenhuma retirada{comPeriodo ? ' neste período' : ''}.</p>
            )}

            <h4 className="relatorio__subtitulo">Pedidos do participante</h4>
            <div className="tabela-container">
              <table className="tabela">
                <caption>Pedidos por tipo e situação</caption>
                <thead>
                  <tr>
                    <th scope="col">Tipo</th>
                    <th scope="col" className="numero">Pendentes</th>
                    <th scope="col" className="numero">Atendidos</th>
                    <th scope="col" className="numero">Recusados</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <th scope="row">Reagendamento</th>
                    <td className="numero">{pedidos.reagendamento.pendentes}</td>
                    <td className="numero">{pedidos.reagendamento.atendidos}</td>
                    <td className="numero">{pedidos.reagendamento.recusados}</td>
                  </tr>
                  <tr>
                    <th scope="row">Retirada</th>
                    <td className="numero">{pedidos.retirada.pendentes}</td>
                    <td className="numero">{pedidos.retirada.atendidos}</td>
                    <td className="numero">{pedidos.retirada.recusados}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </article>
  )
}
