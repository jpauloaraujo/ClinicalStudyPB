// Datas da API no fuso do aparelho, em português (T117, RQ-T117-08). Montado à mão com os getters locais de `Date`,
// sem `Intl` nem `toLocaleString`: o Hermes de alguns aparelhos não traz o idioma pt-BR e o resultado mudaria.

const DIAS_ABREVIADOS = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'];
const DIAS_POR_EXTENSO = [
  'domingo',
  'segunda-feira',
  'terça-feira',
  'quarta-feira',
  'quinta-feira',
  'sexta-feira',
  'sábado',
];
const MESES = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
];

export const DATA_INVALIDA = '—';

function converter(iso: string | null | undefined): Date | null {
  if (!iso) return null;
  const data = new Date(iso);
  return Number.isNaN(data.getTime()) ? null : data;
}

const dois = (n: number) => String(n).padStart(2, '0');

/** Dia da semana abreviado ("ter"), no fuso do aparelho; data inválida devolve "—". */
export function diaDaSemana(iso: string | null | undefined): string {
  const data = converter(iso);
  return data ? DIAS_ABREVIADOS[data.getDay()] : DATA_INVALIDA;
}

/** "24/11/2026", no fuso do aparelho. */
export function formatarData(iso: string | null | undefined): string {
  const data = converter(iso);
  if (!data) return DATA_INVALIDA;
  return `${dois(data.getDate())}/${dois(data.getMonth() + 1)}/${data.getFullYear()}`;
}

/** "ter, 24/11 às 09:30", no fuso do aparelho. */
export function formatarDataHora(iso: string | null | undefined): string {
  const data = converter(iso);
  if (!data) return DATA_INVALIDA;
  return `${DIAS_ABREVIADOS[data.getDay()]}, ${dois(data.getDate())}/${dois(data.getMonth() + 1)} às ${dois(data.getHours())}:${dois(data.getMinutes())}`;
}

/** "terça-feira, 24 de novembro às 09:30": a forma lida pelo leitor de tela (RQ-T117-10). */
export function formatarDataHoraPorExtenso(iso: string | null | undefined): string {
  const data = converter(iso);
  if (!data) return 'data não informada';
  return `${DIAS_POR_EXTENSO[data.getDay()]}, ${data.getDate()} de ${MESES[data.getMonth()]} às ${dois(data.getHours())}:${dois(data.getMinutes())}`;
}

// ---- Data digitada pelo participante (T126, RQ-T126-03) ----

/** Mantém só os dígitos (até 8) e insere as barras: "10112026" vira "10/11/2026". */
export function mascararData(texto: string): string {
  const digitos = texto.replace(/\D/g, '').slice(0, 8);
  if (digitos.length <= 2) return digitos;
  if (digitos.length <= 4) return `${digitos.slice(0, 2)}/${digitos.slice(2)}`;
  return `${digitos.slice(0, 2)}/${digitos.slice(2, 4)}/${digitos.slice(4)}`;
}

export const MSG_DATA_FORMATO = 'Use o formato dd/mm/aaaa.';
export const MSG_DATA_INEXISTENTE = 'Essa data não existe.';
export const MSG_DATA_ANTERIOR_A_HOJE = 'A data não pode ser anterior a hoje.';

export type DataDigitada = { ok: true; iso: string | null } | { ok: false; erro: string };

/**
 * Converte "dd/mm/aaaa" em "aaaa-mm-dd". Campo vazio é válido (sem preferência, `iso: null`). Recusa formato
 * errado, dia inexistente (31/02) e dia anterior a hoje. "Hoje" é o do aparelho e vem por parâmetro, para os testes;
 * o servidor continua sendo a autoridade (fuso de Recife).
 */
export function converterDataDigitada(texto: string, hoje: Date = new Date()): DataDigitada {
  const limpo = texto.trim();
  if (limpo === '') return { ok: true, iso: null };
  const partes = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(limpo);
  if (!partes) return { ok: false, erro: MSG_DATA_FORMATO };
  const [dia, mes, ano] = [Number(partes[1]), Number(partes[2]), Number(partes[3])];
  const data = new Date(ano, mes - 1, dia);
  if (data.getFullYear() !== ano || data.getMonth() !== mes - 1 || data.getDate() !== dia) {
    return { ok: false, erro: MSG_DATA_INEXISTENTE };
  }
  const inicioDeHoje = new Date(hoje.getFullYear(), hoje.getMonth(), hoje.getDate());
  if (data < inicioDeHoje) return { ok: false, erro: MSG_DATA_ANTERIOR_A_HOJE };
  return { ok: true, iso: `${partes[3]}-${partes[2]}-${partes[1]}` };
}

/** "aaaa-mm-dd" (data sem hora, como a preferência do pedido) em "dd/mm/aaaa", sem passar por fuso. */
export function formatarDataSimples(data: string | null | undefined): string {
  const partes = data ? /^(\d{4})-(\d{2})-(\d{2})/.exec(data) : null;
  return partes ? `${partes[3]}/${partes[2]}/${partes[1]}` : DATA_INVALIDA;
}
