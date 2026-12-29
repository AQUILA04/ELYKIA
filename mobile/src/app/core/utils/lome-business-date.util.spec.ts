import { lomeBusinessDate, lomePayrollMonth } from './lome-business-date.util';

describe('lome business date', () => {
  it('formats the civil day in Africa/Lome', () => {
    const day = lomeBusinessDate(new Date('2026-12-29T23:30:00Z'));
    expect(day).toBe('2026-12-29');
    expect(lomePayrollMonth(new Date('2026-12-29T23:30:00Z'))).toBe('2026-12');
  });
});
