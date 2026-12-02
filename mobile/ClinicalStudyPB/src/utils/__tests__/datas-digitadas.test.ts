import {
  DATA_INVALIDA,
  MSG_DATA_ANTERIOR_A_HOJE,
  MSG_DATA_FORMATO,
  MSG_DATA_INEXISTENTE,
  converterDataDigitada,
  formatarDataSimples,
  mascararData,
} from '@/utils/datas';

describe('data digitada pelo participante (T126, RQ-03)', () => {
  // "hoje" fixo: terça, 24/11/2026, 15h (fuso do aparelho)
  const hoje = new Date(2026, 10, 24, 15, 0, 0);

  it('mascararData mantém só dígitos, insere as barras e corta em 8 dígitos', () => {
    expect(mascararData('')).toBe('');
    expect(mascararData('1')).toBe('1');
    expect(mascararData('10')).toBe('10');
    expect(mascararData('101')).toBe('10/1');
    expect(mascararData('1011')).toBe('10/11');
    expect(mascararData('10112')).toBe('10/11/2');
    expect(mascararData('10112026')).toBe('10/11/2026');
    expect(mascararData('10/11/2026999')).toBe('10/11/2026');
    expect(mascararData('ab1c0')).toBe('10');
  });

  it('campo vazio ou em branco é válido e significa sem preferência', () => {
    expect(converterDataDigitada('', hoje)).toEqual({ ok: true, iso: null });
    expect(converterDataDigitada('   ', hoje)).toEqual({ ok: true, iso: null });
  });

  it('data válida vira aaaa-mm-dd; hoje e dias futuros passam', () => {
    expect(converterDataDigitada('24/11/2026', hoje)).toEqual({ ok: true, iso: '2026-11-24' });
    expect(converterDataDigitada('25/11/2026', hoje)).toEqual({ ok: true, iso: '2026-11-25' });
    expect(converterDataDigitada('01/01/2027', hoje)).toEqual({ ok: true, iso: '2027-01-01' });
  });

  it('29/02 vale só em ano bissexto', () => {
    expect(converterDataDigitada('29/02/2028', hoje)).toEqual({ ok: true, iso: '2028-02-29' });
    expect(converterDataDigitada('29/02/2027', hoje)).toEqual({ ok: false, erro: MSG_DATA_INEXISTENTE });
  });

  it.each(['1/1/2027', '10/11/26', '10-11-2026', '2026-11-30', '10/11', 'abc'])(
    'formato errado "%s" é recusado',
    (texto) => {
      expect(converterDataDigitada(texto, hoje)).toEqual({ ok: false, erro: MSG_DATA_FORMATO });
    },
  );

  it.each(['31/02/2027', '32/01/2027', '10/13/2027', '00/01/2027', '10/00/2027'])(
    'data inexistente "%s" é recusada',
    (texto) => {
      expect(converterDataDigitada(texto, hoje)).toEqual({ ok: false, erro: MSG_DATA_INEXISTENTE });
    },
  );

  it('dia anterior a hoje é recusado, inclusive ontem', () => {
    expect(converterDataDigitada('23/11/2026', hoje)).toEqual({ ok: false, erro: MSG_DATA_ANTERIOR_A_HOJE });
    expect(converterDataDigitada('01/01/2020', hoje)).toEqual({ ok: false, erro: MSG_DATA_ANTERIOR_A_HOJE });
  });

  it('a hora do dia não importa: hoje às 00:00 e às 23:59 aceitam a data de hoje', () => {
    expect(converterDataDigitada('24/11/2026', new Date(2026, 10, 24, 0, 0, 0)).ok).toBe(true);
    expect(converterDataDigitada('24/11/2026', new Date(2026, 10, 24, 23, 59, 59)).ok).toBe(true);
  });

  it('formatarDataSimples converte aaaa-mm-dd sem passar por fuso', () => {
    expect(formatarDataSimples('2026-11-02')).toBe('02/11/2026');
    expect(formatarDataSimples(null)).toBe(DATA_INVALIDA);
    expect(formatarDataSimples('lixo')).toBe(DATA_INVALIDA);
  });
});
