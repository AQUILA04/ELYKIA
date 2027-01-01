import { canEnrolTontineMember } from './tontine-delivery-status.util';

describe('canEnrolTontineMember', () => {
  it('accepte jusqu’au dernier jour de la session ouverte, pas après', () => {
    const session = { status: 'ACTIVE', endDate: '2026-11-30' };
    expect(canEnrolTontineMember(session, '2026-11-30')).toBe(true);
    expect(canEnrolTontineMember(session, '2026-12-01')).toBe(false);
  });

  it('refuse une session clôturée, même avant sa date de fin', () => {
    expect(canEnrolTontineMember({ status: 'CLOSED', endDate: '2026-11-30' }, '2026-06-01')).toBe(false);
  });
});
