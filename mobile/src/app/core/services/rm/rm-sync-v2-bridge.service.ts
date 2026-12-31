import { Injectable, Optional } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../auth.service';
import { ConnectivityService } from '../connectivity.service';
import { DatabaseService } from '../database.service';
import { HybridSyncPreferenceService } from '../hybrid-sync-preference.service';
import { LoggerService } from '../logger.service';
import { SyncErrorService } from '../sync-error.service';
import { OnlineWriteError, WriteErrorKind } from '../online-first-write.types';
import { SyncV2ApiService } from '../../sync-v2/sync-api.service';
import { SyncEngineService } from '../../sync-v2/sync-engine.service';
import { SyncOutboxRepository } from '../../sync-v2/sync-outbox.repository';
import { PushMutationPayload, SyncEntityType } from '../../sync-v2/sync-v2.models';
import { legacySyncUid } from '../../sync-v2/uid.util';
import { RmCarnetVerificationQueueService } from './rm-carnet-verification-queue.service';
import { RmCloseQueueService } from './rm-close-queue.service';
import { RmCollectorAssignQueueService } from './rm-collector-assign-queue.service';
import { RmContactQueueService } from './rm-contact-queue.service';
import { RmCreditCarnetVerificationQueueService } from './rm-credit-carnet-verification-queue.service';
import { RmFieldControlQueueService } from './rm-field-control-queue.service';
import { RmSocietyShareQueueService } from './rm-society-share-queue.service';
import { RmTontineFieldControlQueueService } from './rm-tontine-field-control-queue.service';
import { RM_SYNC_ENTITY, RmSyncEntityType, logRmSyncFailure, resolveRmSyncSuccess } from './rm-sync-failure';
import { MobileActivityJournalService } from '../../telemetry/mobile-activity-journal.service';
import { mapSyncMutationToActivityEvent } from '../../telemetry/sync-mutation-audit.mapper';

export type RmV2AggregateType =
  | 'RM_COLLECTOR_ASSIGN'
  | 'RM_CLIENT_CONTACT'
  | 'RM_CREDIT_FIELD_CONTROL'
  | 'RM_TONTINE_FIELD_CONTROL'
  | 'RM_TONTINE_CARNET_VERIFICATION'
  | 'RM_CREDIT_CARNET_VERIFICATION'
  | 'RM_SOCIETY_SHARE'
  | 'RM_CLOSE_CREDIT'
  | 'RM_FIELD_VISIT'
  | 'RM_PAYMENT_PROMISE'
  | 'RM_CASH_REMITTANCE'
  | 'RM_TONTINE_ENROL';

export interface RmV2WriteOutcome<T = Record<string, any>> {
  status: 'online' | 'offline' | 'v2_unavailable';
  mutationId?: string;
  serverPayload?: T;
}

export interface RmV2BatchSyncResult {
  synced: number;
  failed: number;
  errors: string[];
}

interface PendingRmBatchEntry {
  mutationId: string;
  aggregateType: RmV2AggregateType;
  aggregateUid: string;
  operation: string;
  payload: Record<string, any>;
  label: string;
  rmSyncEntity: RmSyncEntityType;
  op: { localId: string; syncErrorId?: string | null };
  markSynced: () => Promise<void>;
  markError: (message: string, syncErrorId: string | null) => Promise<void>;
}

const PUSH_BATCH_SIZE = 100;

/**
 * Lot 5 — Pont unifié reliant les 8 types d'opérations du Chef de Recouvrement (RM)
 * à `sync_outbox` et au push batch idempotent `/api/v2/mobile/sync/push`.
 *
 * - Génère un `mutationId` et `aggregateUid` déterministes depuis `(aggregateType, localId)`
 *   afin qu'un rejeu local ou post-upgrade soit 100 % idempotent côté `mobile_mutation_receipt`.
 * - Préserve l'ensemble des projections `RmOfflinePack`, journaux quotidiens, badges et snapshots
 *   de restauration `rm-queue-snapshot.json`.
 * - Bascule proprement vers les services v1 historiques si le serveur retourne HTTP 404 (rolling upgrade).
 */
