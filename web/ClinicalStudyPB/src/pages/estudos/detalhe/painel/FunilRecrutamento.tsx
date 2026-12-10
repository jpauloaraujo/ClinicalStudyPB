import type { CandidatosDoPainel } from '../../../../api/tipos'
import { etapasDoFunil } from './indicadores'

// Funil simples de recrutamento (RQ-T146-03): cada etapa mostra o número em texto e uma barra proporcional ao total.
export function FunilRecrutamento({ candidatos }: { candidatos: CandidatosDoPainel }) {
  const etapas = etapasDoFunil(candidatos)
  const maximo = Math.max(1, candidatos.total)
  return (
    <figure className="funil" aria-labelledby="titulo-funil">
      <figcaption className="painel__subtitulo" id="titulo-funil">Funil de recrutamento</figcaption>
      <ol className="funil__etapas">
        {etapas.map((etapa) => (
          <li key={etapa.rotulo} className="funil__etapa">
            <span className="funil__rotulo">{etapa.rotulo}</span>
            <span className="funil__trilho" aria-hidden="true">
              <span className="funil__barra" style={{ width: `${(etapa.valor / maximo) * 100}%` }} />
            </span>
            <span className="funil__valor">{etapa.valor}</span>
          </li>
        ))}
      </ol>
    </figure>
  )
}
