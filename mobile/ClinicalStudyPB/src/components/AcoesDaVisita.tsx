import { StyleSheet, Text, View } from 'react-native';
import type { MinhaVisita } from '@/api/visitas';
import { MSG_RETIRADA_EM_ANALISE_NA_VISITA } from '@/utils/solicitacoes';
import { espaco } from './tema';
import { Botao, estilos } from './ui';

type Props = {
  visita: MinhaVisita;
  enviando: boolean;
  aoConfirmar: () => void;
  aoPedirReagendamento: () => void;
};

// Ações do RF19 no detalhe. Cada botão só existe quando o servidor diz que a ação é permitida; a tela não recalcula regra.
// Com retirada pendente (RF20, T139) os botões somem (vem dos booleanos do servidor) e o texto explica o motivo.
export function AcoesDaVisita({ visita, enviando, aoConfirmar, aoPedirReagendamento }: Props) {
  if (!visita.podeConfirmar && !visita.podePedirReagendamento && !visita.retiradaPendente) return null;
  return (
    <View style={local.acoes}>
      {visita.retiradaPendente ? (
        <Text style={estilos.textoSuave} testID="aviso-retirada-pendente">
          {MSG_RETIRADA_EM_ANALISE_NA_VISITA}
        </Text>
      ) : null}
      {visita.podeConfirmar ? (
        <Botao
          rotulo={enviando ? 'Confirmando…' : 'Confirmar presença'}
          testID="botao-confirmar-presenca"
          desabilitado={enviando}
          onPress={aoConfirmar}
        />
      ) : null}
      {visita.podePedirReagendamento ? (
        <Botao
          rotulo="Pedir reagendamento"
          testID="botao-pedir-reagendamento"
          variante="secundario"
          desabilitado={enviando}
          onPress={aoPedirReagendamento}
        />
      ) : null}
    </View>
  );
}

const local = StyleSheet.create({
  acoes: { gap: espaco[3] },
});
