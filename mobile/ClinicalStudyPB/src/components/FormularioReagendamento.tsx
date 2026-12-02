import { useState } from 'react';
import { StyleSheet, Text, TextInput, View } from 'react-native';
import { converterDataDigitada, mascararData } from '@/utils/datas';
import { MSG_MOTIVO_OBRIGATORIO } from '@/utils/solicitacoes';
import { cores, espaco } from './tema';
import { Botao, estilos } from './ui';

export const MOTIVO_MINIMO = 5;
export const MOTIVO_MAXIMO = 500;
const TAMANHO_DATA_COMPLETA = 10;

export type DadosDoPedido = { motivo: string; dataPreferida: string | null };

type Props = {
  aoEnviar: (dados: DadosDoPedido) => void;
  enviando: boolean;
  /** Erros de campo devolvidos pelo servidor (400). */
  erroMotivo?: string | null;
  erroData?: string | null;
};

// Formulário do pedido de reagendamento (RQ-T126-03): motivo obrigatório e preferência de data opcional. A validação
// daqui só evita uma chamada inútil; o servidor continua sendo a autoridade.
export function FormularioReagendamento({ aoEnviar, enviando, erroMotivo, erroData }: Props) {
  const [motivo, setMotivo] = useState('');
  const [data, setData] = useState('');
  const [tentou, setTentou] = useState(false);

  const motivoAparado = motivo.trim();
  const motivoValido = motivoAparado.length >= MOTIVO_MINIMO && motivoAparado.length <= MOTIVO_MAXIMO;
  const conversao = converterDataDigitada(data);
  const erroLocalDaData = !conversao.ok && (tentou || data.length === TAMANHO_DATA_COMPLETA) ? conversao.erro : null;
  const mensagemMotivo = erroMotivo ?? (tentou && !motivoValido ? MSG_MOTIVO_OBRIGATORIO : null);
  const mensagemData = erroData ?? erroLocalDaData;

  const enviar = () => {
    setTentou(true);
    if (!motivoValido || !conversao.ok) return;
    aoEnviar({ motivo: motivoAparado, dataPreferida: conversao.iso });
  };

  return (
    <View style={local.formulario}>
      <View style={local.campo}>
        <Text style={local.rotulo}>Motivo do pedido</Text>
        <TextInput
          testID="campo-motivo"
          accessibilityLabel="Motivo do pedido"
          style={[estilos.campo, local.motivo]}
          value={motivo}
          onChangeText={setMotivo}
          multiline
          maxLength={MOTIVO_MAXIMO}
          editable={!enviando}
          placeholder="Conte por que precisa reagendar"
          placeholderTextColor={cores.textoSuave}
        />
        <Text style={estilos.textoSuave} testID="contador-motivo">
          {motivo.length}/{MOTIVO_MAXIMO}
        </Text>
        {mensagemMotivo ? (
          <Text style={estilos.erro} accessibilityRole="alert" testID="erro-motivo">
            {mensagemMotivo}
          </Text>
        ) : null}
      </View>

      <View style={local.campo}>
        <Text style={local.rotulo}>Data preferida (opcional)</Text>
        <TextInput
          testID="campo-data-preferida"
          accessibilityLabel="Data preferida, no formato dia, mês e ano"
          style={estilos.campo}
          value={data}
          onChangeText={(texto) => setData(mascararData(texto))}
          keyboardType="number-pad"
          maxLength={TAMANHO_DATA_COMPLETA}
          editable={!enviando}
          placeholder="dd/mm/aaaa"
          placeholderTextColor={cores.textoSuave}
        />
        {mensagemData ? (
          <Text style={estilos.erro} accessibilityRole="alert" testID="erro-data-preferida">
            {mensagemData}
          </Text>
        ) : null}
      </View>

      <Botao
        rotulo={enviando ? 'Enviando…' : 'Enviar pedido'}
        testID="botao-enviar-pedido"
        desabilitado={enviando || !motivoValido}
        onPress={enviar}
      />
    </View>
  );
}

const local = StyleSheet.create({
  formulario: { gap: espaco[4] },
  campo: { gap: espaco[1] },
  rotulo: { fontSize: 14, fontWeight: '600', color: cores.textoSuave },
  motivo: { minHeight: 96, paddingVertical: espaco[3], textAlignVertical: 'top' },
});
