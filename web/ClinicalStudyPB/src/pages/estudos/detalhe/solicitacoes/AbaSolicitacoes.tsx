import { useCallback, useState } from 'react'
import { useSearchParams } from 'react-router'
import { solicitacoesApi } from '../../../../api/solicitacoes'
import {
  rotulosSituacaoSolicitacao,
  rotulosTipoSolicitacao,
  situacoesSolicitacao,
  tiposSolicitacao,
  type SituacaoSolicitacao,
  type SolicitacaoResponse,
  type TipoSolicitacao,
} from '../../../../api/tipos'
import { Campo } from '../../../../components/ui/Campo'
import { useUsuarioLogado } from '../../../../contexts/sessao'
import { useCarregamento } from '../../../../hooks/useCarregamento'
import { formatarData, formatarDataHora } from '../../../../utils/datas'
import { useEstudoDetalhe } from '../contexto'
import { DialogoAtender } from './DialogoAtender'
import { DialogoRecusar } from './DialogoRecusar'
import { acoesDaSolicitacao } from './mensagensSolicitacao'
import '../recrutamento.css'
import '../acompanhamento/acompanhamento.css'
import './solicitacoes.css'

const TAMANHO_PAGINA = 20

function lerTipoDaUrl(valor: string | null): TipoSolicitacao | '' {
  if (valor && (tiposSolicitacao as string[]).includes(valor)) {
    return valor as TipoSolicitacao
  }
  return ''
}

function lerSituacaoDaUrl(params: URLSearchParams): SituacaoSolicitacao | '' {
  // RQ-T132-04: sem parâmetro na URL o padrão é PENDENTE; ?situacao= (ou TODAS) mostra todas
  if (!params.has('situacao')) return 'PENDENTE'
  const valor = params.get('situacao')
  if (valor && (situacoesSolicitacao as string[]).includes(valor)) {
    return valor as SituacaoSolicitacao
  }
  return ''
}

