type Props = { ocupadas: number; limite: number }

// Barra de vagas ocupadas (RQ-T146-02). A vaga de quem foi retirado continua ocupada (ativos + retirados).
export function BarraVagas({ ocupadas, limite }: Props) {
  const percentual = limite > 0 ? Math.min(100, Math.round((ocupadas / limite) * 100)) : 0
  const texto = `${ocupadas} de ${limite} ${limite === 1 ? 'vaga ocupada' : 'vagas ocupadas'}`
  return (
    <div className="barra-vagas">
      <p className="barra-vagas__texto">{texto}</p>
      <div
        className="barra-vagas__trilho"
        role="progressbar"
        aria-label="Vagas ocupadas"
        aria-valuemin={0}
        aria-valuemax={limite}
        aria-valuenow={Math.min(ocupadas, limite)}
        aria-valuetext={texto}
      >
        <div className="barra-vagas__preenchimento" style={{ width: `${percentual}%` }} />
      </div>
    </div>
  )
}
