import { packShortfall } from './tontine-pack-sheet';

describe('packShortfall', () => {
  it('shows what the remaining stakes cannot cover', () => {
    // Janvier et février : deux mois de trente mises nettes.
    expect(packShortfall(30000, 200, '2026-02-28', new Date(2026, 0, 1))).toBe(30000 - 200 * 60);
  });

  it('is zero when the stakes cover the price', () => {
    expect(packShortfall(1000, 200, '2026-02-28', new Date(2026, 0, 1))).toBe(0);
  });
});
