import { Injector } from '@angular/core';
import { SyncError } from '../../../models/sync.model';
import { RM_SYNC_ENTITY } from './rm-sync-failure';
import { RmCarnetVerificationQueueService } from './rm-carnet-verification-queue.service';
import { RmCarnetVerificationSyncService } from './rm-carnet-verification-sync.service';
import { RmCloseQueueService } from './rm-close-queue.service';
import { RmCloseSyncService } from './rm-close-sync.service';
import { RmCollectorAssignQueueService } from './rm-collector-assign-queue.service';
import { RmCollectorAssignSyncService } from './rm-collector-assign-sync.service';
import { RmContactQueueService } from './rm-contact-queue.service';
import { RmContactSyncService } from './rm-contact-sync.service';
import { RmCreditCarnetVerificationQueueService } from './rm-credit-carnet-verification-queue.service';
import { RmCreditCarnetVerificationSyncService } from './rm-credit-carnet-verification-sync.service';
import { RmFieldControlQueueService } from './rm-field-control-queue.service';
import { RmFieldControlSyncService } from './rm-field-control-sync.service';
import { RmSocietyShareQueueService } from './rm-society-share-queue.service';
import { RmSocietyShareSyncService } from './rm-society-share-sync.service';
import { RmTontineFieldControlQueueService } from './rm-tontine-field-control-queue.service';
import { RmTontineFieldControlSyncService } from './rm-tontine-field-control-sync.service';

interface RmRetryQueue {
  listPending(): Promise<Array<{ localId: string }>>;
}

interface RmRetrySync {
  syncPending(): Promise<unknown>;
}

/**
 * Relance l'envoi de la file RM correspondant à une erreur de synchro.
 * Réussi si l'opération n'est plus en attente après la vague.
 */
export async function retryRmSyncError(injector: Injector, error: SyncError): Promise<boolean> {
  const pair = resolveRmRetryPair(injector, error.entityType);
  if (!pair) {
    return false;
  }
  const pendingBefore = await pair.queue.listPending();
  if (!pendingBefore.some(op => op.localId === error.entityId)) {
    return true;
  }
  await pair.sync.syncPending();
  const pendingAfter = await pair.queue.listPending();
  return !pendingAfter.some(op => op.localId === error.entityId);
}

function resolveRmRetryPair(
  injector: Injector,
  entityType: string
): { queue: RmRetryQueue; sync: RmRetrySync } | null {
  switch (entityType) {
    case RM_SYNC_ENTITY.close:
      return {
        queue: injector.get(RmCloseQueueService),
        sync: injector.get(RmCloseSyncService)
      };
    case RM_SYNC_ENTITY.contact:
      return {
        queue: injector.get(RmContactQueueService),
        sync: injector.get(RmContactSyncService)
      };
    case RM_SYNC_ENTITY.fieldControl:
      return {
        queue: injector.get(RmFieldControlQueueService),
        sync: injector.get(RmFieldControlSyncService)
      };
    case RM_SYNC_ENTITY.tontineFieldControl:
      return {
        queue: injector.get(RmTontineFieldControlQueueService),
        sync: injector.get(RmTontineFieldControlSyncService)
      };
    case RM_SYNC_ENTITY.carnet:
      return {
        queue: injector.get(RmCarnetVerificationQueueService),
        sync: injector.get(RmCarnetVerificationSyncService)
      };
    case RM_SYNC_ENTITY.creditCarnet:
      return {
        queue: injector.get(RmCreditCarnetVerificationQueueService),
        sync: injector.get(RmCreditCarnetVerificationSyncService)
      };
    case RM_SYNC_ENTITY.assign:
      return {
        queue: injector.get(RmCollectorAssignQueueService),
        sync: injector.get(RmCollectorAssignSyncService)
      };
    case RM_SYNC_ENTITY.societyShare:
      return {
        queue: injector.get(RmSocietyShareQueueService),
        sync: injector.get(RmSocietyShareSyncService)
      };
    default:
      return null;
  }
}
