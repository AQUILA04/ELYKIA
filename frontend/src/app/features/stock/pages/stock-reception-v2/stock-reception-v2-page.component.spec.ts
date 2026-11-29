import { describe, expect, it } from 'vitest';
import { RECEPTION_STAGE_LABELS, lineControl } from './stock-reception-v2-page.component';

const base = { quantityRejected: 0, orderGap: 0 as number | null, priceOutOfTolerance: false, priceGapPercent: null as number | null };

describe('réception v2 : contrôle des lignes', () => {
  it('signale un refus avant tout', () => {
    expect(lineControl({ ...base, quantityRejected: 2, priceOutOfTolerance: true })).toEqual({ label: 'Non conforme', tone: 'late' });
  });

  it('affiche un prix hors tolérance', () => {
    expect(lineControl({ ...base, priceOutOfTolerance: true, priceGapPercent: 10.4 }).label).toBe('Prix +10 %');
  });

  it("affiche l'écart au bon de commande", () => {
    expect(lineControl({ ...base, orderGap: -8 }).label).toBe('−8 vs bon');
    expect(lineControl({ ...base, orderGap: null }).label).toBe('Conforme');
  });

  it('libelle les étapes en français', () => {
    expect(RECEPTION_STAGE_LABELS.TO_VALIDATE).toBe('À valider');
  });
});
