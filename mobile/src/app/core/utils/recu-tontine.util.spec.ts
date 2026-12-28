import { COLS, buildTontineReceiptLines, padRow } from './recu-tontine.util';

describe('reçu tontine à colonnes fixes', () => {
  it('garde chaque ligne dans la largeur du ticket', () => {
    const lines = buildTontineReceiptLines({
      companyName: 'AMENOUVEVE-YAVEH',
      title: 'RECU DE COMMANDE',
      reference: 'LIV-1',
      date: '28/12/2026',
      status: 'En attente',
      memberName: 'Afi Mensah',
      commercial: 'COM020',
      items: [{ name: 'Riz parfume - Riz 25 kg tres long pour le ticket', quantity: 2, unitPrice: 15000, totalPrice: 30000 }],
      showUnitPrice: true,
      netContribution: 20000,
      totalAmount: 30000,
      delivered: false,
      authenticityCode: 'ELY-ABCD-1234'
    });
    expect(lines.every(line => line.text.length <= COLS)).toBe(true);
    expect(lines.some(line => line.text.includes('RIZ PARFUME'))).toBe(true);
    expect(lines.some(line => line.text.includes('RESTE A PAYER'))).toBe(true);
    expect(lines.some(line => line.text.includes('ELY-ABCD-1234'))).toBe(true);
  });

  it('aligne le montant à droite', () => {
    expect(padRow('TOTAL', '1 000 F').length).toBe(COLS);
    expect(padRow('TOTAL', '1 000 F').endsWith('1 000 F')).toBe(true);
  });
});
