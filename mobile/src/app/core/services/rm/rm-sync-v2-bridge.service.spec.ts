import { describe, expect, it, vi } from 'vitest';
import { HttpErrorResponse } from '@angular/common/http';
import { RmSyncV2BridgeService } from './rm-sync-v2-bridge.service';
import { OnlineWriteError, WriteErrorKind } from '../online-first-write.types';
import { legacySyncUid } from '../../sync-v2/uid.util';

function createQueueMock<T = any>(items: T[] = []) {
  return {
    listPending: vi.fn().mockResolvedValue(items),
    markSynced: vi.fn().mockResolvedValue(undefined),
    markError: vi.fn().mockResolvedValue(undefined),
  };
}

function buildBridge(options: {
  v2Available?: boolean;
  hybrid?: boolean;
  reachable?: boolean;
  assignPending?: any[];
  contactPending?: any[];
  closePending?: any[];
} = {}) {
  let v2Available = options.v2Available ?? true;
  const auth = { currentUser: { username: 'rm001' } };
  const connectivity = {
    checkBackendReachable: vi.fn().mockResolvedValue(options.reachable ?? true),
  };
  const hybridSyncPreference = {
    isHybridSyncEnabled: vi.fn().mockResolvedValue(options.hybrid ?? true),
  };
  const databaseService = {
    ensureReady: vi.fn().mockResolvedValue(undefined),
    execute: vi.fn().mockResolvedValue(undefined),
  };
  const api = {
    pushBatch: vi.fn(),
  };
  const outboxRepo = {
    findById: vi.fn().mockResolvedValue(null),
    enqueue: vi.fn().mockResolvedValue({}),
    markAcked: vi.fn().mockResolvedValue(undefined),
    markPermanentFailure: vi.fn().mockResolvedValue(undefined),
    markRetryableFailure: vi.fn().mockResolvedValue(undefined),
  };
  const syncEngine = {
    get isV2Available() {
      return v2Available;
    },
    markV2Unavailable: vi.fn(() => {
      v2Available = false;
    }),
  };
  const syncErrors = {
    logSyncError: vi.fn().mockResolvedValue('err-1'),
    resolveSyncError: vi.fn().mockResolvedValue(undefined),
  };
  const log = { log: vi.fn().mockResolvedValue(undefined) };

  const assignQueue = createQueueMock(options.assignPending ?? []);
  const contactQueue = createQueueMock(options.contactPending ?? []);
  const fieldControlQueue = createQueueMock([]);
  const tontineFieldControlQueue = createQueueMock([]);
  const carnetQueue = createQueueMock([]);
  const creditCarnetQueue = createQueueMock([]);
  const closeQueue = createQueueMock(options.closePending ?? []);
  const societyShareQueue = createQueueMock([]);

  const bridge = new RmSyncV2BridgeService(
    auth as any,
    connectivity as any,
    hybridSyncPreference as any,
    databaseService as any,
    api as any,
    outboxRepo as any,
    syncEngine as any,
    syncErrors as any,
    log as any,
    assignQueue as any,
    contactQueue as any,
    fieldControlQueue as any,
    tontineFieldControlQueue as any,
    carnetQueue as any,
    creditCarnetQueue as any,
    closeQueue as any,
    societyShareQueue as any
  );

  return {
    bridge,
    api,
    outboxRepo,
    syncEngine,
    syncErrors,
    assignQueue,
    contactQueue,
    closeQueue,
  };
}

