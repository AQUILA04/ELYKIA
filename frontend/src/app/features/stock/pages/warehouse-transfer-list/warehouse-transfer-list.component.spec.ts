import { describe, expect, it } from 'vitest';
import { TRANSFER_STATUS_LABELS, missingReason, receiptLines } from './warehouse-transfer-list.component';

const line = (received: number, reason = '') => ({ itemId: 1, articleName: 'Matelas', shipped: 5, received, reason });

describe('transferts : réception comptée', () => {
  it("n'envoie que les lignes en écart", () => {
    expect(receiptLines([line(5), { ...line(3, ' carton abîmé '), itemId: 2 }])).toEqual([
      { itemId: 2, quantityReceived: 3, reason: 'carton abîmé' },
    ]);
  });

  it('exige un motif pour un manque', () => {
    expect(missingReason([line(4)])?.articleName).toBe('Matelas');
    expect(missingReason([line(4, 'perdu')])).toBeUndefined();
    expect(missingReason([line(5)])).toBeUndefined();
  });

  it('libelle toutes les étapes en français', () => {
    expect(TRANSFER_STATUS_LABELS.SHIPPED).toBe('En transit');
    expect(TRANSFER_STATUS_LABELS.RECEIVED_WITH_DISCREPANCY).toBe('Reçu avec écart');
  });
});
