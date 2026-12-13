import { PrintableTontineOrder, PrintingService, computeRecoveryReceiptBalances, formatClientDisplayName } from './printing.service';
import { Distribution } from '../../models/distribution.model';

describe('formatClientDisplayName', () => {
  it('retourne fullName quand il est renseigné', () => {
    expect(formatClientDisplayName({ fullName: 'Jean Dupont', firstname: null, lastname: null })).toBe('Jean Dupont');
  });

  it('retourne prénom + nom quand fullName est absent', () => {
    expect(formatClientDisplayName({ fullName: null, firstname: 'Jean', lastname: 'Dupont' })).toBe('Jean Dupont');
  });

  it('évite d’afficher "null" quand seul fullName est disponible en base', () => {
    expect(formatClientDisplayName({ fullName: 'Marie Koffi', firstname: null, lastname: null })).not.toContain('null');
  });

  it('retourne "Client" si aucune information exploitable', () => {
    expect(formatClientDisplayName(null)).toBe('Client');
    expect(formatClientDisplayName({ fullName: null, firstname: null, lastname: null })).toBe('Client');
  });
});

describe('computeRecoveryReceiptBalances', () => {  const baseDistribution = {
    totalAmount: 14200,
    advance: 200,
    paidAmount: 200,
    remainingAmount: 14000,
  } as Distribution;

  it('calcule les soldes quand la distribution n’est pas encore mise à jour après le recouvrement', () => {
    const balances = computeRecoveryReceiptBalances(baseDistribution, 2000);

    expect(balances.previousRemainingAmount).toBe(14000);
    expect(balances.newRemainingAmount).toBe(12000);
  });

  it('calcule les soldes quand la distribution reflète déjà le recouvrement', () => {
    const updatedDistribution = {
      ...baseDistribution,
      paidAmount: 2200,
      remainingAmount: 12000,
    } as Distribution;

    const balances = computeRecoveryReceiptBalances(updatedDistribution, 2000);

    expect(balances.previousRemainingAmount).toBe(14000);
    expect(balances.newRemainingAmount).toBe(12000);
  });
});

describe('PrintingService tontine order ticket', () => {
  const service = new PrintingService({ cashSnapshot: false, receiptSnapshot: false } as any);
  const order = (overrides: Partial<PrintableTontineOrder> = {}): PrintableTontineOrder => ({
    reference: 'LIV-1',
    status: 'PENDING',
    totalAmount: 55000,
    items: [],
    ...overrides
  });
  const html = (o: PrintableTontineOrder): string => (service as any).generateTontineOrderReceiptHTML(o);

  it('prints the net balance and the amount still to pay', () => {
    const ticket = html(order({ netContribution: 40000 }));
    expect(ticket).toMatch(/Solde net cotise\s+40 000 F/);
    expect(ticket).toContain('RESTE A PAYER');
    expect(ticket).not.toContain('RELIQUAT');
  });

  it('prints the balance to refund when the order is below the balance', () => {
    const ticket = html(order({ netContribution: 60000, totalAmount: 45500 }));
    expect(ticket).toContain('RELIQUAT A RESTITUER');
    expect(ticket).toContain('14 500 F');
    expect(ticket).not.toContain('RESTE A PAYER');
  });

  it('prints contributed, used and remaining totals once delivered', () => {
    const ticket = html(order({ status: 'DELIVERED', netContribution: 58000, totalAmount: 50000 }));
    expect(ticket).toContain('Total cotise (net)');
    expect(ticket).toContain('Total utilise');
    expect(ticket).toContain('TOTAL RESTANT');
  });

  it('prints the planned delivery date when there is one', () => {
    expect(html(order({ plannedDeliveryDate: '2026-12-15' }))).toContain('Livraison prevue : 15/12/2026');
    expect(html(order())).not.toContain('Livraison prevue');
  });

  it('keeps the plain total when the member balance is unknown', () => {
    const ticket = html(order());
    expect(ticket).toMatch(/TOTAL\s+55 000 F/);
    expect(ticket).not.toContain('Solde net');
  });
});

describe('PrintingService tontine delivery ticket', () => {
  const service = new PrintingService({ receiptSnapshot: false } as any);

  it('uses the same layout as the order ticket with delivery wording', () => {
    const ticket = (service as any).generateTontineDeliveryReceiptHTML({
      delivery: { id: 'd1', requestDate: '2026-12-07T10:00:00', totalAmount: 30100 },
      items: [{ articleName: 'Riz Azan 5kg', quantity: 3, unitPrice: 5000, totalPrice: 15000 }],
      client: { fullName: 'Sossou Koko', phone: '92643273' },
      session: { year: 2026 },
      commercial: { name: 'COM005' },
      totalBudget: 30150,
      remainingBudget: 50
    });
    expect(ticket).toContain('RECU DE LIVRAISON');
    expect(ticket).toContain('Livre le : 07/12/2026');
    expect(ticket).toMatch(/RIZ AZAN 5KG\s+x3/);
    expect(ticket).toContain('TOTAL RESTANT');
    expect(ticket).toContain('50 F');
  });
});
