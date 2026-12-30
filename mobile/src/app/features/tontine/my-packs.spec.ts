import { describe, expect, it } from 'vitest';
import { buildMyPackRows } from './my-packs';

describe('buildMyPackRows', () => {
  const base = { packName: 'Fête', packPrice: 30000, dailyStake: 200 };

  it('lists late members first and ignores the free formula', () => {
    const rows = buildMyPackRows(
      [
        { ...base, id: 'reached', availableContribution: 30000 },
        { ...base, id: 'late', availableContribution: 1000 },
        { ...base, id: 'onTrack', availableContribution: 25000 },
        { id: 'free', availableContribution: 500 }
      ],
      '2026-02-01',
      new Date(2026, 0, 1)
    );

    expect(rows.map(r => r.memberId)).toEqual(['late', 'onTrack', 'reached']);
    expect(rows[0].shortfall).toBe(30000 - (1000 + 200 * 31));
  });
});