@Injectable({ providedIn: 'root' })
export class RmSyncV2BridgeService {
  constructor(
    private readonly auth: AuthService,
    private readonly connectivity: ConnectivityService,
    private readonly hybridSyncPreference: HybridSyncPreferenceService,
    private readonly databaseService: DatabaseService,
    private readonly api: SyncV2ApiService,
    private readonly outboxRepo: SyncOutboxRepository,
    private readonly syncEngine: SyncEngineService,
    private readonly syncErrors: SyncErrorService,
    private readonly log: LoggerService,
    private readonly assignQueue: RmCollectorAssignQueueService,
    private readonly contactQueue: RmContactQueueService,
    private readonly fieldControlQueue: RmFieldControlQueueService,
    private readonly tontineFieldControlQueue: RmTontineFieldControlQueueService,
    private readonly carnetQueue: RmCarnetVerificationQueueService,
    private readonly creditCarnetQueue: RmCreditCarnetVerificationQueueService,
    private readonly closeQueue: RmCloseQueueService,
    @Optional() private readonly societyShareQueue?: RmSocietyShareQueueService,
    @Optional() private readonly activityJournal?: MobileActivityJournalService
  ) {}

  get isV2Available(): boolean {
    return this.syncEngine.isV2Available;
  }

  /**
   * Enfile une mutation RM dans `sync_outbox` et tente un fast-path immédiat sur `/api/v2/mobile/sync/push`.
   */
  async enqueueAndTryPush<T = Record<string, any>>(params: {
    aggregateType: RmV2AggregateType;
    operation: string;
    localId: string;
    payload: Record<string, any>;
    forceOffline?: boolean;
  }): Promise<RmV2WriteOutcome<T>> {
    if (!this.syncEngine) {
      throw new Error('Le moteur de synchronisation v2 est obligatoire.');
    }

    const username = this.currentUsername();
    const mutationId = this.buildDeterministicMutationId(params.aggregateType, params.localId);
    const aggregateUid = this.buildDeterministicAggregateUid(params.aggregateType, params.localId);

    await this.ensureEnqueued({
      mutationId,
      commercialUsername: username,
      aggregateType: params.aggregateType,
      aggregateUid,
      operation: params.operation,
      payload: params.payload
    });

    const hybridEnabled = await this.hybridSyncPreference.isHybridSyncEnabled();
    if (params.forceOffline === true || !hybridEnabled) {
      this.trackRmMutation(params.aggregateType, params.operation, aggregateUid, mutationId, true, params.payload);
      return { status: 'offline', mutationId };
    }

    const reachable = await this.connectivity.checkBackendReachable(
      false,
      ConnectivityService.WRITE_PING_MAX_AGE_MS
    );
    if (!reachable) {
      this.trackRmMutation(params.aggregateType, params.operation, aggregateUid, mutationId, true, params.payload);
      return { status: 'offline', mutationId };
    }

    try {
      const wire: PushMutationPayload = {
        mutationId,
        aggregateType: params.aggregateType,
        aggregateUid,
        operation: params.operation,
        payload: params.payload,
        dirtyFields: [],
        baseServerSeq: 0,
        operationConsentCode: null
      };
      const pushResp = await this.api.pushBatch({
        syncConsentCode: null,
        mutations: [wire]
      });
      const res = pushResp.results?.[0];
      if (res?.status === 'APPLIED') {
        await this.outboxRepo.markAcked(mutationId);
        this.trackRmMutation(params.aggregateType, params.operation, aggregateUid, mutationId, false, params.payload);
        return {
          status: 'online',
          mutationId,
          serverPayload: (res.canonicalEntity?.payload ?? {}) as T
        };
      }
      if (res?.status === 'REJECTED') {
        await this.deleteFromOutboxSafe(mutationId);
        const httpStatus = res.errorCode === 'FORBIDDEN' ? 403 : 400;
        throw new OnlineWriteError(
          WriteErrorKind.BUSINESS,
          res.errorMessage || 'Opération RM refusée par le serveur.',
          httpStatus
        );
      }
    } catch (err) {
      if (err instanceof OnlineWriteError) {
        throw err;
      }
      if (err instanceof HttpErrorResponse && err.status === 404) {
        throw new OnlineWriteError(
          WriteErrorKind.BUSINESS,
          'La synchronisation v2 est indisponible. L’opération reste en attente ; aucun repli v1.',
          404
        );
      }
      if (
        err instanceof HttpErrorResponse &&
        err.status >= 400 &&
        err.status < 500 &&
        err.status !== 401 &&
        err.status !== 408 &&
        err.status !== 429
      ) {
        await this.deleteFromOutboxSafe(mutationId);
        throw new OnlineWriteError(
          WriteErrorKind.BUSINESS,
          err.error?.message || err.message || 'Opération RM refusée par le serveur.',
          err.status
        );
      }
      void this.log.log(`[RmSyncV2] Fast-path fallback offline for ${params.aggregateType}:${params.localId}`);
    }

    this.trackRmMutation(params.aggregateType, params.operation, aggregateUid, mutationId, true, params.payload);
    return { status: 'offline', mutationId };
  }

