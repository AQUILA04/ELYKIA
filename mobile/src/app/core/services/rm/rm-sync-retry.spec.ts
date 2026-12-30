import { Injector } from '@angular/core';
import { retryRmSyncError } from './rm-sync-retry';
import { RM_SYNC_ENTITY } from './rm-sync-failure';
import { RmTontineFieldControlQueueService } from './rm-tontine-field-control-queue.service';
import { RmTontineFieldControlSyncService } from './rm-tontine-field-control-sync.service';
import { SyncError } from '../../../models/sync.model';

describe('retryRmSyncError', () => {
  const error = {
    entityType: RM_SYNC_ENTITY.tontineFieldControl,
    entityId: 'tfc-1'
  } as SyncError;

  it('returns true when the operation is no longer pending', async () => {
    const queue = {
      listPending: jasmine.createSpy('listPending').and.resolveTo([])
    };
    const sync = {
      syncPending: jasmine.createSpy('syncPending')
    };
    const injector = {
      get: (token: unknown) => token === RmTontineFieldControlQueueService ? queue : sync
    } as unknown as Injector;

    await expectAsync(retryRmSyncError(injector, error)).toBeResolvedTo(true);
    expect(sync.syncPending).not.toHaveBeenCalled();
  });

  it('resyncs the tontine queue and succeeds when the op leaves the pending list', async () => {
    const queue = {
      listPending: jasmine.createSpy('listPending').and.returnValues(
        Promise.resolve([{ localId: 'tfc-1' }]),
        Promise.resolve([])
      )
    };
    const sync = {
      syncPending: jasmine.createSpy('syncPending').and.resolveTo({ synced: 1, failed: 0, errors: [] })
    };
    const injector = {
      get: (token: unknown) => {
        if (token === RmTontineFieldControlQueueService) {
          return queue;
        }
        if (token === RmTontineFieldControlSyncService) {
          return sync;
        }
        return null;
      }
    } as unknown as Injector;

    await expectAsync(retryRmSyncError(injector, error)).toBeResolvedTo(true);
    expect(sync.syncPending).toHaveBeenCalled();
  });

  it('fails when the operation is still pending after the retry', async () => {
    const queue = {
      listPending: jasmine.createSpy('listPending').and.resolveTo([{ localId: 'tfc-1' }])
    };
    const sync = {
      syncPending: jasmine.createSpy('syncPending').and.resolveTo({ synced: 0, failed: 1, errors: ['x'] })
    };
    const injector = {
      get: (token: unknown) => token === RmTontineFieldControlQueueService ? queue : sync
    } as unknown as Injector;

    await expectAsync(retryRmSyncError(injector, error)).toBeResolvedTo(false);
  });
});
