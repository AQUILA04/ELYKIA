import { of, throwError } from 'rxjs';
import { RemunerationMirrorService } from './remuneration-mirror.service';

describe('RemunerationMirrorService — demande d’avance', () => {
  const rows = new Map<string, any>();
  const mirror = {
    queueLocalAdvanceRequest: vi.fn(async (req: any) => { rows.set(req.localId, { ...req }); }),
    listPendingLocalAdvances: vi.fn(async () => [...rows.values()].filter(r => r.syncStatus === 'PENDING')),
    markAdvanceSynced: vi.fn(async (id: string) => { rows.get(id).syncStatus = 'SYNCED'; }),
    markAdvanceError: vi.fn(async (id: string) => { rows.get(id).syncStatus = 'ERROR'; }),
  };
  const http = { post: vi.fn(), get: vi.fn() };
  const auth = { currentUser: { username: 'COM1' } };
  const service = () => new RemunerationMirrorService(http as any, auth as any, mirror as any);
  const sentKey = (call: number): string => http.post.mock.calls[call][1].clientRequestId;

  beforeEach(() => {
    rows.clear();
    http.post.mockReset();
    http.get.mockReset();
  });

  it('garde la même clé quand la réponse est perdue puis la demande ressaisie', async () => {
    http.post.mockReturnValue(throwError(() => ({ status: 0 })));

    await expect(service().requestAdvance(25000, 'Urgence', '2026-12')).resolves.toBe('QUEUED');
    await expect(service().requestAdvance(25000, 'Urgence', '2026-12')).resolves.toBe('QUEUED');

    expect(sentKey(1)).toBe(sentKey(0));
    expect(rows.size).toBe(1);
  });

  it('ne remet pas en file une demande acceptée dont le rafraîchissement échoue', async () => {
    http.post.mockReturnValue(of({}));
    http.get.mockReturnValue(throwError(() => ({ status: 0 })));

    await expect(service().requestAdvance(25000, 'Urgence', '2026-12')).resolves.toBe('SENT');

    expect([...rows.values()].map(r => r.syncStatus)).toEqual(['SYNCED']);
  });
});