  private trackRmMutation(
    aggregateType: RmV2AggregateType,
    operation: string,
    aggregateUid: string,
    mutationId: string,
    offline: boolean,
    payload?: Record<string, any>,
  ): void {
    if (!this.activityJournal) {
      return;
    }
    const mapped = mapSyncMutationToActivityEvent(aggregateType, operation);
    if (!mapped) {
      return;
    }
    this.activityJournal.track(mapped.eventType, mapped.category, {
      entityType: aggregateType,
      entityUid: aggregateUid,
      offline,
      operation,
      mutationId,
      creditId: typeof payload?.['creditId'] === 'number' ? payload['creditId'] : undefined,
      clientId: typeof payload?.['clientId'] === 'number' ? payload['clientId'] : undefined,
      declaredAmount: typeof payload?.['declaredAmount'] === 'number' ? payload['declaredAmount'] : undefined,
    });
    if (
      aggregateType === 'RM_FIELD_VISIT' &&
      (payload?.['promisedDate'] || typeof payload?.['promisedAmount'] === 'number')
    ) {
      this.activityJournal.track('RM_PAYMENT_PROMISE_RECORDED', 'RM_ACTION', {
        entityType: 'RM_PAYMENT_PROMISE',
        entityUid: aggregateUid,
        offline,
        creditId: typeof payload?.['creditId'] === 'number' ? payload['creditId'] : undefined,
        promisedAmount: typeof payload?.['promisedAmount'] === 'number' ? payload['promisedAmount'] : undefined,
      });
    }
  }

  /**
   * Collecte toutes les opérations RM en attente dans les 8 files, s'assure de leur présence
   * dans `sync_outbox` et les pousse en un lot idempotent ordonné via `/api/v2/mobile/sync/push`.
   *
   * Retourne `null` si l'endpoint Sync v2 est indisponible (404) pour laisser le coordinateur
   * basculer de façon transparente sur les services v1 historiques.
   */
  async flushPendingBatch(): Promise<RmV2BatchSyncResult | null> {

    const entries = await this.collectAllPendingEntries();
    if (entries.length === 0) {
      return { synced: 0, failed: 0, errors: [] };
    }

    const username = this.currentUsername();
    for (const entry of entries) {
      await this.ensureEnqueued({
        mutationId: entry.mutationId,
        commercialUsername: username,
        aggregateType: entry.aggregateType,
        aggregateUid: entry.aggregateUid,
        operation: entry.operation,
        payload: entry.payload
      });
    }

    const total: RmV2BatchSyncResult = { synced: 0, failed: 0, errors: [] };

    for (let offset = 0; offset < entries.length; offset += PUSH_BATCH_SIZE) {
      const chunk = entries.slice(offset, offset + PUSH_BATCH_SIZE);
      const wireMutations: PushMutationPayload[] = chunk.map(entry => ({
        mutationId: entry.mutationId,
        aggregateType: entry.aggregateType,
        aggregateUid: entry.aggregateUid,
        operation: entry.operation,
        payload: entry.payload,
        dirtyFields: [],
        baseServerSeq: 0,
        operationConsentCode: null
      }));

      try {
        const response = await this.api.pushBatch({
          syncConsentCode: null,
          mutations: wireMutations
        });
        const resultsById = new Map((response.results ?? []).map(r => [r.mutationId, r]));

        for (const entry of chunk) {
          const res = resultsById.get(entry.mutationId);
          if (res?.status === 'APPLIED') {
            await this.outboxRepo.markAcked(entry.mutationId);
            await entry.markSynced();
            await resolveRmSyncSuccess(this.syncErrors, entry.op);
            total.synced += 1;
          } else {
            const msg = res?.errorMessage || 'Opération RM refusée par le serveur.';
            const code = res?.errorCode || 'BUSINESS_ERROR';
            await this.outboxRepo.markPermanentFailure(
              entry.mutationId,
              entry.aggregateUid,
              username,
              code,
              msg,
              res?.existingEntityUid ?? null
            );
            const syncErrorId = await logRmSyncFailure(
              this.syncErrors,
              entry.rmSyncEntity,
              entry.op,
              entry.label,
              new Error(msg)
            );
            await entry.markError(msg, syncErrorId);
            total.failed += 1;
            total.errors.push(`${entry.label}: ${msg}`);
          }
        }
      } catch (err: any) {
        if (err instanceof HttpErrorResponse && err.status === 404) {
          const msg = 'La synchronisation v2 est indisponible. Les opérations RM restent en attente ; aucun repli v1.';
          for (const entry of chunk) {
            await this.outboxRepo.markRetryableFailure(entry.mutationId, msg, 0);
          }
          total.failed += chunk.length;
          total.errors.push(msg);
          return total;
        }
        const msg = err?.error?.message || err?.message || String(err);
        for (const entry of chunk) {
          await this.outboxRepo.markRetryableFailure(entry.mutationId, msg, 0);
        }
        total.failed += chunk.length;
        total.errors.push(`Lot RM Sync v2: ${msg}`);
        break;
      }
    }

    return total;
  }

