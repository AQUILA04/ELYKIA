import { describe, expect, it } from 'vitest';
import { toElyPage } from './sale-operations.service';
import { coverageLabel } from '../stock/pages/stock-demandes/stock-demandes-page.component';
import { deliveryStatusLabel } from '../tontine/tontine-v2.service';

describe('toElyPage', () => {
  it('lit le total et le nombre de pages sous « page » (format servi par l’API)', () => {
    const page = toElyPage({ content: [1], page: { size: 20, number: 0, totalElements: 40, totalPages: 2 } });
    expect(page.page).toEqual({ size: 20, number: 0, totalElements: 40, totalPages: 2 });
  });

  it('accepte encore des métadonnées à la racine', () => {
    expect(toElyPage({ content: [], totalElements: 3, totalPages: 1 }).page.totalElements).toBe(3);
  });
});

describe('coverageLabel', () => {
  const row = { coverage: 'NONE' as const, quantityReserved: 0, quantityRequested: 2 };

  it('n’annonce une rupture que là où une réservation était attendue', () => {
    expect(coverageLabel({ ...row, stage: 'TO_VALIDATE' }).label).toBe('Non réservée');
    expect(coverageLabel({ ...row, stage: 'DELIVERED' }).label).toBe('—');
    expect(coverageLabel({ ...row, stage: 'TO_PREPARE' }).label).toBe('Aucun stock');
  });
});

describe('deliveryStatusLabel', () => {
  it('traduit le code d’état', () => {
    expect(deliveryStatusLabel('SESSION_INPROGRESS')).toBe('En cotisation');
    expect(deliveryStatusLabel(null)).toBe('—');
  });
});
