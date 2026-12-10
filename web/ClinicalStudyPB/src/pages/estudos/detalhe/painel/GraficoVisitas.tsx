import { Bar, BarChart, CartesianGrid, LabelList, ResponsiveContainer, XAxis, YAxis } from 'recharts'
import type { VisitasDoPainel } from '../../../../api/tipos'
import { barrasDeVisitas } from './indicadores'

type Props = {
  visitas: VisitasDoPainel
  // Dimensão fixa para os testes: no jsdom o ResponsiveContainer não mede o tamanho
  dimensoes?: { largura: number; altura: number }
}

// Gráfico de barras das visitas por situação (RQ-T146-04). Cada barra tem o rótulo no eixo e o valor em cima, e a
// tabela equivalente fica disponível para leitores de tela: a informação não depende da cor.
export function GraficoVisitas({ visitas, dimensoes }: Props) {
  const dados = barrasDeVisitas(visitas)
  const grafico = (
    <BarChart
      data={dados}
      width={dimensoes?.largura}
      height={dimensoes?.altura}
      margin={{ top: 24, right: 8, bottom: 8, left: 0 }}
    >
      <CartesianGrid strokeDasharray="3 3" vertical={false} />
      <XAxis dataKey="rotulo" interval={0} tick={{ fontSize: 12 }} />
      <YAxis allowDecimals={false} width={32} />
      <Bar dataKey="valor" name="Visitas" fill="#1d5fa8" isAnimationActive={false}>
        <LabelList dataKey="valor" position="top" />
      </Bar>
    </BarChart>
  )

  return (
    <figure className="grafico-visitas" aria-labelledby="titulo-grafico-visitas">
      <figcaption className="painel__subtitulo" id="titulo-grafico-visitas">
        Visitas por situação
      </figcaption>
      <div className="grafico-visitas__area" aria-hidden="true">
        {dimensoes ? grafico : <ResponsiveContainer width="100%" height={240}>{grafico}</ResponsiveContainer>}
      </div>
      <table className="sr-only" aria-labelledby="titulo-grafico-visitas">
        <thead>
          <tr>
            <th scope="col">Situação</th>
            <th scope="col">Visitas</th>
          </tr>
        </thead>
        <tbody>
          {dados.map((barra) => (
            <tr key={barra.rotulo}>
              <th scope="row">{barra.rotulo}</th>
              <td>{barra.valor}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  )
}
