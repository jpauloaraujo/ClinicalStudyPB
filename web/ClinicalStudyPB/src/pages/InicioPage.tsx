import { Link } from 'react-router'
import { useUsuarioLogado } from '../contexts/sessao'
import { itensDoPerfil } from '../routes/navegacao'
import { VisaoGeralEstudos } from './inicio/VisaoGeralEstudos'

export function InicioPage() {
  const usuario = useUsuarioLogado()
  const atalhos = itensDoPerfil(usuario.perfil).filter((item) => item.caminho !== '/inicio')
  // RF21 (T147): só pesquisador e coordenador leem os estudos; o administrador não chama a API
  const veEstudos = usuario.perfil === 'PESQUISADOR' || usuario.perfil === 'COORDENADOR'

  return (
    <>
      <h1>Olá, {usuario.nome}</h1>
      <p>Bem-vindo ao Sistema de Gestão de Estudos Clínicos.</p>
      <ul className="atalhos">
        {atalhos.map((item) => (
          <li key={item.caminho}>
            <Link to={item.caminho} className="atalhos__cartao">
              {item.rotulo}
            </Link>
          </li>
        ))}
      </ul>
      {veEstudos && <VisaoGeralEstudos />}
    </>
  )
}
