import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { Text } from 'react-native';
import { solicitacoesApi } from '@/api/solicitacoes';
import { EstadoVazio } from '@/components/EstadoVazio';
import { FormularioReagendamento, type DadosDoPedido } from '@/components/FormularioReagendamento';
import { Botao, Tela, estilos } from '@/components/ui';
import { useEnvio } from '@/hooks/useEnvio';
import { publicarAviso } from '@/utils/avisos';
import { formatarDataHora } from '@/utils/datas';
import { MSG_PEDIDO_ENVIADO, erroDeCampo, mensagemDaSolicitacao } from '@/utils/solicitacoes';
import { TEXTO_VISITA_NAO_ENCONTRADA, lerVisita } from './[visitaId]';

type Erros = { motivo: string | null; dataPreferida: string | null; geral: string | null };
const SEM_ERROS: Erros = { motivo: null, dataPreferida: null, geral: null };

// Pedido de reagendamento (RQ-T126-03 e 04). No sucesso deixa o aviso e volta ao detalhe, que recarrega a visita
// quando o foco retorna; o selo "Reagendamento solicitado" vem do servidor, não do aviso.
export default function ReagendarScreen() {
  const router = useRouter();
  const { visita: bruto } = useLocalSearchParams<{ visita?: string }>();
  const visita = lerVisita(bruto);
  const { enviando, executar } = useEnvio();
  const [erros, setErros] = useState<Erros>(SEM_ERROS);

  const voltar = () => (router.canGoBack() ? router.back() : router.replace('/visitas'));

  if (!visita) {
    return (
      <Tela titulo="Pedir reagendamento">
        <EstadoVazio titulo={TEXTO_VISITA_NAO_ENCONTRADA} />
        <Botao rotulo="Voltar" onPress={voltar} variante="secundario" />
      </Tela>
    );
  }

  const enviar = async ({ motivo, dataPreferida }: DadosDoPedido) => {
    setErros(SEM_ERROS);
    const resultado = await executar(() =>
      solicitacoesApi.pedirReagendamento(visita.id, { motivo, ...(dataPreferida ? { dataPreferida } : {}) }),
    );
    if (!resultado) return;
    if (resultado.ok) {
      publicarAviso(MSG_PEDIDO_ENVIADO);
      voltar();
      return;
    }
    const doCampo = erroDeCampo(resultado.erro);
    setErros(
      doCampo
        ? { ...SEM_ERROS, [doCampo.campo]: doCampo.mensagem }
        : { ...SEM_ERROS, geral: mensagemDaSolicitacao(resultado.erro) },
    );
  };

  return (
    <Tela titulo="Pedir reagendamento">
      <Text style={estilos.textoSuave}>
        {visita.visitaNome} · {formatarDataHora(visita.dataHora)}
      </Text>
      {erros.geral ? (
        <Text style={estilos.erro} accessibilityRole="alert" testID="erro-pedido">
          {erros.geral}
        </Text>
      ) : null}
      <FormularioReagendamento
        aoEnviar={(dados) => void enviar(dados)}
        enviando={enviando}
        erroMotivo={erros.motivo}
        erroData={erros.dataPreferida}
      />
    </Tela>
  );
}
