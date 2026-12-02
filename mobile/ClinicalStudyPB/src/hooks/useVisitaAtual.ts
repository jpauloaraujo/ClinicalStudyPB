import { useFocusEffect } from 'expo-router';
import { useCallback, useEffect, useRef, useState } from 'react';
import { visitasApi, type MinhaVisita } from '@/api/visitas';
import { consumirAviso } from '@/utils/avisos';

// A visita do detalhe chega pelo parâmetro de rota (JSON do cartão) e fica velha depois de uma ação. Este hook guarda
// a versão atual: começa com a do parâmetro, é substituída pela resposta de uma ação e é recarregada das próximas
// quando o foco volta (a primeira vez não conta) ou quando o servidor recusa por conflito.
export function useVisitaAtual(inicial: MinhaVisita | null) {
  const [visita, setVisita] = useState<MinhaVisita | null>(inicial);
  const [foraDasProximas, setForaDasProximas] = useState(false);
  const [aviso, setAviso] = useState<string | null>(null);
  const primeiroFoco = useRef(true);
  const ativo = useRef(true);
  const id = inicial?.id ?? null;

  useEffect(() => {
    ativo.current = true;
    return () => {
      ativo.current = false;
    };
  }, []);

  const recarregar = useCallback(async () => {
    if (!id) return;
    try {
      const proximas = await visitasApi.proximas();
      if (!ativo.current) return;
      const atual = proximas.find((item) => item.id === id);
      if (atual) {
        setVisita(atual);
        setForaDasProximas(false);
      } else {
        // ganhou desfecho ou saiu das próximas: mantém o último estado conhecido, sem ações
        setForaDasProximas(true);
      }
    } catch {
      // sem rede: fica com o que já está na tela
    }
  }, [id]);

  useFocusEffect(
    useCallback(() => {
      if (primeiroFoco.current) {
        primeiroFoco.current = false;
        return;
      }
      const recebido = consumirAviso();
      if (recebido) setAviso(recebido);
      void recarregar();
    }, [recarregar]),
  );

  return { visita, foraDasProximas, aviso, recarregar, substituir: setVisita, definirAviso: setAviso };
}
