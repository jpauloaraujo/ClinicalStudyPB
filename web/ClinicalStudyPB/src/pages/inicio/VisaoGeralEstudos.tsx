import { useCallback } from 'react'
import { Link } from 'react-router'
import { painelApi } from '../../api/painel'
import { useCarregamento } from '../../hooks/useCarregamento'
import { rotulosStatus } from '../../types/estudo'
import './visaoGeral.css'

// Visão geral dos estudos na página inicial (RF21, T147): uma linha por estudo, na ordem do servidor (o que tem mais
// visitas atrasadas + pedidos pendentes primeiro). Cada linha abre o painel do estudo. A pendência é dita em texto
// ("Requer atenção"), não só pela cor.
export function VisaoGeralEstudos() {
  const carregar = useCallback(() => painelApi.resumoDosEstudos(), [])
  const { dados: estudos, erro, carregando, recarregar } = useCarregamento(carregar)

  return (
    <section className="visao-geral" aria-labelledby="titulo-visao-geral">
      <h2 id="titulo-visao-geral">Visão geral dos estudos</h2>
      <p className="texto-suave">Os estudos com mais visitas atrasadas e pedidos pendentes aparecem primeiro.</p>

      {carregando && <p className="carregando">Carregando estudos…</p>}
      {erro && (
        <div className="pilha">
          <p className="alerta alerta--erro" role="alert">
            Não foi possível carregar a visão geral dos estudos. {erro}
          </p>
          <div>
            <button type="button" className="botao botao--secundario botao--pequeno" onClick={recarregar}>
              Tentar de novo
            </button>
          </div>
        </div>
      )}
      {estudos && estudos.length === 0 && <p>Nenhum estudo cadastrado.</p>}
      {estudos && estudos.length > 0 && (
        <div className="tabela-container">
          <table className="tabela visao-geral__tabela">
            <thead>
              <tr>
                <th scope="col">Estudo</th>
                <th scope="col">Estado</th>
                <th scope="col">Incluídos</th>
                <th scope="col">Visitas atrasadas</th>
                <th scope="col">Pedidos pendentes</th>
                <th scope="col">Atenção</th>
              </tr>
            </thead>
            <tbody>
              {estudos.map((estudo) => {
                const pendencias = estudo.visitasAtrasadas + estudo.pedidosPendentes
                return (
                  <tr key={estudo.estudoId} className={pendencias > 0 ? 'visao-geral__linha--atencao' : undefined}>
                    <th scope="row">
                      <Link to={`/estudos/${estudo.estudoId}/resumo`} aria-label={`Abrir o painel de ${estudo.titulo}`}>
                        {estudo.titulo}
                      </Link>
                    </th>
                    <td>
                      <span className="etiqueta">{rotulosStatus[estudo.status]}</span>
                    </td>
                    <td>
                      {estudo.incluidos} de {estudo.limite}
                    </td>
                    <td className={estudo.visitasAtrasadas > 0 ? 'visao-geral__numero--atencao' : undefined}>
                      {estudo.visitasAtrasadas}
                    </td>
                    <td className={estudo.pedidosPendentes > 0 ? 'visao-geral__numero--atencao' : undefined}>
                      {estudo.pedidosPendentes}
                    </td>
                    <td>
                      {pendencias > 0 ? (
                        <span className="selo-atencao">Requer atenção</span>
                      ) : (
                        <span className="texto-suave">Em dia</span>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
