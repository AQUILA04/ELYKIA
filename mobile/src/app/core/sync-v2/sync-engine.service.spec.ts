import { HttpErrorResponse } from '@angular/common/http';
import { Directory } from '@capacitor/filesystem';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SyncEngineService } from './sync-engine.service';
import { SyncCursorState } from './sync-v2.models';
import { OnlineWriteError } from '../services/online-first-write.types';

describe('SyncEngineService (Sync Engine v2)', () => {
  let dbMock: any;
  let authMock: any;
  let connectivityMock: any;
  let hybridPrefMock: any;
  let apiMock: any;
  let outboxMock: any;
  let applierMock: any;
  let storeMock: any;
  let logMock: any;
  let engine: SyncEngineService;

  const doneCursor: SyncCursorState = {
    commercialUsername: 'comm1',
    scope: 'MAIN',
    cursor: 50,
    bootstrapState: 'DONE',
    bootstrapEntity: null,
    bootstrapAfterId: 0,
    snapshotCursor: 50,
    lastSyncedAt: '2026-12-27T08:00:00Z'
  };

  beforeEach(() => {
    dbMock = {
      ensureReady: vi.fn().mockResolvedValue(undefined),
      execute: vi.fn().mockResolvedValue(undefined),
      executeSet: vi.fn().mockResolvedValue(undefined),
      query: vi.fn().mockResolvedValue({ values: [] })
    };
    authMock = { currentUser: { username: 'comm1' } };
    connectivityMock = {
      checkBackendReachable: vi.fn().mockResolvedValue(true)
    };
    hybridPrefMock = {
      isHybridSyncEnabled: vi.fn().mockResolvedValue(true)
    };
    apiMock = {
      getCapabilities: vi.fn().mockResolvedValue({
        syncVersion: 2,
        retentionDays: 35,
        maxBatchSize: 200,
        latestCursor: 60,
        bootstrapOrder: ['LOCALITY', 'CLIENT']
      }),
      bootstrapPage: vi.fn().mockResolvedValue({
        entityType: 'LOCALITY',
        snapshotCursor: 60,
        items: [],
        nextAfterId: null,
        hasMore: false,
        serverTimeUtc: '2026-12-27T08:00:00Z'
      }),
      pullDelta: vi.fn().mockResolvedValue({
        nextCursor: 60,
        hasMore: false,
        upserts: [],
        deletes: [],
        serverTimeUtc: '2026-12-27T08:00:00Z'
      }),
      pushBatch: vi.fn().mockResolvedValue({
        serverTimeUtc: '2026-12-27T08:00:00Z',
        latestCursor: 61,
        results: []
      }),
      pushClientMedia: vi.fn().mockResolvedValue({ status: 'APPLIED' })
    };
    outboxMock = {
      getCursorState: vi.fn().mockResolvedValue(doneCursor),
      saveCursorState: vi.fn().mockResolvedValue(undefined),
      hasPendingFinancialMutations: vi.fn().mockResolvedValue(false),
      fetchReadyBatch: vi.fn().mockResolvedValue([]),
      fetchPendingMedia: vi.fn().mockResolvedValue([]),
      pruneOldAcked: vi.fn().mockResolvedValue(undefined),
      countPending: vi.fn().mockResolvedValue(0),
      countErrors: vi.fn().mockResolvedValue(0),
      buildEnqueueStatement: vi.fn((input: any) => ({
        mutation: {
          mutationId: 'mut-1',
          commercialUsername: input.commercialUsername,
          aggregateType: input.aggregateType,
          aggregateUid: input.aggregateUid,
          operation: input.operation,
          payload: input.payload,
          dirtyFields: input.dirtyFields ?? [],
          baseServerSeq: input.baseServerSeq ?? null,
          dependsOnUid: input.dependsOnUid ?? null,
          priority: 20,
          status: 'PENDING',
          retryCount: 0,
          nextRetryAt: null,
          lastErrorCode: null,
          lastErrorMessage: null,
          existingEntityUid: null,
          operationConsentCode: null,
          createdAt: '2026-12-27T08:00:00Z',
          updatedAt: '2026-12-27T08:00:00Z'
        },
        statement: { statement: 'INSERT INTO sync_outbox ...', values: [] }
      })),
      findById: vi.fn(async (mutationId: string) => ({
        mutationId,
        commercialUsername: 'comm1',
        aggregateType: 'CLIENT',
        aggregateUid: 'uid',
        operation: 'CREATE',
        payload: {},
        dirtyFields: [],
        status: 'PENDING'
      })),
      enqueue: vi.fn(async (input: any) => ({
        mutationId: 'mut-2',
        commercialUsername: input.commercialUsername,
        aggregateType: input.aggregateType,
        aggregateUid: input.aggregateUid,
        operation: input.operation,
        payload: input.payload,
        dirtyFields: input.dirtyFields ?? [],
        baseServerSeq: input.baseServerSeq ?? null,
        dependsOnUid: input.dependsOnUid ?? null,
        priority: 20,
        status: 'PENDING',
        retryCount: 0,
        nextRetryAt: null,
        lastErrorCode: null,
        lastErrorMessage: null,
        existingEntityUid: null,
        operationConsentCode: null,
        createdAt: '2026-12-27T08:00:00Z',
        updatedAt: '2026-12-27T08:00:00Z'
      })),
      markPermanentFailure: vi.fn().mockResolvedValue(undefined),
      markRetryableFailure: vi.fn().mockResolvedValue(undefined)
    };
    applierMock = {
      applyPageAtomically: vi.fn().mockResolvedValue({ appliedUpserts: 0, appliedDeletes: 0, domainsChanged: new Set() }),
      applyPushAck: vi.fn().mockResolvedValue(undefined)
    };
    storeMock = { dispatch: vi.fn() };
    logMock = { log: vi.fn(), error: vi.fn() };

    engine = new SyncEngineService(
      dbMock, authMock, connectivityMock, hybridPrefMock,
      apiMock, outboxMock, applierMock, storeMock, logMock
    );
  });

  it('runs resumable bootstrap on first login (NOT_STARTED) then delta pull', async () => {
    outboxMock.getCursorState
      .mockResolvedValueOnce({ ...doneCursor, bootstrapState: 'NOT_STARTED', cursor: 0, snapshotCursor: 0 })
      .mockResolvedValueOnce({ ...doneCursor, cursor: 60 });

    const summary = await engine.ensureInitialized('comm1');

    expect(summary.success).toBe(true);
    expect(apiMock.getCapabilities).toHaveBeenCalledTimes(1);
    expect(apiMock.bootstrapPage).toHaveBeenCalledTimes(2); // LOCALITY + CLIENT
    expect(outboxMock.saveCursorState).toHaveBeenCalledWith(
      expect.objectContaining({ bootstrapState: 'DONE', cursor: 60 })
    );
    expect(apiMock.pullDelta).toHaveBeenCalledWith(60, 300);
  });

  it('transparently re-bootstraps on HTTP 410 GONE without touching sync_outbox', async () => {
    apiMock.pullDelta
      .mockRejectedValueOnce(new HttpErrorResponse({ status: 410, error: { code: 'RESET_REQUIRED' } }))
      .mockResolvedValueOnce({
        nextCursor: 65,
        hasMore: false,
        upserts: [],
        deletes: [],
        serverTimeUtc: '2026-12-27T08:00:00Z'
      });

    const summary = await engine.syncNow({ commercialUsername: 'comm1', requireConsentIfNeeded: false });

    expect(summary.success).toBe(true);
    expect(summary.rebootstrapped).toBe(true);
    expect(apiMock.bootstrapPage).toHaveBeenCalledTimes(2);
    // Vérifie qu'aucune suppression de sync_outbox n'a été exécutée
    expect(dbMock.execute).not.toHaveBeenCalledWith(expect.stringContaining('DELETE FROM sync_outbox'), expect.anything());
  });

  it('fast-path online write applies push ACK immediately without PK rewrite', async () => {
    apiMock.pushBatch.mockResolvedValueOnce({
      serverTimeUtc: '2026-12-27T08:00:00Z',
      latestCursor: 70,
      results: [{
        mutationId: 'mut-2',
        status: 'APPLIED',
        uid: 'client-uid-1',
        serverId: 901,
        serverSeq: 70
      }]
    });

    const outcome = await engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: 'comm1',
        aggregateType: 'CLIENT',
        aggregateUid: 'client-uid-1',
        operation: 'CREATE',
        payload: { firstname: 'Kofi' }
      },
      localResult: { id: 'client-uid-1' }
    });

    expect(outcome.mode).toBe('online');
    expect(applierMock.applyPushAck).toHaveBeenCalledWith(
      expect.objectContaining({ uid: 'client-uid-1', status: 'APPLIED' }),
      'CLIENT',
      'comm1'
    );
  });

  it('falls back cleanly to offline PENDING when fast-path hits a network error (zero data loss)', async () => {
    apiMock.pushBatch.mockRejectedValueOnce(new HttpErrorResponse({ status: 0, statusText: 'Unknown Error' }));

    const outcome = await engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: 'comm1',
        aggregateType: 'CLIENT',
        aggregateUid: 'client-uid-2',
        operation: 'CREATE',
        payload: { firstname: 'Ama' }
      },
      localResult: { id: 'client-uid-2' }
    });

    expect(outcome.mode).toBe('offline');
    expect(outboxMock.markPermanentFailure).not.toHaveBeenCalled();
  });

  it('compensates local state and throws OnlineWriteError when fast-path receives a 4xx business rejection', async () => {
    const compensate = vi.fn().mockResolvedValue(undefined);
    apiMock.pushBatch.mockResolvedValueOnce({
      serverTimeUtc: '2026-12-27T08:00:00Z',
      latestCursor: 71,
      results: [{
        mutationId: 'mut-2',
        status: 'REJECTED',
        uid: 'client-uid-dup',
        errorCode: 'DUPLICATE_ENTITY',
        errorMessage: 'Numéro de téléphone déjà utilisé'
      }]
    });

    await expect(engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: 'comm1',
        aggregateType: 'CLIENT',
        aggregateUid: 'client-uid-dup',
        operation: 'CREATE',
        payload: { phone: '90001122' }
      },
      localResult: { id: 'client-uid-dup' },
      compensate
    })).rejects.toBeInstanceOf(OnlineWriteError);

    expect(compensate).toHaveBeenCalledTimes(1);
    expect(dbMock.execute).toHaveBeenCalledWith('DELETE FROM sync_outbox WHERE mutationId = ?', ['mut-2']);
  });

  it('renouvellement local refuse puis vente deja saisie : la vente part avec le marqueur V112', async () => {
    const renewMutation = {
      mutationId: 'mut-renew-1',
      commercialUsername: 'comm1',
      aggregateType: 'CLIENT',
      aggregateUid: 'client-uid-dormant',
      operation: 'RENEW',
      payload: { firstname: 'Afi' },
      dirtyFields: [],
      dependsOnUid: null,
      baseServerSeq: 1,
      status: 'PENDING',
      priority: 10,
      retryCount: 0
    };
    const saleMutation = {
      mutationId: 'mut-dist-1',
      commercialUsername: 'comm1',
      aggregateType: 'DISTRIBUTION',
      aggregateUid: 'dist-uid-1',
      operation: 'CREATE',
      payload: { clientUid: 'client-uid-dormant', totalAmount: 12000 },
      dirtyFields: [],
      dependsOnUid: 'client-uid-dormant',
      baseServerSeq: 0,
      status: 'PENDING',
      priority: 50,
      retryCount: 0
    };

    outboxMock.fetchReadyBatch
      .mockResolvedValueOnce([renewMutation])
      .mockResolvedValueOnce([saleMutation])
      .mockResolvedValue([]);
    apiMock.pushBatch
      .mockResolvedValueOnce({
        serverTimeUtc: '2026-12-29T08:00:00Z',
        latestCursor: 80,
        results: [{
          mutationId: 'mut-renew-1',
          status: 'REJECTED',
          uid: 'client-uid-dormant',
          errorCode: 'BUSINESS_ERROR',
          errorMessage: 'Renouvellement refusé'
        }]
      })
      .mockResolvedValueOnce({
        serverTimeUtc: '2026-12-29T08:00:00Z',
        latestCursor: 81,
        results: [{
          mutationId: 'mut-dist-1',
          status: 'APPLIED',
          uid: 'dist-uid-1',
          serverId: 501,
          serverSeq: 81
        }]
      });
    dbMock.query.mockImplementation(async (sql: string) => {
      if (String(sql).includes('localRenewalAttemptId')) {
        return { values: [{ localRenewalAttemptId: 'attempt-local-e32' }] };
      }
      return { values: [] };
    });

    const summary = await engine.syncNow({ commercialUsername: 'comm1', requireConsentIfNeeded: false });

    expect(summary.errors.some(e => e.message.includes('Renouvellement refusé'))).toBe(true);
    expect(dbMock.execute).toHaveBeenCalledWith(
      expect.stringContaining(`activationStatus = 'DORMANT'`),
      ['client-uid-dormant']
    );
    expect(apiMock.pushBatch).toHaveBeenCalledTimes(2);
    const salePush = apiMock.pushBatch.mock.calls[1][0];
    expect(salePush.mutations[0].payload.localRenewalAttemptId).toBe('attempt-local-e32');
    expect(applierMock.applyPushAck).toHaveBeenCalledWith(
      expect.objectContaining({ mutationId: 'mut-dist-1', status: 'APPLIED' }),
      'DISTRIBUTION',
      'comm1'
    );
  });

  it('joint la photo de la pièce à la création d’un client, sans la mettre dans la file', async () => {
    dbMock.query.mockImplementation(async (sql: string) =>
      sql.includes('SELECT cardPhoto') ? { values: [{ cardPhoto: 'data:image/jpeg;base64,AAA' }] } : { values: [] });
    const mutation: any = {
      mutationId: 'm1', aggregateType: 'CLIENT', aggregateUid: 'cli-1', operation: 'CREATE',
      payload: { lastname: 'Doe' }, dirtyFields: []
    };

    const wired = await (engine as any).toWireMutation(mutation);

    expect(wired.payload.cardPhoto).toBe('data:image/jpeg;base64,AAA');
    expect(mutation.payload).toEqual({ lastname: 'Doe' });
  });

  it('lit la photo là où la fiche client l’écrit (ExternalStorage)', async () => {
    const read = vi.spyOn(engine as any, 'readFrom').mockResolvedValue({ data: 'BBB' });

    const photo = await (engine as any).readPhotoBase64('Pictures/Elykia/card_photos/card_1.png');

    expect(photo).toBe('BBB');
    expect(read).toHaveBeenCalledWith('Pictures/Elykia/card_photos/card_1.png', Directory.ExternalStorage);
  });
});
