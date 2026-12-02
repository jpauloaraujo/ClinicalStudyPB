import { StyleSheet, View } from 'react-native';
import type { MinhaVisita } from '@/api/visitas';
import { selosDaVisita } from '@/utils/solicitacoes';
import { Selo } from './Selo';
import { espaco } from './tema';

// Selos do RF19 da visita (presença confirmada, reagendamento solicitado). Quem decide quais existem é `selosDaVisita`.
export function SelosDaVisita({ visita }: { visita: MinhaVisita }) {
  const selos = selosDaVisita(visita);
  if (selos.length === 0) return null;
  return (
    <View style={local.linha}>
      {selos.map((selo) => (
        <View key={selo.id} testID={`selo-${selo.id}`}>
          <Selo rotulo={selo.rotulo} tom={selo.tom} />
        </View>
      ))}
    </View>
  );
}

const local = StyleSheet.create({
  linha: { flexDirection: 'row', flexWrap: 'wrap', gap: espaco[2] },
});
