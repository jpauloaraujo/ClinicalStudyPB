// Mock compartilhado do expo-router para os testes de tela (T126):
//   jest.mock('expo-router', () => require('@/test/expo-router'));
// Controla navegação, parâmetros e o foco da tela (`simularFoco`, dentro de `act`).
import { useEffect } from 'react';

export const roteador = {
  push: jest.fn(),
  back: jest.fn(),
  replace: jest.fn(),
  setParams: jest.fn(),
  canGoBack: jest.fn(() => true),
};

let parametros: Record<string, string | undefined> = {};
const efeitosDeFoco = new Set<() => void>();

export const useRouter = () => roteador;
export const useLocalSearchParams = () => parametros;

export function useFocusEffect(efeito: () => void | (() => void)) {
  useEffect(() => {
    const ativar = () => efeito();
    efeitosDeFoco.add(ativar);
    const limpar = efeito();
    return () => {
      efeitosDeFoco.delete(ativar);
      if (typeof limpar === 'function') limpar();
    };
  }, [efeito]);
}

export function definirParametros(novos: Record<string, string | undefined>) {
  parametros = novos;
}

/** Dispara de novo os efeitos de foco, como ao voltar para a tela. Chamar dentro de `await act(async () => ...)`. */
export function simularFoco() {
  efeitosDeFoco.forEach((ativar) => ativar());
}

export function reiniciarNavegacao() {
  Object.values(roteador).forEach((mock) => mock.mockClear());
  roteador.canGoBack.mockReturnValue(true);
  parametros = {};
  efeitosDeFoco.clear();
}
