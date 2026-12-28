
import { Subject } from 'rxjs';
import { RmPendingSyncCoordinator } from './rm-pending-sync.coordinator';

type Result = { synced: number; failed: number; errors: string[] };
const ok = (synced = 0): Result => ({ synced, failed: 0, errors: [] });
const ko = (): Result => ({ synced: 0, failed: 1, errors: ['boom'] });

function build(options: { reachable?: boolean; authenticated?: boolean; profil?: string } = {}) {
  const syncs = Array.from({ length: 7 }, () => ({
    syncPending: vi.fn().mockResolvedValue(ok()),
  }));
  let pending = 3;
  const queues = {
    hasPending: vi.fn().mockImplementation(async () => pending > 0),
    pendingCount: vi.fn().mockImplementation(async () => pending),
  };
  const kept = new Subject<void>();
  const auth = {
    isAuthenticated: options.authenticated ?? true,
    currentUser: { profil: options.profil ?? 'RECOVERY_MANAGER', roles: [] },
    sessionExpiredKeptData$: kept.asObservable(),
  };
  const connectivity = {
    checkBackendReachable: vi.fn().mockResolvedValue(options.reachable ?? true),
  };
  const bridge = {
    flushPendingBatch: vi.fn().mockImplementation(async () => {
      const total = { synced: 0, failed: 0, errors: [] as string[] };
      for (const sync of syncs) {
        try {
          const result = await sync.syncPending();
          total.synced += result.synced;
          total.failed += result.failed;
          total.errors.push(...result.errors);
        } catch (error) {
          total.failed += 1;
          total.errors.push(error instanceof Error ? error.message : String(error));
        }
      }
      return total;
    }),
  };
  const coordinator = new RmPendingSyncCoordinator(
    auth as any, connectivity as any, { resume: new Subject() } as any,
    { log: () => Promise.resolve() } as any, queues as any,
    syncs[0] as any, syncs[1] as any, syncs[2] as any, syncs[3] as any, syncs[4] as any, syncs[5] as any, syncs[6] as any,
    undefined,
    bridge as any
  );
  return { coordinator, syncs, queues, connectivity, kept, setPending: (n: number) => (pending = n) };
}

describe('RmPendingSyncCoordinator', () => {
  it('sends every queue when the backend is reachable', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs, setPending } = build();
    syncs[2].syncPending.mockImplementation(async () => { setPending(0); return ok(3); });
    let outcome: any;
    coordinator.syncNow('test').then(o => outcome = o);
    await vi.advanceTimersByTimeAsync(0);

    syncs.forEach(s => expect(s.syncPending).toHaveBeenCalledTimes(1));
    expect(outcome).toEqual({ status: 'done', synced: 3, failed: 0, remaining: 0 });
  });

  it('does nothing offline and keeps the queue untouched', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs } = build({ reachable: false });
    let outcome: any;
    coordinator.syncNow('test').then(o => outcome = o);
    await vi.advanceTimersByTimeAsync(0);

    syncs.forEach(s => expect(s.syncPending).not.toHaveBeenCalled());
    expect(outcome.status).toBe('offline');
    expect(outcome.remaining).toBe(3);
  });

  it('ignores users who are not recovery managers', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs } = build({ profil: 'PROMOTER' });
    let outcome: any;
    coordinator.syncNow('test').then(o => outcome = o);
    await vi.advanceTimersByTimeAsync(0);

    expect(outcome.status).toBe('ignored');
    syncs.forEach(s => expect(s.syncPending).not.toHaveBeenCalled());
  });

  it('does not start a second wave while one is running', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs } = build();
    coordinator.syncNow('a');
    coordinator.syncNow('b');
    await vi.advanceTimersByTimeAsync(0);

    expect(syncs[0].syncPending).toHaveBeenCalledTimes(1);
  });

  it('isolates a crashing queue from the others', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs } = build();
    syncs[1].syncPending.mockRejectedValue(new Error('sqlite'));
    let outcome: any;
    coordinator.syncNow('test').then(o => outcome = o);
    await vi.advanceTimersByTimeAsync(0);

    expect(outcome.failed).toBe(1);
    await vi.advanceTimersByTimeAsync(600_000);
  });

  it('retries with growing delays then stops', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs } = build();
    syncs[0].syncPending.mockResolvedValue(ko());

    coordinator.request('test');
    await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(1);

    await vi.advanceTimersByTimeAsync(1_000); await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(2);
    await vi.advanceTimersByTimeAsync(5_000); await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(3);
    await vi.advanceTimersByTimeAsync(15_000); await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(4);
    await vi.advanceTimersByTimeAsync(60_000); await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(5);

    await vi.advanceTimersByTimeAsync(600_000); await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending).toHaveBeenCalledTimes(5);
  });

  it('stops insisting once the session can no longer be renewed', async () => {
    vi.useFakeTimers();
    const { coordinator, syncs, kept } = build();
    coordinator.init();
    syncs[0].syncPending.mockResolvedValue(ko());
    await vi.advanceTimersByTimeAsync(0);
    const calls = syncs[0].syncPending.mock.calls.length;

    kept.next();
    await vi.advanceTimersByTimeAsync(120_000); await vi.advanceTimersByTimeAsync(0);

    expect(syncs[0].syncPending.mock.calls.length).toBe(calls);
    coordinator.onSessionOpened();
    await vi.advanceTimersByTimeAsync(0);
    expect(syncs[0].syncPending.mock.calls.length).toBe(calls + 1);
    await vi.advanceTimersByTimeAsync(600_000);
  });

  it('delegates to unified RmSyncV2BridgeService batch when v2 is available without calling legacy per-queue syncs', async () => {
    vi.useFakeTimers();
    const syncs = Array.from({ length: 7 }, () => ({ syncPending: vi.fn().mockResolvedValue(ok()) }));
    let pending = 2;
    const queues = {
      hasPending: vi.fn().mockImplementation(async () => pending > 0),
      pendingCount: vi.fn().mockImplementation(async () => pending),
    };
    const bridge = {
      isV2Available: true,
      flushPendingBatch: vi.fn().mockImplementation(async () => {
        pending = 0;
        return { synced: 2, failed: 0, errors: [] };
      }),
    };
    const coordinator = new RmPendingSyncCoordinator(
      { isAuthenticated: true, currentUser: { profil: 'RECOVERY_MANAGER', roles: [] }, sessionExpiredKeptData$: new Subject() } as any,
      { checkBackendReachable: vi.fn().mockResolvedValue(true) } as any,
      { resume: new Subject() } as any,
      { log: () => Promise.resolve() } as any,
      queues as any,
      syncs[0] as any, syncs[1] as any, syncs[2] as any, syncs[3] as any, syncs[4] as any, syncs[5] as any, syncs[6] as any,
      undefined,
      bridge as any
    );

    let outcome: any;
    coordinator.syncNow('v2-test').then(o => outcome = o);
    await vi.advanceTimersByTimeAsync(0);

    expect(bridge.flushPendingBatch).toHaveBeenCalledTimes(1);
    syncs.forEach(s => expect(s.syncPending).not.toHaveBeenCalled());
    expect(outcome).toEqual({ status: 'done', synced: 2, failed: 0, remaining: 0 });
  });
});

afterEach(() => vi.useRealTimers());
