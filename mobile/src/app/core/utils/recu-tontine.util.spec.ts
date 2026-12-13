import { buildTontineReceiptLines, COLS, formatAmount, padRow, TontineReceiptModel, wrapText } from './recu-tontine.util';

const model = (overrides: Partial<TontineReceiptModel> = {}): TontineReceiptModel => ({
  title: 'RECU DE COMMANDE',
  reference: 'LIV-2026-12-EDF79B41',
  date: '01/12/2026',
  time: '15:47',
  status: 'Commande',
  extraDateLabel: 'Livraison prevue',
  extraDate: '07/12/2026',
  memberName: 'Sossou Koko',
  memberPhone: '92643273',
  commercial: 'COM005',
  items: [
    { name: 'Riz AZAN 5Kg', quantity: 3 },
    { name: 'Spaghetti Bonita petit grain', quantity: 10 }
  ],
  showUnitPrice: false,
  netContribution: 30150,
  totalAmount: 30100,
  delivered: false,
  authenticityCode: 'ELY-AEA0-584B',
  ...overrides
});

describe('recu-tontine util', () => {
  it('formats amounts with plain spaces', () => {
    expect(formatAmount(30150)).toBe('30 150');
    expect(formatAmount(50)).toBe('50');
    expect(formatAmount(1234.5)).toBe('1 234,50');
  });

  it('aligns the right column on the full width', () => {
    expect(padRow('Total articles', '37')).toHaveSize(COLS);
    expect(padRow('A'.repeat(40), 'x3')).toHaveSize(COLS);
  });

  it('wraps long words and sentences', () => {
    expect(wrapText('SPAGHETTI BONITA PETIT GRAIN', 20)).toEqual(['SPAGHETTI BONITA', 'PETIT GRAIN']);
  });

  it('never exceeds the ticket width (double size lines count twice)', () => {
    for (const line of buildTontineReceiptLines(model())) {
      expect(line.text.length * (line.big ? 2 : 1)).toBeLessThanOrEqual(COLS);
    }
  });

  it('prints quantity at the end of each article line and the total of articles', () => {
    const texts = buildTontineReceiptLines(model()).map(l => l.text);
    expect(texts).toContain(padRow('RIZ AZAN 5KG', 'x3'));
    expect(texts).toContain(padRow('SPAGHETTI BONITA PETIT GRAIN', 'x10'));
    expect(texts).toContain(padRow('Total articles', '13'));
  });

  it('puts the refundable balance in big characters', () => {
    const lines = buildTontineReceiptLines(model());
    const big = lines.find(l => l.big && l.text.includes('50 F'));
    expect(big).toBeDefined();
    expect(lines.map(l => l.text).some(t => t.includes('RELIQUAT A RESTITUER'))).toBeTrue();
  });

  it('strips accents', () => {
    const texts = buildTontineReceiptLines(model({ memberName: 'Élodie Agbéké' })).map(l => l.text);
    expect(texts).toContain('ELODIE AGBEKE');
  });
});
