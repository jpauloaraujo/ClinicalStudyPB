import { useCallback } from 'react'
import { Link, useSearchParams } from 'react-router'
import { agendamentoApi } from '../../../../api/agendamento'
import { participantesApi } from '../../../../api/participantes'
import type { ParticipacaoResponse } from '../../../../api/tipos'
import { Campo } from '../../../../components/ui/Campo'
import { useUsuarioLogado } from '../../../../contexts/sessao'
import { useCarregamento } from '../../../../hooks/useCarregamento'
import { formatarData } from '../../../../utils/datas'
import { useEstudoDetalhe } from '../contexto'
import '../recrutamento.css'
import '../acompanhamento/acompanhamento.css'

// RF11 (T61), RF12 (T77) e RF15 (T97): participantes incluídos no estudo, o contador de vagas e o progresso de
// agendamento de cada um ("X de N visitas agendadas"). A aba é recarregada sempre que é aberta, então mostra a
// inclusão feita há pouco na ficha do candidato. O nome de cada participante abre a ficha com o histórico de visitas
// (T97). O coordenador abre o agendamento do participante; o pesquisador só consulta (somente leitura).
export function AbaParticipantes() {
  const { estudo } = useEstudoDetalhe()
  const usuario = useUsuarioLogado()
  const ehCoordenador = usuario.perfil === 'COORDENADOR'
  const carregarLista = useCallback(() => participantesApi.listar(estudo.id), [estudo.id])
  const carregarVagas = useCallback(() => participantesApi.vagas(estudo.id), [estudo.id])
  const carregarProgresso = useCallback(() => agendamentoApi.participantesDaAgenda(estudo.id), [estudo.id])
  const lista = useCarregamento(carregarLista)
  const vagas = useCarregamento(carregarVagas)
  const progresso = useCarregamento(carregarProgresso)

  // T146: filtro de situação pela URL (?situacao=ATIVO|RETIRADO), para os indicadores do painel abrirem a lista filtrada
  const [searchParams, setSearchParams] = useSearchParams()
  const situacao = lerSituacao(searchParams.get('situacao'))

  function alterarSituacao(valor: Situacao | '') {
    const proximos = new URLSearchParams(searchParams)
    if (valor) proximos.set('situacao', valor)
    else proximos.delete('situacao')
    setSearchParams(proximos, { replace: true })
  }

  const erro = lista.erro ?? vagas.erro ?? progresso.erro
  const todos = lista.dados
  const participantes = todos && situacao ? todos.filter((p) => p.situacao === situacao) : todos
  const progressoPorParticipacao = new Map((progresso.dados ?? []).map((item) => [item.participacaoId, item]))

  return (
    <div className="pilha">
      <div className="barra-titulo">
        <h2>Participantes</h2>
        {vagas.dados && (
          <span className="etiqueta">
            {vagas.dados.incluidos} de {vagas.dados.limite} vagas
          </span>
        )}
      </div>

      {erro && (
        <p className="alerta alerta--erro" role="alert">
          {erro}
        </p>
      )}
      {lista.carregando && <p className="carregando">Carregando participantes…</p>}

      {todos && todos.length > 0 && (
        <div className="filtros">
          <Campo rotulo="Filtrar por situação">
            <select value={situacao} onChange={(e) => alterarSituacao(e.target.value as Situacao | '')}>
              <option value="">Todas</option>
              <option value="ATIVO">Ativo</option>
              <option value="RETIRADO">Retirado</option>
            </select>
          </Campo>
        </div>
      )}

      {todos && todos.length === 0 && (
        <p className="texto-suave">Nenhum participante incluído ainda. A inclusão é feita na ficha do candidato.</p>
      )}
      {todos && todos.length > 0 && participantes && participantes.length === 0 && (
        <p className="texto-suave">
          {situacao === 'RETIRADO' ? 'Nenhum participante retirado.' : 'Nenhum participante ativo.'}
        </p>
      )}
      {participantes && participantes.length > 0 && (
        <div className="tabela-container">
          <table className="tabela tabela--candidatos">
            <thead>
              <tr>
                <th>Código</th>
                <th>Nome fictício</th>
                <th>Situação</th>
                <th>Data de inclusão</th>
                <th>Incluído por</th>
                <th>Visitas</th>
                <th aria-label="Agendamento" />
              </tr>
            </thead>
            <tbody>
              {participantes.map((participante) => {
                const andamento = progressoPorParticipacao.get(participante.id)
                const retirado = participante.situacao === 'RETIRADO'
                const rotaDaFicha = `/estudos/${estudo.id}/participantes/${participante.id}`
                const rotaDoAgendamento = `/estudos/${estudo.id}/participantes/${participante.id}/agendamento`
                return (
                  <tr key={participante.id}>
                    <td>{participante.codigo}</td>
                    <td>
                      <Link to={rotaDaFicha} aria-label={`Abrir a ficha de ${participante.nomeFicticio}`}>
                        {participante.nomeFicticio}
                      </Link>
                    </td>
                    <td>
                      <span className={retirado ? 'selo selo--retirado' : 'selo selo--ativo'}>
                        {retirado ? 'Retirado' : 'Ativo'}
                      </span>
                    </td>
                    <td>{formatarData(participante.dataInclusao)}</td>
                    <td>{participante.incluidoPor}</td>
                    <td>
                      {andamento ? `${andamento.visitasAgendadas} de ${andamento.visitasPrevistas} visitas agendadas` : '—'}
                    </td>
                    <td className="tabela__acoes">
                      {retirado ? (
                        <Link
                          to={rotaDaFicha}
                          className="botao botao--secundario botao--pequeno"
                          aria-label={`Ver histórico de ${participante.codigo}`}
                        >
                          Ver histórico
                        </Link>
                      ) : (
                        <Link
                          to={rotaDoAgendamento}
                          className={ehCoordenador ? 'botao botao--pequeno' : 'botao botao--secundario botao--pequeno'}
                          aria-label={`${ehCoordenador ? 'Agendamento' : 'Ver agendamento'} de ${participante.codigo}`}
                        >
                          {ehCoordenador ? 'Agendamento' : 'Ver agendamento'}
                        </Link>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
      {!ehCoordenador && (
        <p className="texto-suave">Seu perfil tem acesso apenas para consulta dos participantes e da agenda.</p>
      )}
    </div>
  )
}

type Situacao = ParticipacaoResponse['situacao']

// Valor desconhecido na URL é ignorado: a lista aparece inteira (RQ-T146-09)
function lerSituacao(valor: string | null): Situacao | '' {
  return valor === 'ATIVO' || valor === 'RETIRADO' ? valor : ''
}
