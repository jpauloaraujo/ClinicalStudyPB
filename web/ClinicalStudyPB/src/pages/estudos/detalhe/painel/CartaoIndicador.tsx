import { Link } from 'react-router'

type Props = {
  rotulo: string
  valor: number
  // Lista que o número abre; sem destino, o cartão é só leitura (ex.: candidatos para o pesquisador)
  para?: string
  detalhe?: string
  destaque?: 'alerta'
}

// Cartão de um indicador do painel (T146). Com destino, o cartão inteiro é um link para a lista filtrada.
export function CartaoIndicador({ rotulo, valor, para, detalhe, destaque }: Props) {
  const classe = `cartao-indicador${destaque === 'alerta' && valor > 0 ? ' cartao-indicador--alerta' : ''}`
  const conteudo = (
    <>
      <span className="cartao-indicador__valor">{valor}</span>
      <span className="cartao-indicador__rotulo">{rotulo}</span>
      {detalhe && <span className="cartao-indicador__detalhe">{detalhe}</span>}
    </>
  )
  return (
    <li>
      {para ? (
        <Link to={para} className={`${classe} cartao-indicador--link`} aria-label={`${rotulo}: ${valor}. Abrir a lista`}>
          {conteudo}
        </Link>
      ) : (
        <div className={classe}>{conteudo}</div>
      )}
    </li>
  )
}
