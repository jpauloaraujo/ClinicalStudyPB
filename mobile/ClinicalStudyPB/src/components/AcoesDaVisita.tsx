import { StyleSheet, View } from 'react-native';
import type { MinhaVisita } from '@/api/visitas';
import { espaco } from './tema';
import { Botao } from './ui';

type Props = {
  visita: MinhaVisita;
  enviando: boolean;
  aoConfirmar: () => void;
  aoPedirReagendamento: () => void;
};

// Ações do RF19 no detalhe. Cada botão só existe quando o servidor diz que a ação é permitida; a tela não recalcula regra.
export function AcoesDaVisita({ visita, enviando, aoConfirmar, aoPedirReagendamento }: Props) {
  if (!visita.podeConfirmar && !visita.podePedirReagendamento) return null;
  return (
    <View style={local.acoes}>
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
