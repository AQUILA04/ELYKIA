import {
  inclusiveMonthCount,
  remainingSessionMonths,
  tontineDeliveryStatusLabel,
  tontineGaugeCaption,
  tontineGaugePercent,
} from './tontine-progress.util';
import { CustomerTontineContributionSummary } from '../models/customer.model';

describe('tontine-progress.util', () => {
  it('counts 11 months for a session from 1 January to 30 November', () => {
    expect(inclusiveMonthCount('2026-01-01', '2026-11-30')).toBe(11);
    expect(remainingSessionMonths('2026-01-01', '2026-11-30', new Date(2026, 0, 1))).toBe(11);
  });

  it('does not cap remaining months at 10', () => {
    expect(remainingSessionMonths('2026-01-01', '2027-06-30', new Date(2026, 0, 1))).toBe(18);
  });

  it('shows the session months, and a wider total only past them', () => {
    const member = { sessionMonthCount: 11, validatedMonths: 0 } as CustomerTontineContributionSummary;
    expect(tontineGaugeCaption(member)).toBe('0/11');
    expect(tontineGaugeCaption({ ...member, validatedMonths: 12 })).toBe('12/12');
  });

  it('labels READY in French instead of the raw code', () => {
    expect(tontineDeliveryStatusLabel('READY')).toBe('Prête');
  });

  it('uses pack progress from the server rather than elapsed calendar time', () => {
    const member = {
      memberId: '1',
      sessionYear: 2026,
      deliveryStatus: 'SESSION_INPROGRESS',
      dailyStake: 200,
      availableContribution: 40_000,
      validatedMonths: 2,
      currentMonthDays: 0,
      registrationDate: '2026-01-10',
      sessionStartDate: '2026-01-01',
      sessionEndDate: '2026-11-30',
      sessionStatus: 'ACTIVE',
      progressKind: 'PACK',
      packProgressPercent: 50,
      progressPercent: 50,
    } as CustomerTontineContributionSummary;
    expect(tontineGaugePercent(member)).toBe(50);
  });
});
