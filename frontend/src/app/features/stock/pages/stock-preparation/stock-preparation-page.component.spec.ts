import { describe, expect, it } from 'vitest';
import { preparePayload } from './stock-preparation-page.component';
import { coverageLabel } from '../stock-demandes/stock-demandes-page.component';

const line = (picked: number, decision: 'BACKORDER' | 'TARGETED_COUNT' | null = null) => ({
  itemId: 1,
  articleName: 'SUCRE St Louis',
  quantityReserved: 40,
  picked,
  decision,
  note: '',
});

describe('préparation : saisie du prélevé', () => {
  it('bloque un écart sans décision', () => {
    expect(preparePayload([line(38)]).missingDecision).toBe('SUCRE St Louis');
  });

  it("n'envoie la décision que sur un écart", () => {
    expect(preparePayload([line(40, 'BACKORDER')]).lines[0].gapDecision).toBeNull();
    expect(preparePayload([line(38, 'TARGETED_COUNT')]).lines[0]).toEqual({
      itemId: 1,
      quantityPrepared: 38,
      gapDecision: 'TARGETED_COUNT',
      note: null,
    });
  });
});

describe('demandes : couverture', () => {
  it('affiche la couverture partielle en quantités', () => {
    expect(coverageLabel({ coverage: 'PARTIAL', quantityReserved: 9, quantityRequested: 11, stage: 'TO_VALIDATE' }).label).toBe('9 / 11');
    expect(coverageLabel({ coverage: 'COMPLETE', quantityReserved: 5, quantityRequested: 5, stage: 'READY' }).label).toBe('Préparée');
  });
});
