import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../auth.service';
import { RmLocalStore } from './rm-local-store.service';
import { RmHubCacheService } from './rm-hub-cache.service';

describe('RmHubCacheService', () => {
  let memory: Map<string, string>;
  let currentUsername: string | null;
  let storeMock: RmLocalStore;
  let service: RmHubCacheService;

  beforeEach(() => {
    memory = new Map<string, string>();
    currentUsername = 'recov001';

    storeMock = {
      loadScope: vi.fn(async (key: string) => memory.get(key) ?? null),
      saveScope: vi.fn(async (key: string, payload: string) => {
        memory.set(key, payload);
      }),
      watchRestore: vi.fn(),
      upsertVisit: vi.fn(async () => undefined),
      upsertPromise: vi.fn(async () => undefined),
      upsertRemittance: vi.fn(async () => undefined),
      upsertEnrolment: vi.fn(async () => undefined),
    } as unknown as RmLocalStore;

    const authMock = {
      get currentUser() {
        return currentUsername ? { username: currentUsername } : null;
      },
    } as unknown as AuthService;

    service = new RmHubCacheService(storeMock, authMock);
  });

  it('persists and reads cash, gaps, enrolments and promises scoped per logged-in RM user', async () => {
    await service.savePendingCash({
      recoveryManagerUsername: 'recov001',
      operationsCount: 2,
      totalCashInHand: 25000,
      byCommercial: [],
      operations: [],
    });
    await service.saveCarnetGaps('PENDING', [
      {
        key: 'CREDIT:1',
        domain: 'CREDIT',
        decisionId: 10,
        commercialUsername: 'COM001',
        clientName: 'Kofi',
        subjectReference: 'CR-001',
        differenceAmount: 3000,
        status: 'PENDING',
        rejectionNote: null,
        escalated: false,
      },
    ]);
    await service.saveTontineEnrolments([
      { memberId: 5, clientName: 'Ama', commercialUsername: 'COM001', acknowledgementStatus: 'PENDING' },
    ]);
    await service.savePendingPromises([
      {
        id: 1,
        creditId: 42,
        clientName: 'Kofi',
        creditReference: 'CR-001',
        promisedAmount: 10000,
        dueDate: '2027-01-10',
        status: 'PENDING',
      },
    ]);

    expect((await service.loadPendingCash())?.data.totalCashInHand).toBe(25000);
    expect((await service.loadCarnetGaps('PENDING'))?.data).toHaveLength(1);
    expect((await service.loadTontineEnrolments())?.data).toHaveLength(1);
    expect((await service.loadPendingPromises())?.data).toHaveLength(1);

    // Isolation stricte : un autre chef ne voit jamais les données du premier.
    currentUsername = 'recov002';
    expect(await service.loadPendingCash()).toBeNull();
    expect(await service.loadCarnetGaps('PENDING')).toBeNull();
    expect(await service.loadTontineEnrolments()).toBeNull();
    expect(await service.loadPendingPromises()).toBeNull();
  });

  it('refuses to read or write SQLite when no user is logged in (no anonymous leakage)', async () => {
    currentUsername = null;
    await service.saveTontineEnrolments([
      { memberId: 9, clientName: 'Test', commercialUsername: 'COM001', acknowledgementStatus: 'PENDING' },
    ]);
    expect(memory.size).toBe(0);
    expect(await service.loadTontineEnrolments()).toBeNull();
  });

  it('degrades gracefully without throwing when SQLite fails', async () => {
    (storeMock.loadScope as ReturnType<typeof vi.fn>).mockRejectedValueOnce(new Error('SQLITE_BUSY'));
    (storeMock.saveScope as ReturnType<typeof vi.fn>).mockRejectedValueOnce(new Error('SQLITE_FULL'));

    expect(await service.loadPendingCash()).toBeNull();
    const snap = await service.saveTontineEnrolments([]);
    expect(snap.data).toEqual([]);
  });

  it('stores, deduplicates and reconciles synced local visits', async () => {
    await service.appendLocalVisit({
      localId: 'v1',
      creditId: 10,
      channel: 'FIELD_VISIT',
      outcome: 'ABSENT',
      status: 'offline',
      createdAt: '2026-12-30T10:00:00Z',
    });
    const list = await service.appendLocalVisit({
      localId: 'v2',
      creditId: 11,
      channel: 'PHONE_CALL',
      outcome: 'PROMISE_TO_PAY',
      promisedAmount: 5000,
      promiseDueDate: '2027-01-05',
      status: 'online',
      createdAt: '2026-12-30T10:05:00Z',
    });

    expect(list.map((v) => v.localId)).toEqual(['v2', 'v1']);
    const reconciled = await service.markLocalVisitsSynced(['v1']);
    expect(reconciled.find((v) => v.localId === 'v1')?.status).toBe('online');
    expect((await service.loadLocalVisits()).find((v) => v.localId === 'v1')?.status).toBe('online');
  });
});
