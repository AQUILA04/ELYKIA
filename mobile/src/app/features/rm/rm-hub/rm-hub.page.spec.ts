import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { AlertController, ToastController } from '@ionic/angular';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { RmCarnetGapItem, RmHubApiService } from '../../../core/services/rm/rm-hub-api.service';
import { RmHubCacheService } from '../../../core/services/rm/rm-hub-cache.service';
import { RmHubPage } from './rm-hub.page';

describe('RmHubPage (production-ready edge cases)', () => {
  let queryParams$: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let apiMock: {
    getMyCarnetGaps: ReturnType<typeof vi.fn>;
    listPendingPromises: ReturnType<typeof vi.fn>;
    getPendingCash: ReturnType<typeof vi.fn>;
    listTontineEnrolments: ReturnType<typeof vi.fn>;
    recordFieldVisitOfflineFirst: ReturnType<typeof vi.fn>;
  };
  let cacheMock: {
    watchRestore: ReturnType<typeof vi.fn>;
    loadCarnetGaps: ReturnType<typeof vi.fn>;
    saveCarnetGaps: ReturnType<typeof vi.fn>;
    loadPendingPromises: ReturnType<typeof vi.fn>;
    savePendingPromises: ReturnType<typeof vi.fn>;
    loadLocalVisits: ReturnType<typeof vi.fn>;
    appendLocalVisit: ReturnType<typeof vi.fn>;
    loadPendingCash: ReturnType<typeof vi.fn>;
    savePendingCash: ReturnType<typeof vi.fn>;
    loadTontineEnrolments: ReturnType<typeof vi.fn>;
    saveTontineEnrolments: ReturnType<typeof vi.fn>;
    persistRemittance: ReturnType<typeof vi.fn>;
    persistEnrolment: ReturnType<typeof vi.fn>;
  };
  let page: RmHubPage;

  beforeEach(() => {
    queryParams$ = new BehaviorSubject(convertToParamMap({}));
    apiMock = {
      getMyCarnetGaps: vi.fn(() => of([])),
      listPendingPromises: vi.fn(() => of([])),
      getPendingCash: vi.fn(() => of({
        recoveryManagerUsername: 'recov001',
        operationsCount: 0,
        totalCashInHand: 0,
        byCommercial: [],
        operations: [],
      })),
      listTontineEnrolments: vi.fn(() => of([])),
      recordFieldVisitOfflineFirst: vi.fn().mockResolvedValue({ status: 'offline', mutationId: 'm1' }),
    };
    cacheMock = {
      watchRestore: vi.fn(),
      loadCarnetGaps: vi.fn().mockResolvedValue(null),
      saveCarnetGaps: vi.fn(async (_q, data) => ({ updatedAt: '2026-12-30T10:00:00Z', data })),
      loadPendingPromises: vi.fn().mockResolvedValue(null),
      savePendingPromises: vi.fn(async (data) => ({ updatedAt: '2026-12-30T10:00:00Z', data })),
      loadLocalVisits: vi.fn().mockResolvedValue([]),
      appendLocalVisit: vi.fn(async (entry) => [entry]),
      loadPendingCash: vi.fn().mockResolvedValue(null),
      savePendingCash: vi.fn(async (data) => ({ updatedAt: '2026-12-30T10:00:00Z', data })),
      loadTontineEnrolments: vi.fn().mockResolvedValue(null),
      saveTontineEnrolments: vi.fn(async (data) => ({ updatedAt: '2026-12-30T10:00:00Z', data })),
      persistRemittance: vi.fn(async () => undefined),
      persistEnrolment: vi.fn(async () => undefined),
    };

    const routeMock = { queryParamMap: queryParams$.asObservable() } as unknown as ActivatedRoute;
    const alertMock = { create: vi.fn() } as unknown as AlertController;
    const toastMock = {
      create: vi.fn().mockResolvedValue({ present: vi.fn().mockResolvedValue(undefined) }),
    } as unknown as ToastController;

    page = new RmHubPage(
      apiMock as unknown as RmHubApiService,
      cacheMock as unknown as RmHubCacheService,
      routeMock,
      alertMock,
      toastMock
    );
  });

  it('prevents race conditions when switching gap queues quickly (stale PENDING response is ignored)', async () => {
    const pendingSubject = new Subject<RmCarnetGapItem[]>();
    const rejectedSubject = new Subject<RmCarnetGapItem[]>();
    apiMock.getMyCarnetGaps.mockImplementation((q: string) =>
      q === 'PENDING' ? pendingSubject.asObservable() : rejectedSubject.asObservable()
    );

    page.activeSegment = 'gaps';
    page.gapQueue = 'PENDING';
    await page.loadGaps();

    // User switches quickly to REJECTED before PENDING returns
    page.gapQueue = 'REJECTED';
    await page.loadGaps();

    // Stale PENDING emits late -> must NOT overwrite REJECTED list
    pendingSubject.next([
      {
        key: 'CREDIT:OLD',
        domain: 'CREDIT',
        decisionId: 1,
        commercialUsername: 'COM1',
        clientName: 'Old',
        subjectReference: 'CR-OLD',
        differenceAmount: 1000,
        status: 'PENDING',
        rejectionNote: null,
        escalated: false,
      },
    ]);
    expect(page.gaps).toEqual([]);

    rejectedSubject.next([
      {
        key: 'CREDIT:REJ',
        domain: 'CREDIT',
        decisionId: 2,
        commercialUsername: 'COM2',
        clientName: 'Rejected Client',
        subjectReference: 'CR-REJ',
        differenceAmount: 2000,
        status: 'REJECTED',
        rejectionNote: 'Montant erroné',
        escalated: false,
      },
    ]);
    await Promise.resolve();
    expect(page.gaps.map((g) => g.key)).toEqual(['CREDIT:REJ']);
  });

  it('distinguishes true network offline (status 0) from server/permission errors (status 403)', async () => {
    cacheMock.loadPendingCash.mockResolvedValue({
      updatedAt: '2026-12-30T09:00:00Z',
      data: {
        recoveryManagerUsername: 'recov001',
        operationsCount: 1,
        totalCashInHand: 12000,
        byCommercial: [],
        operations: [],
      },
    });
    apiMock.getPendingCash.mockReturnValueOnce(throwError(() => ({ status: 0 })));
    page.activeSegment = 'cash';
    await page.loadSegment();

    expect(page.offlineFallback).toBe(true);
    expect(page.loadError).toBeNull();
    expect(page.pendingCash?.totalCashInHand).toBe(12000);
    expect(page.lastSyncAt).toBe('2026-12-30T09:00:00Z');

    // Now simulate HTTP 403 Forbidden -> must display server error, NOT offline banner
    apiMock.getPendingCash.mockReturnValueOnce(
      throwError(() => ({ status: 403, error: { message: 'Accès refusé' } }))
    );
    await page.loadSegment();

    expect(page.offlineFallback).toBe(false);
    expect(page.loadError).toBe('Accès refusé');
  });

  it('resets lastSyncAt when switching to a segment with no SQLite cache yet', async () => {
    cacheMock.loadPendingCash.mockResolvedValue({
      updatedAt: '2026-12-30T09:00:00Z',
      data: {
        recoveryManagerUsername: 'recov001',
        operationsCount: 1,
        totalCashInHand: 5000,
        byCommercial: [],
        operations: [],
      },
    });
    apiMock.getPendingCash.mockReturnValueOnce(throwError(() => ({ status: 0 })));
    page.activeSegment = 'cash';
    await page.loadSegment();
    expect(page.lastSyncAt).toBe('2026-12-30T09:00:00Z');

    // Switch to tontine with no cached snapshot
    cacheMock.loadTontineEnrolments.mockResolvedValue(null);
    apiMock.listTontineEnrolments.mockReturnValueOnce(throwError(() => ({ status: 0 })));
    page.activeSegment = 'tontine';
    await page.loadSegment();
    expect(page.lastSyncAt).toBeNull();
  });

  it('guards saveVisit against concurrent double-clicks', async () => {
    let resolveWrite!: (value: { status: 'offline'; mutationId: string }) => void;
    apiMock.recordFieldVisitOfflineFirst.mockReturnValue(
      new Promise((resolve) => {
        resolveWrite = resolve;
      })
    );
    page.visitCreditId = 77;
    const first = page.saveVisit();
    const second = page.saveVisit();
    expect(apiMock.recordFieldVisitOfflineFirst).toHaveBeenCalledTimes(1);
    resolveWrite({ status: 'offline', mutationId: 'm1' });
    await Promise.all([first, second]);
    expect(page.savingVisit).toBe(false);
  });
});
