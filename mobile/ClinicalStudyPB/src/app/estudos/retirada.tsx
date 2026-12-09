import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { solicitacoesApi } from '@/api/solicitacoes';
import { EstadoVazio } from '@/components/EstadoVazio';
import { cores, espaco } from '@/components/tema';
import { Botao, Cartao, Tela, estilos } from '@/components/ui';
import { useEnvio } from '@/hooks/useEnvio';
import { publicarAviso } from '@/utils/avisos';
import { EFEITOS_DA_RETIRADA, MSG_RETIRADA_ENVIADA, erroDeCampo, mensagemDaSolicitacao } from '@/utils/solicitacoes';

export const TEXTO_ESTUDO_NAO_INFORMADO = 'Estudo não encontrado.';
export const MOTIVO_MAXIMO_RETIRADA = 500;

type Passo = 'formulario' | 'confirmacao';

// Pedido de retirada voluntária (RF20; RQ-T139-02 a 05 e 10). O participante lê os efeitos, marca a ciência (obrigatória),
// pode contar o motivo (opcional) e confirma em um segundo passo. No sucesso deixa o aviso e volta ao detalhe, que recarrega
// o estudo quando o foco retorna: o "Retirada solicitada em ..." vem do servidor, não do aviso. Quem decide o que é
// permitido é o servidor (códigos 409/400); o texto não pressiona o participante a desistir nem a continuar.
export default function RetiradaScreen() {
  const router = useRouter();
  const { estudoId, titulo } = useLocalSearchParams<{ estudoId?: string; titulo?: string }>();
  const { enviando, executar } = useEnvio();
  const [passo, setPasso] = useState<Passo>('formulario');
  const [ciente, setCiente] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [erroMotivo, setErroMotivo] = useState<string | null>(null);
  const [erroGeral, setErroGeral] = useState<string | null>(null);

  const voltar = () =>
    router.canGoBack()
      ? router.back()
      : router.replace(estudoId ? { pathname: '/estudos/[estudoId]', params: { estudoId } } : '/estudos');

  if (!estudoId) {
    return (
      <Tela titulo="Solicitar retirada">
        <EstadoVazio titulo={TEXTO_ESTUDO_NAO_INFORMADO} />
        <Botao rotulo="Voltar" onPress={voltar} variante="secundario" />
      </Tela>
    );
  }

  const motivoAparado = motivo.trim();

  const enviar = async () => {
    setErroMotivo(null);
    setErroGeral(null);
    const resultado = await executar(() =>
      solicitacoesApi.pedirRetirada(estudoId, {
        cienteDosEfeitos: true,
        ...(motivoAparado ? { motivo: motivoAparado } : {}),
      }),
    );
    if (!resultado) return;
    if (resultado.ok) {
      publicarAviso(MSG_RETIRADA_ENVIADA);
      voltar();
      return;
    }
    // o erro aparece no formulário, onde o participante pode corrigir ou desistir de enviar
    setPasso('formulario');
    const doCampo = erroDeCampo(resultado.erro);
    if (doCampo?.campo === 'motivo') {
      setErroMotivo(doCampo.mensagem);
    } else {
      setErroGeral(mensagemDaSolicitacao(resultado.erro));
    }
  };

  if (passo === 'confirmacao') {
    return (
      <Tela titulo="Confirmar pedido de retirada">
        <Cartao>
          <Text style={estilos.texto} testID="texto-confirmacao-retirada">
            Você vai pedir a retirada do estudo{titulo ? ` "${titulo}"` : ''}. O coordenador vai analisar o pedido.
          </Text>
          {motivoAparado ? (
            <View style={local.campo}>
              <Text style={local.rotulo}>Motivo informado</Text>
              <Text style={estilos.texto}>{motivoAparado}</Text>
            </View>
          ) : null}
        </Cartao>
        <Botao
          rotulo={enviando ? 'Enviando…' : 'Confirmar pedido de retirada'}
          testID="botao-confirmar-retirada"
          desabilitado={enviando}
          onPress={() => void enviar()}
        />
        <Botao
          rotulo="Voltar"
          testID="botao-voltar-retirada"
          variante="secundario"
          desabilitado={enviando}
          onPress={() => setPasso('formulario')}
        />
      </Tela>
    );
  }

  return (
    <Tela titulo="Solicitar retirada">
      {titulo ? <Text style={estilos.textoSuave}>{titulo}</Text> : null}
      <Cartao>
        <Text style={estilos.etiqueta}>O que acontece com o pedido</Text>
        {EFEITOS_DA_RETIRADA.map((efeito) => (
          <Text key={efeito} style={estilos.texto}>
            • {efeito}
          </Text>
        ))}
      </Cartao>

      {erroGeral ? (
        <Text style={estilos.erro} accessibilityRole="alert" testID="erro-retirada">
          {erroGeral}
        </Text>
      ) : null}

      <Pressable
        testID="caixa-ciencia"
        accessibilityRole="checkbox"
        accessibilityState={{ checked: ciente }}
        accessibilityLabel="Entendo os efeitos da retirada do estudo"
        onPress={() => setCiente((atual) => !atual)}
        style={local.ciencia}
      >
        <View style={[local.caixa, ciente && local.caixaMarcada]}>
          {ciente ? <Text style={local.marca}>✓</Text> : null}
        </View>
        <Text style={[estilos.texto, local.textoCiencia]}>Entendo os efeitos da retirada do estudo.</Text>
      </Pressable>

      <View style={local.campo}>
        <Text style={local.rotulo}>Motivo (opcional)</Text>
        <TextInput
          testID="campo-motivo-retirada"
          accessibilityLabel="Motivo da retirada (opcional)"
          style={[estilos.campo, local.motivo]}
          value={motivo}
          onChangeText={setMotivo}
          multiline
          maxLength={MOTIVO_MAXIMO_RETIRADA}
          editable={!enviando}
          placeholder="Se quiser, conte o motivo"
          placeholderTextColor={cores.textoSuave}
        />
        <Text style={estilos.textoSuave} testID="contador-motivo-retirada">
          {motivo.length}/{MOTIVO_MAXIMO_RETIRADA}
        </Text>
        {erroMotivo ? (
          <Text style={estilos.erro} accessibilityRole="alert" testID="erro-motivo-retirada">
            {erroMotivo}
          </Text>
        ) : null}
      </View>

      <Botao
        rotulo="Enviar pedido de retirada"
        testID="botao-enviar-retirada"
        desabilitado={!ciente || enviando}
        onPress={() => setPasso('confirmacao')}
      />
      <Botao rotulo="Cancelar" testID="botao-cancelar-retirada" variante="secundario" onPress={voltar} />
    </Tela>
  );
}

const local = StyleSheet.create({
  campo: { gap: espaco[1] },
  rotulo: { fontSize: 14, fontWeight: '600', color: cores.textoSuave },
  motivo: { minHeight: 96, paddingVertical: espaco[3], textAlignVertical: 'top' },
  ciencia: { flexDirection: 'row', alignItems: 'center', gap: espaco[3], minHeight: 48 },
  caixa: {
    width: 24,
    height: 24,
    borderRadius: 4,
    borderWidth: 2,
    borderColor: cores.primaria,
    alignItems: 'center',
    justifyContent: 'center',
  },
  caixaMarcada: { backgroundColor: cores.primaria },
  marca: { color: '#FFFFFF', fontSize: 16, fontWeight: '700' },
  textoCiencia: { flex: 1 },
});
