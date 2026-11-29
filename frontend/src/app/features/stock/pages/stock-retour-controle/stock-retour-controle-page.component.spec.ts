import { describe, expect, it } from 'vitest';
import { controlTotals, inspectPayload, unbalancedLine } from './stock-retour-controle-page.component';
import { inspectionSummary } from '../stock-retours/stock-retours-page.component';

const line = (good: number, damaged: number, expired: number, missing: number) => ({
  itemId: 11,
  articleName: 'HUILE Dinor 1 L',
  quantity: 6,
  unitPurchaseCost: 1000,
  good,
  damaged,
  expired,
  missing,
  note: '  ',
});

describe('retour : contrôle', () => {
  it('signale une ligne dont la ventilation ne tombe pas juste', () => {
    expect(unbalancedLine([line(6, 0, 0, 0)])).toBeNull();
    expect(unbalancedLine([line(4, 1, 0, 0)])).toBe('HUILE Dinor 1 L');
  });

  it('calcule les totaux et la valeur du manquant', () => {
    const t = controlTotals([line(3, 1, 1, 1), line(6, 0, 0, 0)]);
    expect(t).toEqual({ declared: 12, good: 9, damaged: 1, expired: 1, missing: 1, missingValue: 1000 });
  });

  it("n'envoie pas de note vide", () => {
    expect(inspectPayload([line(3, 1, 1, 1)])[0]).toEqual({ itemId: 11, good: 3, damaged: 1, expired: 1, missing: 1, note: null });
  });
});

describe('retours : liste', () => {
  it('résume le contrôle', () => {
    expect(inspectionSummary({ quantityGood: null, quantityDamaged: null, quantityExpired: null, quantityMissing: null })).toBe('—');
    expect(inspectionSummary({ quantityGood: 28, quantityDamaged: 2, quantityExpired: 2, quantityMissing: 1 })).toBe(
      '28 bon · 4 en quarantaine · 1 manquant',
    );
  });
});
