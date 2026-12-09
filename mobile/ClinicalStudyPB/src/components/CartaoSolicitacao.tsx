import { StyleSheet, Text, View } from 'react-native';
import type { MinhaSolicitacao } from '@/api/solicitacoes';
import { formatarDataHora, formatarDataSimples } from '@/utils/datas';
import {
  descricaoDaSolicitacao,
  rotuloSituacaoSolicitacao,
  rotuloTipoSolicitacao,
  tomSituacaoSolicitacao,
} from '@/utils/solicitacoes';
import { Selo } from './Selo';
import { cores, espaco, raio } from './tema';
import { estilos } from './ui';

type Linha = { rotulo: string; valor: string };

// Linhas de detalhe de cada tipo de pedido. Tipo novo é uma entrada aqui; tipo desconhecido usa `padrao`.
const DETALHES_POR_TIPO: Record<string, (pedido: MinhaSolicitacao) => (Linha | null)[]> = {
  REAGENDAMENTO: (p) => [
    p.visitaNome ? { rotulo: 'Visita', valor: p.visitaNome } : null,
    p.dataHoraVisita ? { rotulo: 'Data da visita', valor: formatarDataHora(p.dataHoraVisita) } : null,
    p.motivo ? { rotulo: 'Motivo', valor: p.motivo } : null,
    p.dataPreferida ? { rotulo: 'Data preferida', valor: formatarDataSimples(p.dataPreferida) } : null,
  ],
  RETIRADA: (p) => [p.motivo ? { rotulo: 'Motivo', valor: p.motivo } : null],
};
const padrao = (p: MinhaSolicitacao): (Linha | null)[] => [p.motivo ? { rotulo: 'Motivo', valor: p.motivo } : null];

// Item de "Meus pedidos": tipo, estudo, detalhes do tipo, situação em texto e a resposta do coordenador
export function CartaoSolicitacao({ pedido }: { pedido: MinhaSolicitacao }) {
  const linhas = (DETALHES_POR_TIPO[pedido.tipo] ?? padrao)(pedido).filter((l): l is Linha => l !== null);
  return (
    <View testID="cartao-solicitacao" accessible accessibilityLabel={descricaoDaSolicitacao(pedido)} style={local.cartao}>
      <View style={local.cabecalho}>
        <Text style={local.tipo}>{rotuloTipoSolicitacao(pedido.tipo)}</Text>
        <Selo rotulo={rotuloSituacaoSolicitacao(pedido.situacao)} tom={tomSituacaoSolicitacao(pedido.situacao)} />
      </View>
      <Text style={estilos.textoSuave}>{pedido.estudoTitulo}</Text>
      {linhas.map((linha) => (
        <View key={linha.rotulo} style={local.linha}>
          <Text style={local.rotulo}>{linha.rotulo}</Text>
          <Text style={estilos.texto}>{linha.valor}</Text>
        </View>
      ))}
      <View style={local.linha}>
        <Text style={local.rotulo}>Pedido feito em</Text>
        <Text style={estilos.texto}>{formatarDataHora(pedido.criadoEm)}</Text>
      </View>
      {pedido.resposta ? (
        <View style={local.resposta} testID="resposta-coordenador">
          <Text style={local.rotulo}>Resposta do coordenador</Text>
          <Text style={estilos.texto}>{pedido.resposta}</Text>
        </View>
      ) : pedido.situacao === 'PENDENTE' ? (
        <Text style={estilos.textoSuave}>Aguardando resposta do coordenador.</Text>
      ) : null}
    </View>
  );
}

const local = StyleSheet.create({
  cartao: {
    minHeight: 44,
    backgroundColor: cores.superficie,
    borderColor: cores.borda,
    borderWidth: 1,
    borderRadius: raio,
    padding: espaco[4],
    gap: espaco[2],
  },
  cabecalho: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: espaco[2] },
  tipo: { fontSize: 18, fontWeight: '700', color: cores.texto },
  linha: { gap: espaco[1] },
  rotulo: { fontSize: 14, fontWeight: '600', color: cores.textoSuave },
  resposta: { gap: espaco[1], paddingTop: espaco[2], borderTopWidth: 1, borderTopColor: cores.borda },
});
