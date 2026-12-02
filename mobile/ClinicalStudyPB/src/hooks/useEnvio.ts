import { useCallback, useEffect, useRef, useState } from 'react';

export type ResultadoEnvio<T> = { ok: true; valor: T } | { ok: false; erro: unknown };

// Estado de uma ação enviada à API (confirmar, pedir...). Ignora o toque duplo: enquanto uma ação está em andamento,
// outra chamada devolve `null` sem enviar nada. Nunca lança: a falha volta no resultado, para a tela decidir o texto.
export function useEnvio() {
  const [enviando, setEnviando] = useState(false);
  const emAndamento = useRef(false);
  const ativo = useRef(true);

  useEffect(() => {
    ativo.current = true;
    return () => {
      ativo.current = false;
    };
  }, []);

  const executar = useCallback(async <T,>(acao: () => Promise<T>): Promise<ResultadoEnvio<T> | null> => {
    if (emAndamento.current) return null;
    emAndamento.current = true;
    setEnviando(true);
    try {
      return { ok: true, valor: await acao() };
    } catch (erro) {
      return { ok: false, erro };
    } finally {
      emAndamento.current = false;
      if (ativo.current) setEnviando(false);
    }
  }, []);

  return { enviando, executar };
}
