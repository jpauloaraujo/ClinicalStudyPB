import { useCallback, useEffect, useRef, useState } from 'react';
import { mensagemDaConsulta } from '@/utils/erros';

// Consulta de uma lista: carrega ao montar, e expõe tentar de novo (tela de erro) e puxar para atualizar. Uma falha
// depois de já haver dados mantém os dados e mostra o erro à parte.
export function useConsulta<T>(buscar: () => Promise<T>) {
  const [dados, setDados] = useState<T | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [atualizando, setAtualizando] = useState(false);
  const ativo = useRef(true);

  const carregar = useCallback((): Promise<void> => {
    return buscar()
      .then((resultado) => {
        if (!ativo.current) return;
        setDados(resultado);
        setErro(null);
      })
      .catch((falha) => {
        if (ativo.current) setErro(mensagemDaConsulta(falha));
      });
  }, [buscar]);

  useEffect(() => {
    ativo.current = true;
    void carregar();
    return () => {
      ativo.current = false;
    };
  }, [carregar]);

  const atualizar = useCallback(() => {
    setAtualizando(true);
    return carregar().finally(() => {
      if (ativo.current) setAtualizando(false);
    });
  }, [carregar]);

  return { dados, erro, atualizando, atualizar, tentarDeNovo: carregar };
}
