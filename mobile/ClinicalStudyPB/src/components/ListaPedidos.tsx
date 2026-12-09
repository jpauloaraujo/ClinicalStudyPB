import { FlatList, RefreshControl } from 'react-native';
import { solicitacoesApi } from '@/api/solicitacoes';
import { useConsulta } from '@/hooks/useConsulta';
import { CartaoSolicitacao } from './CartaoSolicitacao';
import { Carregando } from './Carregando';
import { EstadoErro } from './EstadoErro';
import { EstadoVazio } from './EstadoVazio';
import { estilos } from './ui';

export const TEXTO_SEM_PEDIDOS = 'Você ainda não fez pedidos.';

// "Meus pedidos" (RQ-T126-07): carregando, vazio, erro, lista e puxar para atualizar
export function ListaPedidos() {
  const { dados, erro, atualizando, atualizar, tentarDeNovo } = useConsulta(solicitacoesApi.listar);

  const semLista =
    dados === null && erro === null ? (
      <Carregando />
    ) : dados === null ? (
      <EstadoErro mensagem={erro ?? ''} aoTentarDeNovo={() => void tentarDeNovo()} />
    ) : (
      <EstadoVazio titulo={TEXTO_SEM_PEDIDOS} />
    );

  return (
    <FlatList
      testID="lista-pedidos"
      data={dados ?? []}
      keyExtractor={(pedido) => pedido.id}
      contentContainerStyle={estilos.conteudo}
      refreshControl={<RefreshControl refreshing={atualizando} onRefresh={() => void atualizar()} />}
      ListHeaderComponent={
        erro && dados !== null ? <EstadoErro mensagem={erro} aoTentarDeNovo={() => void tentarDeNovo()} /> : undefined
      }
      renderItem={({ item }) => <CartaoSolicitacao pedido={item} />}
      ListEmptyComponent={semLista}
    />
  );
}