// RF19 (T132): aba Solicitações do estudo. Lista pedidos de reagendamento e retirada com filtros em URL
// (?tipo=&situacao=, padrão Pendente), paginação, diálogos Atender e Recusar para o coordenador e modo
// somente leitura para o pesquisador.
export function AbaSolicitacoes() {
  const { estudo, atualizarPendentes } = useEstudoDetalhe()
  const usuario = useUsuarioLogado()
  const ehCoordenador = usuario.perfil === 'COORDENADOR'
  const [searchParams, setSearchParams] = useSearchParams()
  const [pagina, setPagina] = useState(0)

  const [atendendo, setAtendendo] = useState<SolicitacaoResponse | null>(null)
  const [recusando, setRecusando] = useState<SolicitacaoResponse | null>(null)
  const [mensagemStatus, setMensagemStatus] = useState<string | null>(null)
  const [mensagemConflito, setMensagemConflito] = useState<string | null>(null)

  const tipo = lerTipoDaUrl(searchParams.get('tipo'))
  const situacao = lerSituacaoDaUrl(searchParams)
  const filtrando = tipo !== '' || situacao !== 'PENDENTE'

  const carregar = useCallback(
    () =>
      solicitacoesApi.listar(estudo.id, {
        tipo: tipo || undefined,
        situacao: situacao || undefined,
        pagina,
        tamanho: TAMANHO_PAGINA,
      }),
    [estudo.id, tipo, situacao, pagina],
  )
  const { dados: lista, erro, carregando, recarregar } = useCarregamento(carregar)

  function atualizarFiltros(novoTipo: TipoSolicitacao | '', novaSituacao: SituacaoSolicitacao | '') {
    const proximos = new URLSearchParams(searchParams)
    if (novoTipo) proximos.set('tipo', novoTipo)
    else proximos.delete('tipo')
    proximos.set('situacao', novaSituacao)
    setSearchParams(proximos, { replace: true })
    setPagina(0)
  }

  function limparFiltros() {
    setSearchParams({}, { replace: true })
    setPagina(0)
  }

  function aoConcluirAcao(mensagem: string) {
    setMensagemConflito(null)
    setMensagemStatus(mensagem)
    recarregar()
    atualizarPendentes?.()
  }

  function aoJaRespondida(mensagem: string) {
    setMensagemStatus(null)
    setMensagemConflito(mensagem)
    recarregar()
    atualizarPendentes?.()
  }

  return (
    <div className="pilha">
      <h2>Solicitações</h2>

      {!ehCoordenador && (
        <p className="texto-suave">Seu perfil tem acesso apenas para consulta das solicitações.</p>
      )}

      <section className="pilha" aria-label="Solicitações do estudo">
        <div className="filtros filtros--agenda">
          <Campo rotulo="Tipo">
            <select
              value={tipo}
              onChange={(e) => atualizarFiltros(e.target.value as TipoSolicitacao | '', situacao)}
            >
              <option value="">Todos</option>
              {tiposSolicitacao.map((opcao) => (
                <option key={opcao} value={opcao}>
                  {rotulosTipoSolicitacao[opcao]}
                </option>
              ))}
            </select>
          </Campo>

          <Campo rotulo="Situação">
            <select
              value={situacao}
              onChange={(e) => atualizarFiltros(tipo, e.target.value as SituacaoSolicitacao | '')}
            >
              <option value="">Todas</option>
              {situacoesSolicitacao.map((opcao) => (
                <option key={opcao} value={opcao}>
                  {rotulosSituacaoSolicitacao[opcao]}
                </option>
              ))}
            </select>
          </Campo>

          <button
            type="button"
            className="botao botao--secundario botao--pequeno"
            disabled={!filtrando}
            onClick={limparFiltros}
          >
            Limpar filtros
          </button>
        </div>

        {mensagemStatus && (
          <p className="alerta alerta--ok" role="status">
            {mensagemStatus}
          </p>
        )}

        {mensagemConflito && (
          <p className="alerta alerta--erro" role="alert">
            {mensagemConflito}
          </p>
        )}

        {erro && (
          <div className="pilha">
            <p className="alerta alerta--erro" role="alert">
              {erro}
            </p>
            <div>
              <button type="button" className="botao botao--secundario botao--pequeno" onClick={recarregar}>
                Tentar de novo
              </button>
            </div>
          </div>
        )}

        {carregando && <p className="carregando">Carregando solicitações…</p>}

        {lista && lista.conteudo.length === 0 && (
          <p className="texto-suave">
            {filtrando
              ? 'Nenhuma solicitação encontrada para os filtros selecionados.'
              : 'Nenhuma solicitação pendente neste estudo.'}
          </p>
        )}

        {lista && lista.conteudo.length > 0 && (
          <>
            <div className="tabela-container">
              <table className="tabela">
                <thead>
                  <tr>
                    <th>Participante</th>
                    <th>Tipo</th>
                    <th>Visita</th>
                    <th>Data atual</th>
                    <th>Motivo</th>
                    <th>Preferência</th>
                    <th>Situação</th>
                    <th>Resposta</th>
                    {ehCoordenador && <th>Ações</th>}
                  </tr>
                </thead>
                <tbody>
                  {lista.conteudo.map((item) => {
                    const acoes = acoesDaSolicitacao(item, usuario.perfil)
                    return (
                      <tr key={item.id}>
                        <td>
                          {item.participanteCodigo} · {item.participanteNome}
                        </td>
                        <td>
                          <span className="etiqueta">{rotulosTipoSolicitacao[item.tipo]}</span>
                        </td>
                        <td>{item.visitaNome ?? '—'}</td>
                        <td>{formatarDataHora(item.dataHoraAtual ?? item.dataHoraVisita)}</td>
                        <td className="solicitacao__texto">{item.motivo?.trim() ? item.motivo : '—'}</td>
                        <td>{formatarData(item.dataPreferida ?? null)}</td>
                        <td>
                          <span className={`selo selo--solicitacao-${item.situacao.toLowerCase()}`}>
                            {rotulosSituacaoSolicitacao[item.situacao]}
                          </span>
                        </td>
                        <td className="solicitacao__texto">
                          {item.resposta ? (
                            <>
                              {item.resposta}
                              {(item.respondidoPor || item.respondidoEm) && (
                                <span className="solicitacao__meta">
                                  {[item.respondidoPor, item.respondidoEm ? formatarDataHora(item.respondidoEm) : null]
                                    .filter(Boolean)
                                    .join(' · ')}
                                </span>
                              )}
                            </>
                          ) : (
                            '—'
                          )}
                        </td>
                        {ehCoordenador && (
                          <td className="tabela__acoes">
                            {acoes.length > 0 ? (
                              <div className="solicitacao__acoes">
                                {acoes.includes('ATENDER') && (
                                  <button
                                    type="button"
                                    className="botao botao--pequeno"
                                    onClick={() => {
                                      setMensagemConflito(null)
                                      setAtendendo(item)
                                    }}
                                  >
                                    Atender
                                  </button>
                                )}
                                {acoes.includes('RECUSAR') && (
                                  <button
                                    type="button"
                                    className="botao botao--perigo botao--pequeno"
                                    onClick={() => {
                                      setMensagemConflito(null)
                                      setRecusando(item)
                                    }}
                                  >
                                    Recusar
                                  </button>
                                )}
                              </div>
                            ) : (
                              '—'
                            )}
                          </td>
                        )}
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>

            <nav className="paginacao" aria-label="Paginação das solicitações">
              <button
                type="button"
                className="botao botao--secundario botao--pequeno"
                disabled={pagina === 0}
                onClick={() => setPagina(pagina - 1)}
              >
                Anterior
              </button>
              <span>
                Página {lista.pagina + 1} de {Math.max(1, lista.totalPaginas)} · {lista.totalElementos}{' '}
                {lista.totalElementos === 1 ? 'solicitação' : 'solicitações'}
              </span>
              <button
                type="button"
                className="botao botao--secundario botao--pequeno"
                disabled={pagina + 1 >= lista.totalPaginas}
                onClick={() => setPagina(pagina + 1)}
              >
                Próxima
              </button>
            </nav>
          </>
        )}
      </section>

      {atendendo && (
        <DialogoAtender
          solicitacao={atendendo}
          aoFechar={() => setAtendendo(null)}
          aoAtender={(atualizada) =>
            aoConcluirAcao(
              `Solicitação de ${atualizada.participanteCodigo} atendida. Visita reagendada para ${formatarDataHora(atualizada.dataHoraAtual ?? atualizada.dataHoraVisita)}.`,
            )
          }
          aoJaRespondida={aoJaRespondida}
        />
      )}

      {recusando && (
        <DialogoRecusar
          solicitacao={recusando}
          aoFechar={() => setRecusando(null)}
          aoRecusar={(atualizada) => aoConcluirAcao(`Solicitação de ${atualizada.participanteCodigo} recusada.`)}
          aoJaRespondida={aoJaRespondida}
        />
      )}
    </div>
  )
}
