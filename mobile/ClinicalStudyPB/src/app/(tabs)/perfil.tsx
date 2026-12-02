import { useRouter } from 'expo-router';
import { Text } from 'react-native';
import { Botao, Cartao, estilos, Tela } from '@/components/ui';
import { useSessao } from '@/contexts/sessao';

// M11 Perfil — RF02 (encerrar sessão) e acesso a "Meus pedidos" (RF19)
export default function PerfilScreen() {
  const { usuario, sair } = useSessao();
  const router = useRouter();

  return (
    <Tela titulo="Perfil">
      <Cartao>
        <Text style={estilos.texto}>{usuario?.nome}</Text>
        <Text style={estilos.textoSuave}>{usuario?.email}</Text>
        <Text style={estilos.etiqueta}>Participante</Text>
      </Cartao>
      <Botao rotulo="Meus pedidos" variante="secundario" testID="link-meus-pedidos" onPress={() => router.push('/pedidos')} />
      <Botao rotulo="Sair" variante="perigo" testID="botao-sair" onPress={() => void sair().catch(() => undefined)} />
    </Tela>
  );
}
