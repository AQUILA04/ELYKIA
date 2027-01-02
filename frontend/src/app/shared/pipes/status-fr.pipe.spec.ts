import { describe, expect, it } from 'vitest';
import { STATUS_LABELS_FR, statusFr } from './status-fr.pipe';

describe('statusFr', () => {
  it('traduit les statuts de vente', () => {
    for (const code of ['CREATED', 'VALIDATED', 'INPROGRESS', 'DELIVERED', 'ENDED', 'SETTLED', 'CANCELLED', 'MERGED']) {
      expect(STATUS_LABELS_FR[code]).toBeTruthy();
    }
    expect(statusFr('INPROGRESS')).toBe('En cours');
  });

  it("affiche un tiret sans statut et laisse un libellé déjà traduit", () => {
    expect(statusFr(undefined)).toBe('—');
    expect(statusFr('Ouverte')).toBe('Ouverte');
  });
});
