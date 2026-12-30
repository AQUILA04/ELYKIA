import { describe, expect, it } from 'vitest';
import { buildMyPackRows } from './my-packs';

describe('buildMyPackRows', () => {
  const base = { packName: 'Fête', packPrice: 30000, dailyStake: 200 };

  it('lists late members first and ignores the free formula', () => {
    const rows = buildMyPackRows(
      [
        { ...base, id: 'reached', availableContribution: 30000 },
        { ...base, id: 'late', availableContribution: 1000, registrationDate: '2026-09-01' },
        { ...base, id: 'onTrack', availableContribution: 1000, registrationDate: '2026-01-05' },
        { id: 'free', availableContribution: 500 }
      ],
      '2026-01-01',
      '2026-10-31'
    );

    expect(rows.map(r => r.memberId)).toEqual(['late', 'onTrack', 'reached']);
    // Deux mois de 30 mises nettes, comme le serveur.
    expect(rows[0].shortfall).toBe(30000 - 200 * 30 * 2);
  });
});
