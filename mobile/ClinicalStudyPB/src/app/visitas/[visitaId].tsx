import { useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { solicitacoesApi } from '@/api/solicitacoes';
import type { MinhaVisita } from '@/api/visitas';
import { AcoesDaVisita } from '@/components/AcoesDaVisita';
import { EstadoVazio } from '@/components/EstadoVazio';
import { Selo } from '@/components/Selo';
import { SelosDaVisita } from '@/components/SelosDaVisita';
import { cores, espaco } from '@/components/tema';
import { Botao, Cartao, Tela, estilos } from '@/components/ui';
import { useEnvio } from '@/hooks/useEnvio';
import { useVisitaAtual } from '@/hooks/useVisitaAtual';
import { formatarDataHora } from '@/utils/datas';
import {
  MSG_VISITA_FORA_DAS_PROXIMAS,
  mensagemDaSolicitacao,
  situacaoMudou,
  textoPresencaConfirmada,
} from '@/utils/solicitacoes';
import { rotuloSituacaoVisita, tomSituacaoVisita } from '@/utils/visitas';

export const TEXTO_VISITA_NAO_ENCONTRADA = 'Visita não encontrada.';

// Lê a visita passada pela navegação (o cartão); link direto, sem dados ou dados ilegíveis resultam em null
export function lerVisita(bruto: string | string[] | undefined): MinhaVisita | null {
  const texto = Array.isArray(bruto) ? bruto[0] : bruto;
  if (!texto) return null;
  try {
    const dados = JSON.parse(texto) as Partial<MinhaVisita>;
    return dados && typeof dados.id === 'string' && typeof dados.visitaNome === 'string' ? (dados as MinhaVisita) : null;
  } catch {
    return null;
  }
}

// M07 Detalhe da visita: dados do cartão e as ações do RF19 (confirmar presença e pedir reagendamento). O estado
// mostrado é o de `useVisitaAtual`, nunca o JSON do parâmetro depois de uma ação.
export default function DetalheVisitaScreen() {
  const router = useRouter();
  const { visita: bruto } = useLocalSearchParams<{ visita?: string }>();
  const { visita, foraDasProximas, aviso, recarregar, substituir, definirAviso } = useVisitaAtual(lerVisita(bruto));
  const { enviando, executar } = useEnvio();
  const [erroDaAcao, setErroDaAcao] = useState<string | null>(null);

  const voltar = () => (router.canGoBack() ? router.back() : router.replace('/visitas'));

  if (!visita) {
    return (
      <Tela titulo="Visita">
        <EstadoVazio titulo={TEXTO_VISITA_NAO_ENCONTRADA} />
        <Botao rotulo="Voltar" onPress={voltar} variante="secundario" />
      </Tela>
    );
  }

  const confirmar = async () => {
    setErroDaAcao(null);
    definirAviso(null);
    const resultado = await executar(() => solicitacoesApi.confirmar(visita.id));
    if (!resultado) return;
    if (resultado.ok) {
      substituir(resultado.valor);
      return;
    }
    setErroDaAcao(mensagemDaSolicitacao(resultado.erro));
    // a situação mudou (409/404): a visita da tela está velha
    if (situacaoMudou(resultado.erro)) void recarregar();
  };

  const pedirReagendamento = () => {
    setErroDaAcao(null);
    router.push({ pathname: '/visitas/reagendar', params: { visitaId: visita.id, visita: JSON.stringify(visita) } });
  };

  const presenca = textoPresencaConfirmada(visita);

  return (
    <Tela titulo={visita.visitaNome}>
      {aviso ? (
        <Text style={local.aviso} accessibilityRole="alert" testID="aviso-visita">
          {aviso}
        </Text>
      ) : null}
      <Cartao>
        <Selo rotulo={rotuloSituacaoVisita(visita.situacao)} tom={tomSituacaoVisita(visita.situacao)} />
        <SelosDaVisita visita={visita} />
        <Campo rotulo="Data e hora" valor={formatarDataHora(visita.dataHora)} />
        <Campo rotulo="Estudo" valor={visita.estudoTitulo} />
        {presenca ? <Campo rotulo="Presença" valor={presenca} testID="texto-presenca-confirmada" /> : null}
        {visita.situacao === 'CANCELADA' && visita.motivo ? <Campo rotulo="Motivo" valor={visita.motivo} /> : null}
        <View style={local.atividades}>
          <Text style={local.rotulo}>Atividades previstas</Text>
          {visita.atividades.length > 0 ? (
            visita.atividades.map((atividade, indice) => (
              <Text key={`${indice}-${atividade}`} style={estilos.texto}>
                • {atividade}
              </Text>
            ))
          ) : (
            <Text style={estilos.textoSuave}>Nenhuma atividade prevista.</Text>
          )}
        </View>
      </Cartao>
      {erroDaAcao ? (
        <Text style={estilos.erro} accessibilityRole="alert" testID="erro-acao">
          {erroDaAcao}
        </Text>
      ) : null}
      {foraDasProximas ? (
        <Text style={estilos.textoSuave} testID="aviso-fora-das-proximas">
          {MSG_VISITA_FORA_DAS_PROXIMAS}
        </Text>
      ) : (
        <AcoesDaVisita
          visita={visita}
          enviando={enviando}
          aoConfirmar={() => void confirmar()}
          aoPedirReagendamento={pedirReagendamento}
        />
      )}
      <Botao rotulo="Voltar" onPress={voltar} variante="secundario" />
    </Tela>
  );
}

function Campo({ rotulo, valor, testID }: { rotulo: string; valor: string; testID?: string }) {
  return (
    <View style={local.campo} accessible accessibilityLabel={`${rotulo}: ${valor}`} testID={testID}>
      <Text style={local.rotulo}>{rotulo}</Text>
      <Text style={estilos.texto}>{valor}</Text>
    </View>
  );
}

const local = StyleSheet.create({
  campo: { gap: espaco[1] },
  atividades: { gap: espaco[1] },
  rotulo: { fontSize: 14, fontWeight: '600', color: cores.textoSuave },
  aviso: {
    color: cores.sucesso,
    backgroundColor: cores.sucessoFundo,
    borderColor: cores.sucesso,
    borderWidth: 1,
    borderRadius: 8,
    padding: espaco[3],
    fontSize: 15,
  },
});