describe('RmSyncV2BridgeService (Lot 5 — Unification RM sur sync_outbox)', () => {
  it('enqueues into sync_outbox with deterministic mutationId and applies online fast-path push', async () => {
    const { bridge, api, outboxRepo } = buildBridge();
    const expectedMutId = legacySyncUid('RM_MUT_RM_CLIENT_CONTACT', 'contact-1');
    api.pushBatch.mockResolvedValue({
      results: [
        {
          mutationId: expectedMutId,
          status: 'APPLIED',
          canonicalEntity: { payload: { id: 42, phone: '90112233' } },
        },
      ],
    });

    const outcome = await bridge.enqueueAndTryPush({
      aggregateType: 'RM_CLIENT_CONTACT',
      operation: 'UPDATE',
      localId: 'contact-1',
      payload: { clientId: 42, phone: '90112233' },
    });

    expect(outboxRepo.enqueue).toHaveBeenCalledWith(
      expect.objectContaining({
        mutationId: expectedMutId,
        commercialUsername: 'rm001',
        aggregateType: 'RM_CLIENT_CONTACT',
        operation: 'UPDATE',
      })
    );
    expect(outboxRepo.markAcked).toHaveBeenCalledWith(expectedMutId);
    expect(outcome).toEqual({
      status: 'online',
      mutationId: expectedMutId,
      serverPayload: { id: 42, phone: '90112233' },
    });
  });

  it('throws OnlineWriteError(BUSINESS) when server rejects an RM mutation', async () => {
    const { bridge, api } = buildBridge();
    const expectedMutId = legacySyncUid('RM_MUT_RM_CLOSE_CREDIT', 'close-1');
    api.pushBatch.mockResolvedValue({
      results: [
        {
          mutationId: expectedMutId,
          status: 'REJECTED',
          errorCode: 'VALIDATION_ERROR',
          errorMessage: 'Crédit déjà soldé',
        },
      ],
    });

    await expect(
      bridge.enqueueAndTryPush({
        aggregateType: 'RM_CLOSE_CREDIT',
        operation: 'CLOSE',
        localId: 'close-1',
        payload: { creditId: 99, amount: 5000, isPartial: false },
      })
    ).rejects.toMatchObject({
      name: 'OnlineWriteError',
      kind: WriteErrorKind.BUSINESS,
      message: 'Crédit déjà soldé',
    });
  });

  it('refuses HTTP 404 without falling back to a v1 write path', async () => {
    const { bridge, api, syncEngine } = buildBridge();
    api.pushBatch.mockRejectedValue(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }));

    await expect(bridge.enqueueAndTryPush({
      aggregateType: 'RM_COLLECTOR_ASSIGN',
      operation: 'ASSIGN',
      localId: 'assign-1',
      payload: { clientIds: [1], collector: 'COM002' },
    })).rejects.toMatchObject({
      name: 'OnlineWriteError',
      kind: WriteErrorKind.BUSINESS,
    });

    expect(syncEngine.markV2Unavailable).not.toHaveBeenCalled();
  });

  it('keeps mutation PENDING in sync_outbox when offline or forceOffline is true', async () => {
    const { bridge, api, outboxRepo } = buildBridge({ reachable: false });

    const outcome = await bridge.enqueueAndTryPush({
      aggregateType: 'RM_CLOSE_CREDIT',
      operation: 'CLOSE',
      localId: 'close-offline',
      payload: { creditId: 5, amount: 2500, isPartial: true },
    });

    expect(outboxRepo.enqueue).toHaveBeenCalledTimes(1);
    expect(api.pushBatch).not.toHaveBeenCalled();
    expect(outcome.status).toBe('offline');
  });

  it('flushes pending RM ops across queues in ONE ordered batch (assign -> contact -> close) and handles mixed APPLIED/REJECTED', async () => {
    const assignOp = { localId: 'assign-1', clientIds: [10], collector: 'COM009', transferInProgressCredits: true };
    const contactOp = { localId: 'contact-1', clientId: 10, phone: '90001122', reference: 'RCC-1' };
    const closeOp = { localId: 'close-1', creditId: 55, amount: 3000, isPartial: false, reference: 'RMO-1' };

    const { bridge, api, outboxRepo, assignQueue, contactQueue, closeQueue } = buildBridge({
      assignPending: [assignOp],
      contactPending: [contactOp],
      closePending: [closeOp],
    });

    const assignMutId = legacySyncUid('RM_MUT_RM_COLLECTOR_ASSIGN', 'assign-1');
    const contactMutId = legacySyncUid('RM_MUT_RM_CLIENT_CONTACT', 'contact-1');
    const closeMutId = legacySyncUid('RM_MUT_RM_CLOSE_CREDIT', 'close-1');

    api.pushBatch.mockResolvedValue({
      results: [
        { mutationId: assignMutId, status: 'APPLIED' },
        { mutationId: contactMutId, status: 'APPLIED' },
        { mutationId: closeMutId, status: 'REJECTED', errorCode: 'VALIDATION_ERROR', errorMessage: 'Déjà clos' },
      ],
    });

    const result = await bridge.flushPendingBatch();

    expect(api.pushBatch).toHaveBeenCalledTimes(1);
    const sentTypes = api.pushBatch.mock.calls[0][0].mutations.map((m: any) => m.aggregateType);
    expect(sentTypes).toEqual(['RM_COLLECTOR_ASSIGN', 'RM_CLIENT_CONTACT', 'RM_CLOSE_CREDIT']);

    expect(assignQueue.markSynced).toHaveBeenCalledWith('assign-1');
    expect(contactQueue.markSynced).toHaveBeenCalledWith('contact-1');
    expect(closeQueue.markError).toHaveBeenCalledWith('close-1', 'Déjà clos', 'err-1');
    expect(outboxRepo.markAcked).toHaveBeenCalledWith(assignMutId);
    expect(outboxRepo.markAcked).toHaveBeenCalledWith(contactMutId);
    expect(outboxRepo.markPermanentFailure).toHaveBeenCalledWith(
      closeMutId,
      expect.any(String),
      'rm001',
      'VALIDATION_ERROR',
      'Déjà clos',
      null
    );
    expect(result).toEqual({
      synced: 2,
      failed: 1,
      errors: ['Clôture crédit #55: Déjà clos'],
    });
  });

  it('keeps RM operations pending on HTTP 404 and does not fall back to v1', async () => {
    const { bridge, api, syncEngine, outboxRepo } = buildBridge({
      closePending: [{ localId: 'close-404', creditId: 12, amount: 1000, isPartial: false, reference: 'RMO-404' }],
    });
    api.pushBatch.mockRejectedValue(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }));

    const result = await bridge.flushPendingBatch();

    expect(syncEngine.markV2Unavailable).not.toHaveBeenCalled();
    expect(result?.failed).toBeGreaterThan(0);
    expect(outboxRepo.markRetryableFailure).toHaveBeenCalled();
  });
});
