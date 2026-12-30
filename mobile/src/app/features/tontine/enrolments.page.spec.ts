import { of } from 'rxjs';
import { vi } from 'vitest';
import { TontineEnrolmentsPage } from './enrolments.page';

describe('TontineEnrolmentsPage', () => {
  const toast = { create: async () => ({ present: async () => undefined }) };

  it('envoie le motif du refus puis recharge la liste', async () => {
    const http = { get: vi.fn().mockReturnValue(of({ data: [] })), post: vi.fn().mockReturnValue(of({})) };
    const page = new TontineEnrolmentsPage(http as never, {} as never, toast as never);

    await page.reject({ memberId: 9, clientName: 'Ama', status: 'PENDING' }, '  absent  ');

    expect(http.post.mock.lastCall![0]).toContain('/rm-enrolments/9/reject');
    expect(http.post.mock.lastCall![1]).toEqual({ reason: 'absent' });
    expect(http.get).toHaveBeenCalled();
  });

  it('n’envoie rien sans motif', async () => {
    const http = { get: vi.fn(), post: vi.fn() };
    const page = new TontineEnrolmentsPage(http as never, {} as never, toast as never);

    await page.reject({ memberId: 9, clientName: 'Ama', status: 'PENDING' }, ' ');

    expect(http.post).not.toHaveBeenCalled();
  });
});