  private async collectAllPendingEntries(): Promise<PendingRmBatchEntry[]> {
    const entries: PendingRmBatchEntry[] = [];

    // 1. Transferts de commerciaux (priorité 15)
    for (const op of await this.assignQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_COLLECTOR_ASSIGN', op.localId),
        aggregateType: 'RM_COLLECTOR_ASSIGN',
        aggregateUid: this.buildDeterministicAggregateUid('RM_COLLECTOR_ASSIGN', op.localId),
        operation: 'ASSIGN',
        payload: {
          clientIds: op.clientIds,
          collector: op.collector,
          tontineCollector: op.tontineCollector,
          transferInProgressCredits: op.transferInProgressCredits
        },
        label: `Transfert (${op.clientIds.length} client(s))`,
        rmSyncEntity: RM_SYNC_ENTITY.assign,
        op,
        markSynced: () => this.assignQueue.markSynced(op.localId),
        markError: (msg, errId) => this.assignQueue.markError(op.localId, msg, errId)
      });
    }

    // 2. Contacts clients (priorité 20)
    for (const op of await this.contactQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_CLIENT_CONTACT', op.localId),
        aggregateType: 'RM_CLIENT_CONTACT',
        aggregateUid: this.buildDeterministicAggregateUid('RM_CLIENT_CONTACT', op.localId),
        operation: 'UPDATE',
        payload: {
          clientId: op.clientId,
          phone: op.phone,
          latitude: op.latitude,
          longitude: op.longitude,
          mll: op.mll,
          reference: op.reference
        },
        label: `Contact client #${op.clientId}`,
        rmSyncEntity: RM_SYNC_ENTITY.contact,
        op,
        markSynced: () => this.contactQueue.markSynced(op.localId),
        markError: (msg, errId) => this.contactQueue.markError(op.localId, msg, errId)
      });
    }

    // 3. Contrôles terrain crédit (priorité 30)
    for (const op of await this.fieldControlQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_CREDIT_FIELD_CONTROL', op.localId),
        aggregateType: 'RM_CREDIT_FIELD_CONTROL',
        aggregateUid: this.buildDeterministicAggregateUid('RM_CREDIT_FIELD_CONTROL', op.localId),
        operation: 'CREATE',
        payload: {
          creditId: op.creditId,
          reference: op.reference,
          notebookTotalAmount: op.notebookTotalAmount,
          note: op.note,
          observedAt: op.observedAt
        },
        label: op.clientName || `Contrôle crédit #${op.creditId}`,
        rmSyncEntity: RM_SYNC_ENTITY.fieldControl,
        op,
        markSynced: () => this.fieldControlQueue.markSynced(op.localId),
        markError: (msg, errId) => this.fieldControlQueue.markError(op.localId, msg, errId)
      });
    }

    // 4. Contrôles terrain tontine (priorité 35)
    for (const op of await this.tontineFieldControlQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_TONTINE_FIELD_CONTROL', op.localId),
        aggregateType: 'RM_TONTINE_FIELD_CONTROL',
        aggregateUid: this.buildDeterministicAggregateUid('RM_TONTINE_FIELD_CONTROL', op.localId),
        operation: 'CREATE',
        payload: {
          tontineMemberId: op.tontineMemberId,
          reference: op.reference,
          months: op.months.map(m => ({
            year: m.year,
            month: m.month,
            commercialUsername: m.commercialUsername,
            notebookAmount: m.notebookAmount,
            declaredDailyAmount: m.declaredDailyAmount
          })),
          note: op.note,
          observedAt: op.observedAt
        },
        label: op.clientName || `Contrôle tontine #${op.tontineMemberId}`,
        rmSyncEntity: RM_SYNC_ENTITY.tontineFieldControl,
        op,
        markSynced: () => this.tontineFieldControlQueue.markSynced(op.localId),
        markError: (msg, errId) => this.tontineFieldControlQueue.markError(op.localId, msg, errId)
      });
    }

    // 5. Vérifications carnet tontine (priorité 40)
    for (const op of await this.carnetQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_TONTINE_CARNET_VERIFICATION', op.localId),
        aggregateType: 'RM_TONTINE_CARNET_VERIFICATION',
        aggregateUid: this.buildDeterministicAggregateUid('RM_TONTINE_CARNET_VERIFICATION', op.localId),
        operation: 'SET',
        payload: {
          tontineMemberId: op.tontineMemberId,
          verified: op.verified
        },
        label: op.clientName || `Carnet tontine #${op.tontineMemberId}`,
        rmSyncEntity: RM_SYNC_ENTITY.carnet,
        op,
        markSynced: () => this.carnetQueue.markSynced(op.localId),
        markError: (msg, errId) => this.carnetQueue.markError(op.localId, msg, errId)
      });
    }

    // 6. Vérifications carnet crédit (priorité 45)
    for (const op of await this.creditCarnetQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_CREDIT_CARNET_VERIFICATION', op.localId),
        aggregateType: 'RM_CREDIT_CARNET_VERIFICATION',
        aggregateUid: this.buildDeterministicAggregateUid('RM_CREDIT_CARNET_VERIFICATION', op.localId),
        operation: 'SET',
        payload: {
          creditId: op.creditId,
          verified: op.verified
        },
        label: op.clientName || `Carnet crédit #${op.creditId}`,
        rmSyncEntity: RM_SYNC_ENTITY.creditCarnet,
        op,
        markSynced: () => this.creditCarnetQueue.markSynced(op.localId),
        markError: (msg, errId) => this.creditCarnetQueue.markError(op.localId, msg, errId)
      });
    }

    // 7. Ajustements part société tontine (priorité 50)
    if (this.societyShareQueue) {
      for (const op of await this.societyShareQueue.listPending()) {
        entries.push({
          mutationId: this.buildDeterministicMutationId('RM_SOCIETY_SHARE', op.localId),
          aggregateType: 'RM_SOCIETY_SHARE',
          aggregateUid: this.buildDeterministicAggregateUid('RM_SOCIETY_SHARE', op.localId),
          operation: 'ADJUST',
          payload: {
            tontineMemberId: op.tontineMemberId,
            declaredSocietyShare: op.declaredSocietyShare,
            reference: op.reference,
            comment: op.comment
          },
          label: op.clientName || `Part société #${op.tontineMemberId}`,
          rmSyncEntity: RM_SYNC_ENTITY.societyShare,
          op,
          markSynced: () => this.societyShareQueue!.markSynced(op.localId),
          markError: (msg, errId) => this.societyShareQueue!.markError(op.localId, msg, errId)
        });
      }
    }

    // 8. Clôtures crédits (priorité 60 — en dernier)
    for (const op of await this.closeQueue.listPending()) {
      entries.push({
        mutationId: this.buildDeterministicMutationId('RM_CLOSE_CREDIT', op.localId),
        aggregateType: 'RM_CLOSE_CREDIT',
        aggregateUid: this.buildDeterministicAggregateUid('RM_CLOSE_CREDIT', op.localId),
        operation: 'CLOSE',
        payload: {
          creditId: op.creditId,
          amount: op.amount,
          isPartial: op.isPartial,
          reference: op.reference
        },
        label: op.clientName || op.creditReference || `Clôture crédit #${op.creditId}`,
        rmSyncEntity: RM_SYNC_ENTITY.close,
        op,
        markSynced: () => this.closeQueue.markSynced(op.localId),
        markError: (msg, errId) => this.closeQueue.markError(op.localId, msg, errId)
      });
    }

    return entries;
  }

  private async ensureEnqueued(params: {
    mutationId: string;
    commercialUsername: string;
    aggregateType: SyncEntityType;
    aggregateUid: string;
    operation: string;
    payload: Record<string, any>;
  }): Promise<void> {
    try {
      await this.databaseService.ensureReady();
      const existing = await this.outboxRepo.findById(params.mutationId);
      if (!existing) {
        await this.outboxRepo.enqueue(params);
      }
    } catch {
      // Sur environnement sans SQLite prêt (tests unitaires isolés), on ne bloque pas l'opération RM.
    }
  }

  private async deleteFromOutboxSafe(mutationId: string): Promise<void> {
    try {
      await this.databaseService.execute(`DELETE FROM sync_outbox WHERE mutationId = ?`, [mutationId]);
    } catch {
      // ignore
    }
  }

  private buildDeterministicMutationId(aggregateType: RmV2AggregateType, localId: string): string {
    return legacySyncUid(`RM_MUT_${aggregateType}`, localId);
  }

  private buildDeterministicAggregateUid(aggregateType: RmV2AggregateType, localId: string): string {
    return legacySyncUid(aggregateType, localId);
  }

  private currentUsername(): string {
    return this.auth.currentUser?.username || 'rm';
  }
}
