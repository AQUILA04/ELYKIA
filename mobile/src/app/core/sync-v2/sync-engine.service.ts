import { Injectable, Optional } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { BehaviorSubject, Observable } from 'rxjs';
import { Store } from '@ngrx/store';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { Filesystem, Directory } from '@capacitor/filesystem';
import { DatabaseService } from '../services/database.service';
import { AuthService } from '../services/auth.service';
import { ConnectivityService } from '../services/connectivity.service';
import { HybridSyncPreferenceService } from '../services/hybrid-sync-preference.service';
import { LoggerService } from '../services/logger.service';
import { SyncConsentPresenterService } from '../../features/sync-consent/sync-consent-presenter.service';
import * as ClientActions from '../../store/client/client.actions';
import * as ArticleActions from '../../store/article/article.actions';
import * as DistributionActions from '../../store/distribution/distribution.actions';
import * as RecoveryActions from '../../store/recovery/recovery.actions';
import * as CommercialStockActions from '../../store/commercial-stock/commercial-stock.actions';
import * as TontineActions from '../../store/tontine/tontine.actions';
import { OnlineWriteError, WriteErrorKind } from '../services/online-first-write.types';
import { SyncV2ApiService } from './sync-api.service';
import { SyncApplierService } from './sync-applier.service';
import { EnqueueMutationInput, SyncOutboxRepository } from './sync-outbox.repository';
import { OutboxSendGuard } from './outbox-send-guard';
import { mapSyncMutationToActivityEvent } from '../telemetry/sync-mutation-audit.mapper';
import { MobileActivityJournalService } from '../telemetry/mobile-activity-journal.service';
import {
  OutboxMutation,
  PushMutationResult,
  SyncCursorState,
  SyncCycleSummary,
  SyncEngineProgress,
  SyncEntityType
} from './sync-v2.models';

export interface EnqueueWriteOptions<T> {
  mutation: EnqueueMutationInput;
  /** Statements SQLite de mise à jour de la projection locale (exécutés dans la MÊME transaction que l'outbox). */
  projectionStatements: capSQLiteSet[];
  /** Résultat retourné immédiatement à l'UI. */
  localResult: T;
  /** Compensation SQLite exécutée si le fast-path online retourne un refus métier 4xx immédiat. */
  compensateStatements?: capSQLiteSet[];
  /** Si true, force l'enregistrement local sans tenter de fast-path réseau immédiat. */
  forceOffline?: boolean;
}

export interface EnqueueAfterLocalWriteOptions<T> {
  mutation: EnqueueMutationInput;
  localResult: T;
  /** Callback de compensation locale exécuté si le fast-path online retourne un refus métier 4xx. */
  compensate?: () => Promise<void>;
  forceOffline?: boolean;
}

export interface EnqueueWriteOutcome<T> {
  data: T;
  mutationId: string;
  mode: 'online' | 'offline';
  serverResult?: PushMutationResult;
}

/**
 * Moteur unique de synchronisation mobile ELYKIA (Sync Engine v2).
 *
 * Remplace les 10 anciens services concurrents (`DataInitializationService`, `SyncMasterService`,
 * `SyncOrchestratorService`, `SequentialSyncManager`, `SynchronizationService`, `SyncManagerService`,
 * `OnlineListRefreshService`, `OnlineFirstWriteCoordinator`, `DataCleanerService`, `RollbackManagerService`) :
 *
 * 1. **Bootstrap résumable** (1re connexion ou curseur expiré > 35 j) sans purge de `sync_outbox`.
 * 2. **Push batch topologique & idempotent** (un seul `sync_uid` permanent, 0 `id_mappings`, 0 PK rewrite).
 * 3. **Delta Pull monotone** en < 1 seconde (curseur atomique + Guarded UPSERT + merge par champ).
 * 4. **Écriture unifiée Local-First + Fast-Path opportuniste** (1 seul chemin online/offline).
 */
@Injectable({
  providedIn: 'root'
})
export class SyncEngineService {
  private readonly progressSubject = new BehaviorSubject<SyncEngineProgress>({
    phase: 'IDLE',
    message: 'Prêt',
    percentage: 0,
    processedItems: 0,
    totalItems: 0
  });
  readonly progress$: Observable<SyncEngineProgress> = this.progressSubject.asObservable();

  private readonly pendingCountSubject = new BehaviorSubject<number>(0);
  readonly pendingCount$: Observable<number> = this.pendingCountSubject.asObservable();

  private readonly errorCountSubject = new BehaviorSubject<number>(0);
  readonly errorCount$: Observable<number> = this.errorCountSubject.asObservable();

  private inFlightSync: Promise<SyncCycleSummary> | null = null;
  private v2Available = true;

  get isV2Available(): boolean {
    return true;
  }

  /** @deprecated Plus de bascule v1. Conservé pour les anciens appelants. */
  markV2Unavailable(): void {
    this.v2Available = false;
  }

  constructor(
    private readonly databaseService: DatabaseService,
    private readonly authService: AuthService,
    private readonly connectivityService: ConnectivityService,
    private readonly hybridSyncPreference: HybridSyncPreferenceService,
    private readonly api: SyncV2ApiService,
    private readonly outboxRepo: SyncOutboxRepository,
    private readonly applier: SyncApplierService,
    private readonly store: Store,
    private readonly log: LoggerService,
    @Optional() private readonly syncConsentPresenter?: SyncConsentPresenterService,
    private readonly sendGuard: OutboxSendGuard = new OutboxSendGuard(),
    @Optional() private readonly activityJournal?: MobileActivityJournalService
  ) {}

  /**
   * Point d'entrée de l'écran de démarrage (`InitialLoadingPage`) :
   * - Hors ligne : valide la présence de la base locale et entre directement sans rien purger.
   * - 1re connexion (ou bootstrap interrompu) : exécute/reprend le bootstrap keyset résumable,
   *   puis enchaîne un delta pull pour capter les changements survenus pendant le bootstrap.
   * - Démarrages suivants : exécute directement `syncNow()` (delta < 1 s).
   */
  async ensureInitialized(commercialUsername?: string): Promise<SyncCycleSummary> {
    const username = commercialUsername ?? this.authService.currentUser?.username ?? '';
    if (!username) {
      throw new Error('Utilisateur commercial non identifié.');
    }
    await this.databaseService.ensureReady();
    await this.refreshBadges(username);

    const reachable = await this.connectivityService.checkBackendReachable(true);
    if (!reachable) {
      this.emitProgress({ phase: 'IDLE', message: 'Mode hors ligne actif', percentage: 100, processedItems: 0, totalItems: 0 });
      return this.emptySummary(true, 0);
    }

    const cursorState = await this.outboxRepo.getCursorState(username);
    if (cursorState.bootstrapState !== 'DONE') {
      await this.runResumableBootstrap(username, cursorState);
    }

    return this.syncNow({ commercialUsername: username, requireConsentIfNeeded: false, reason: 'startup' });
  }

  /**
   * Exécute un cycle complet single-flight :
   * 1. Push des mutations `sync_outbox` prêtes (par lots topologiques).
   * 2. Pull delta incrémental jusqu'à `hasMore === false` (re-bootstrap transparent sur `410 GONE`).
   * 3. Upload asynchrone des médias en attente (`media_outbox`).
   * 4. Rafraîchissement ciblé du store NgRx uniquement pour les domaines touchés.
   */
  async syncNow(options: {
    commercialUsername?: string;
    requireConsentIfNeeded?: boolean;
    reason?: string;
  } = {}): Promise<SyncCycleSummary> {
    if (this.inFlightSync) {
      return this.inFlightSync;
    }

    const username = options.commercialUsername ?? this.authService.currentUser?.username ?? '';
    if (!username) {
      return this.emptySummary(false, 0);
    }

    const reason = options.reason ?? 'manual';
    this.inFlightSync = this.executeSyncCycle(username, options.requireConsentIfNeeded ?? true, reason)
      .then((summary) => {
        const errorCount = summary.pushedRejected + (summary.errors?.length ?? 0);
        const eventType = !summary.success
          ? 'SYNC_PUSH_FAILED'
          : errorCount > 0
            ? 'SYNC_PUSH_PARTIAL_ERROR'
            : 'SYNC_PUSH_SUCCESS';
        this.activityJournal?.track(eventType, 'SYNC', {
          message: `Sync (${reason}) : ${summary.pushedApplied} envoyée(s), ${errorCount} erreur(s), ${summary.pulledUpserts} MAJ`,
          pushedApplied: summary.pushedApplied,
          pushedRejected: summary.pushedRejected,
          pulledUpserts: summary.pulledUpserts,
          pulledDeletes: summary.pulledDeletes,
          durationMs: summary.durationMs,
          offline: false,
        });
        void this.activityJournal?.flush();
        return summary;
      })
      .catch((err) => {
        this.activityJournal?.track('SYNC_PUSH_FAILED', 'SYNC', {
          message: `Échec sync (${reason}) : ${err instanceof Error ? err.message : String(err)}`.slice(0, 500),
        });
        throw err;
      })
      .finally(() => {
        this.inFlightSync = null;
      });
    return this.inFlightSync;
  }

  /**
   * Chemin unique d'écriture métier (remplace `OnlineFirstWriteCoordinator`) :
   * 1. Écrit dans UNE SEULE transaction SQLite la projection locale ET l'entrée `sync_outbox`.
   * 2. Si le mode hybride est actif et le réseau joignable (et `!forceOffline`), tente un
   *    fast-path immédiat de cette mutation sur `/api/v2/mobile/sync/push` :
   *    - `APPLIED` -> ACK + entité canonique serveur, retourne `mode: 'online'`.
   *    - `REJECTED` (refus métier 4xx) -> exécute `compensateStatements` + supprime la mutation
   *      de l'outbox et relance l'erreur métier au formulaire.
   *    - Erreur réseau / timeout -> conserve la mutation en `PENDING` (zéro perte, zéro orphelin)
   *      et retourne `mode: 'offline'`.
   */
  async enqueueAndOptionallyFlush<T>(options: EnqueueWriteOptions<T>): Promise<EnqueueWriteOutcome<T>> {
    await this.databaseService.ensureReady();
    const { mutation, statement: outboxStmt } = this.outboxRepo.buildEnqueueStatement(options.mutation);

    // 1. Transaction SQLite atomique : projection locale + outbox
    await this.databaseService.executeSet([...options.projectionStatements, outboxStmt]);
    await this.refreshBadges(options.mutation.commercialUsername);

    const outcome = await this.tryFastPathPush(
      mutation,
      options.localResult,
      options.forceOffline === true,
      options.compensateStatements && options.compensateStatements.length > 0
        ? async () => {
            await this.databaseService.executeSet([
              ...options.compensateStatements!,
              { statement: `DELETE FROM sync_outbox WHERE mutationId = ?`, values: [mutation.mutationId] }
            ]);
          }
        : undefined
    );
    this.trackMutationAudit(mutation, outcome.mode === 'offline');
    return outcome;
  }

  /**
   * Variante ergonomique pour les repositories dont l'écriture SQLite multi-tables
   * vient d'être effectuée avec un `id` UUIDv7 permanent : enregistre la mutation dans
   * `sync_outbox` (avec coalescence pour UPDATE_INFO/UPDATE_LOCATION) et tente le fast-path.
   */
  async enqueueAfterLocalWrite<T>(options: EnqueueAfterLocalWriteOptions<T>): Promise<EnqueueWriteOutcome<T>> {
    await this.databaseService.ensureReady();
    const mutation = await this.outboxRepo.enqueue(options.mutation);
    await this.refreshBadges(options.mutation.commercialUsername);

    const outcome = await this.tryFastPathPush(
      mutation,
      options.localResult,
      options.forceOffline === true,
      options.compensate
        ? async () => {
            await options.compensate!();
            await this.databaseService.execute(`DELETE FROM sync_outbox WHERE mutationId = ?`, [mutation.mutationId]);
          }
        : undefined
    );
    this.trackMutationAudit(mutation, outcome.mode === 'offline');
    return outcome;
  }

  private trackMutationAudit(mutation: OutboxMutation, offline: boolean): void {
    if (!this.activityJournal) {
      return;
    }
    const mapped = mapSyncMutationToActivityEvent(mutation.aggregateType, mutation.operation);
    if (!mapped) {
      return;
    }
    this.activityJournal.track(mapped.eventType, mapped.category, {
      entityType: mutation.aggregateType,
      entityUid: mutation.aggregateUid,
      offline,
      operation: mutation.operation,
      mutationId: mutation.mutationId,
    });
  }

  async cancelUnsentCreate(aggregateUid: string): Promise<void> {
    await this.outboxRepo.deleteUnsentCreate(aggregateUid);
  }

  async enqueueClientMedia(params: {
    entityUid: string;
    fieldName: 'profilPhoto' | 'cardPhoto';
    localFilePath: string;
    commercialUsername: string;
    cardType?: string;
    cardNumber?: string;
  }): Promise<void> {
    await this.databaseService.ensureReady();
    await this.outboxRepo.enqueueMedia({ entityType: 'CLIENT', ...params });
  }

  private async tryFastPathPush<T>(
    mutation: OutboxMutation,
    localResult: T,
    forceOffline: boolean,
    compensateFn?: () => Promise<void>
  ): Promise<EnqueueWriteOutcome<T>> {
    const hybridEnabled = await this.hybridSyncPreference.isHybridSyncEnabled();
    if (hybridEnabled && !forceOffline) {
      const reachable = await this.connectivityService.checkBackendReachable(
        false,
        ConnectivityService.WRITE_PING_MAX_AGE_MS
      );
      if (reachable) {
        // La saisie a pu changer pendant le test de connexion : on envoie la version enregistrée.
        const claimed = await this.sendGuard.claim(async () => {
          const current = await this.outboxRepo.findById(mutation.mutationId);
          return current ? [current] : [];
        });
        if (claimed.length === 0) {
          return { data: localResult, mutationId: mutation.mutationId, mode: 'offline' };
        }
        try {
          const pushResp = await this.api.pushBatch({
            syncConsentCode: null,
            mutations: [await this.toWireMutation(claimed[0])]
          });
          const res = pushResp.results?.[0];
          if (res?.status === 'APPLIED') {
            await this.applier.applyPushAck(res, mutation.aggregateType, mutation.commercialUsername);
            await this.refreshBadges(mutation.commercialUsername);
            this.refreshNgRxDomains(new Set([mutation.aggregateType]), mutation.commercialUsername);
            return { data: localResult, mutationId: mutation.mutationId, mode: 'online', serverResult: res };
          }
          if (res?.status === 'REJECTED') {
            if (compensateFn) {
              await compensateFn();
            } else {
              await this.outboxRepo.markPermanentFailure(
                mutation.mutationId,
                mutation.aggregateUid,
                mutation.commercialUsername,
                res.errorCode ?? 'BUSINESS_ERROR',
                res.errorMessage ?? 'Opération refusée par le serveur.',
                res.existingEntityUid
              );
              await this.restoreClientAfterRejectedRenewal(mutation);
            }
            await this.refreshBadges(mutation.commercialUsername);
            throw new OnlineWriteError(
              WriteErrorKind.BUSINESS,
              res.errorMessage || 'Opération refusée par le serveur.',
              400
            );
          }
        } catch (err) {
          if (err instanceof OnlineWriteError) {
            throw err;
          }
          if (err instanceof HttpErrorResponse && err.status === 404) {
            void this.log.log('[SyncEngine] Endpoint /api/v2/mobile/sync/push absent (404) : aucun repli v1');
            throw new OnlineWriteError(
              WriteErrorKind.BUSINESS,
              'La synchronisation v2 est indisponible. Réessayez plus tard ; aucune opération n’est envoyée par l’ancien circuit.',
              404
            );
          } else if (err instanceof HttpErrorResponse && err.status >= 400 && err.status < 500 && err.status !== 401 && err.status !== 408 && err.status !== 429) {
            throw new OnlineWriteError(
              WriteErrorKind.BUSINESS,
              err.error?.message || err.message || 'Opération refusée par le serveur.',
              err.status
            );
          } else {
            void this.log.log(`[SyncEngine] Fast-path fallback offline for ${mutation.aggregateType}:${mutation.aggregateUid}`);
          }
        } finally {
          this.sendGuard.release(claimed);
        }
      }
    }

    return { data: localResult, mutationId: mutation.mutationId, mode: 'offline' };
  }

  async refreshBadges(commercialUsername?: string): Promise<void> {
    const username = commercialUsername ?? this.authService.currentUser?.username ?? '';
    if (!username) {
      return;
    }
    const [pending, errors] = await Promise.all([
      this.outboxRepo.countPending(username),
      this.outboxRepo.countErrors(username)
    ]);
    this.pendingCountSubject.next(pending);
    this.errorCountSubject.next(errors);
  }

  // --------------------------------------------------------------------------
  // Internals : Bootstrap résumable, Push DAG, Pull Delta, Media Outbox
  // --------------------------------------------------------------------------

  private async executeSyncCycle(
    username: string,
    requireConsentIfNeeded: boolean,
    reason: string
  ): Promise<SyncCycleSummary> {
    const startedAt = Date.now();
    const summary: SyncCycleSummary = {
      success: true,
      pushedApplied: 0,
      pushedRejected: 0,
      pulledUpserts: 0,
      pulledDeletes: 0,
      rebootstrapped: false,
      domainsChanged: [],
      serverOverriddenNoticeCount: 0,
      durationMs: 0,
      errors: []
    };
    const domainsChanged = new Set<SyncEntityType>();

    try {
      await this.databaseService.ensureReady();

      // 1. Consentement de synchro uniquement si des mutations financières attendent
      let syncConsentCode: string | null = null;
      if (requireConsentIfNeeded && this.syncConsentPresenter) {
        const hasFinancial = await this.outboxRepo.hasPendingFinancialMutations(username);
        if (hasFinancial) {
          syncConsentCode = await this.syncConsentPresenter.requireConsentBeforeSync();
        }
      }

      // 2. PHASE PUSH (par lots topologiques)
      this.emitProgress({ phase: 'PUSHING', message: 'Envoi des opérations en attente...', percentage: 15, processedItems: 0, totalItems: 0 });
      await this.runPushPhase(username, syncConsentCode, summary, domainsChanged);

      // 3. PHASE PULL DELTA (boucle jusqu'à hasMore = false ; 410 GONE -> re-bootstrap préservant outbox)
      this.emitProgress({ phase: 'PULLING', message: 'Récupération des mises à jour serveur...', percentage: 60, processedItems: 0, totalItems: 0 });
      await this.runPendingEntityRefreshes(username);
      await this.runPullPhase(username, summary, domainsChanged);

      // 4. PHASE MÉDIAS (non bloquante)
      this.emitProgress({ phase: 'MEDIA', message: 'Synchronisation des photos...', percentage: 90, processedItems: 0, totalItems: 0 });
      await this.runMediaPhase(username);

      // 5. Nettoyage périodique des ACK anciens (> 7j) et rafraîchissement ciblé NgRx
      await this.outboxRepo.pruneOldAcked(7);
      await this.refreshBadges(username);
      this.refreshNgRxDomains(domainsChanged, username);

      summary.domainsChanged = Array.from(domainsChanged);
      summary.success = summary.errors.length === 0 && summary.pushedRejected === 0;
      summary.durationMs = Date.now() - startedAt;

      this.emitProgress({
        phase: 'IDLE',
        message: 'Synchronisation terminée',
        percentage: 100,
        processedItems: summary.pushedApplied + summary.pulledUpserts,
        totalItems: summary.pushedApplied + summary.pulledUpserts,
        lastSyncedAt: new Date().toISOString()
      });

      void this.log.log(
        `[SyncEngine] Cycle (${reason}) terminé en ${summary.durationMs}ms : ` +
        `push=${summary.pushedApplied} ok / ${summary.pushedRejected} refus, ` +
        `pull=${summary.pulledUpserts} upserts / ${summary.pulledDeletes} deletes`
      );
      return summary;
    } catch (error: any) {
      summary.success = false;
      summary.durationMs = Date.now() - startedAt;
      summary.errors.push({ message: error?.message ?? String(error) });
      this.emitProgress({
        phase: 'ERROR',
        message: 'Erreur de synchronisation',
        percentage: 0,
        processedItems: 0,
        totalItems: 0,
        lastError: error?.message ?? String(error)
      });
      void this.log.error('[SyncEngine] Cycle failed', error);
      return summary;
    }
  }

  /**
   * Relit une fois les référentiels marqués par une montée de schéma (ex. substituts en v66).
   * Le marqueur reste tant que la relecture n'est pas complète : hors ligne, elle reprendra.
   */
  private async runPendingEntityRefreshes(username: string): Promise<void> {
    try {
      const pending = (await this.databaseService.query('SELECT entityType FROM sync_entity_refresh')).values ?? [];
      for (const row of pending) {
        const entityType = row.entityType as SyncEntityType;
        const caps = await this.api.getCapabilities();
        let afterId = 0;
        let hasMore = true;
        while (hasMore) {
          const page = await this.api.bootstrapPage(entityType, afterId, caps.maxBatchSize, caps.latestCursor);
          await this.applier.applyPageAtomically(page.items, [], null, username);
          hasMore = page.hasMore;
          afterId = page.nextAfterId ?? afterId;
        }
        await this.databaseService.execute('DELETE FROM sync_entity_refresh WHERE entityType = ?', [entityType]);
      }
    } catch (error) {
      console.warn('Relecture de référentiel reportée', error);
    }
  }

  private async runResumableBootstrap(username: string, currentState: SyncCursorState): Promise<void> {
    const startedAt = Date.now();
    this.activityJournal?.track('SYNC_BOOTSTRAP_STARTED', 'SYNC', {
      offline: false,
      resumeEntity: currentState.bootstrapEntity ?? null,
    });
    try {
      const caps = await this.api.getCapabilities();
      const order = caps.bootstrapOrder;
      const startIndex = currentState.bootstrapEntity
        ? Math.max(0, order.indexOf(currentState.bootstrapEntity))
        : 0;
      let snapshotCursor = currentState.snapshotCursor > 0 ? currentState.snapshotCursor : caps.latestCursor;

      for (let i = startIndex; i < order.length; i++) {
        const entityType = order[i];
        let afterId = i === startIndex && currentState.bootstrapEntity === entityType
          ? currentState.bootstrapAfterId
          : 0;
        let hasMore = true;

        while (hasMore) {
          const pct = Math.round(((i + 0.5) / order.length) * 100);
          this.emitProgress({
            phase: 'BOOTSTRAPPING',
            message: `Initialisation : ${entityType}...`,
            percentage: pct,
            processedItems: i,
            totalItems: order.length,
            currentEntity: entityType
          });

          const page = await this.api.bootstrapPage(entityType, afterId, caps.maxBatchSize, snapshotCursor);
          if (snapshotCursor === 0 && page.snapshotCursor > 0) {
            snapshotCursor = page.snapshotCursor;
          }
          hasMore = page.hasMore;
          afterId = page.nextAfterId ?? afterId;

          const nextState: SyncCursorState = {
            commercialUsername: username,
            scope: 'MAIN',
            cursor: snapshotCursor,
            bootstrapState: 'IN_PROGRESS',
            bootstrapEntity: entityType,
            bootstrapAfterId: afterId,
            snapshotCursor,
            lastSyncedAt: new Date().toISOString()
          };

          await this.applier.applyPageAtomically(page.items, [], nextState, username);
        }
      }

      // Bootstrap achevé : on enregistre bootstrapState = 'DONE' et le cursor = snapshotCursor
      await this.outboxRepo.saveCursorState({
        commercialUsername: username,
        scope: 'MAIN',
        cursor: snapshotCursor,
        bootstrapState: 'DONE',
        bootstrapEntity: null,
        bootstrapAfterId: 0,
        snapshotCursor,
        lastSyncedAt: new Date().toISOString()
      });
      this.activityJournal?.track('SYNC_BOOTSTRAP_SUCCESS', 'SYNC', {
        offline: false,
        snapshotCursor,
        durationMs: Date.now() - startedAt,
      });
    } catch (err) {
      this.activityJournal?.track('SYNC_BOOTSTRAP_FAILED', 'SYNC', {
        message: `Échec bootstrap : ${err instanceof Error ? err.message : String(err)}`.slice(0, 500),
      });
      throw err;
    }
  }

  private async runPushPhase(
    username: string,
    syncConsentCode: string | null,
    summary: SyncCycleSummary,
    domainsChanged: Set<SyncEntityType>
  ): Promise<void> {
    const batchSize = 50;
    let guard = 0;

    while (guard < 40) {
      guard++;
      const batch = await this.sendGuard.claim(() => this.outboxRepo.fetchReadyBatch(username, batchSize));
      if (batch.length === 0) {
        break;
      }

      try {
        const wired = [];
        for (const mutation of batch) {
          wired.push(await this.toWireMutation(mutation));
        }
        const response = await this.api.pushBatch({
          syncConsentCode,
          mutations: wired
        });

        const byId = new Map<string, OutboxMutation>(batch.map(m => [m.mutationId, m]));
        for (const res of response.results ?? []) {
          const original = byId.get(res.mutationId);
          if (!original) {
            continue;
          }
          if (res.status === 'APPLIED') {
            await this.applier.applyPushAck(res, original.aggregateType, username);
            summary.pushedApplied++;
            domainsChanged.add(original.aggregateType);
            if (res.serverOverriddenFields?.length) {
              summary.serverOverriddenNoticeCount++;
            }
          } else {
            await this.outboxRepo.markPermanentFailure(
              original.mutationId,
              original.aggregateUid,
              username,
              res.errorCode ?? 'REJECTED',
              res.errorMessage ?? 'Mutation refusée par le serveur.',
              res.existingEntityUid
            );
            await this.restoreClientAfterRejectedRenewal(original);
            summary.pushedRejected++;
            summary.errors.push({
              mutationId: original.mutationId,
              entityType: original.aggregateType,
              message: res.errorMessage ?? 'Mutation refusée par le serveur.'
            });
          }
        }
      } catch (err: any) {
        // Erreur réseau / 5xx : backoff exponentiel sur toutes les mutations du lot, on stoppe la boucle push
        for (const m of batch) {
          await this.outboxRepo.markRetryableFailure(m.mutationId, err?.message ?? 'Erreur réseau', m.retryCount);
        }
        summary.errors.push({ message: err?.message ?? 'Erreur réseau lors du push' });
        break;
      } finally {
        this.sendGuard.release(batch);
      }
    }
  }

  private async runPullPhase(
    username: string,
    summary: SyncCycleSummary,
    domainsChanged: Set<SyncEntityType>
  ): Promise<void> {
    let cursorState = await this.outboxRepo.getCursorState(username);
    let hasMore = true;
    let guard = 0;

    while (hasMore && guard < 100) {
      guard++;
      try {
        const pullResp = await this.api.pullDelta(cursorState.cursor, 300);
        const nextCursorState: SyncCursorState = {
          ...cursorState,
          cursor: pullResp.nextCursor,
          bootstrapState: 'DONE',
          lastSyncedAt: pullResp.serverTimeUtc || new Date().toISOString()
        };

        const applied = await this.applier.applyPageAtomically(
          pullResp.upserts ?? [],
          pullResp.deletes ?? [],
          nextCursorState,
          username
        );

        summary.pulledUpserts += applied.appliedUpserts;
        summary.pulledDeletes += applied.appliedDeletes;
        applied.domainsChanged.forEach(d => domainsChanged.add(d));

        cursorState = nextCursorState;
        hasMore = pullResp.hasMore;
      } catch (err) {
        if (err instanceof HttpErrorResponse && err.status === 410) {
          // Curseur expiré (> 35 jours hors ligne) : re-bootstrap transparent en préservant sync_outbox !
          void this.log.log('[SyncEngine] HTTP 410 GONE — re-bootstrap transparent (sync_outbox préservée)');
          summary.rebootstrapped = true;
          const resetState: SyncCursorState = {
            commercialUsername: username,
            scope: 'MAIN',
            cursor: 0,
            bootstrapState: 'IN_PROGRESS',
            bootstrapEntity: null,
            bootstrapAfterId: 0,
            snapshotCursor: 0,
            lastSyncedAt: null
          };
          await this.outboxRepo.saveCursorState(resetState);
          await this.runResumableBootstrap(username, resetState);
          cursorState = await this.outboxRepo.getCursorState(username);
          hasMore = true;
          continue;
        }
        throw err;
      }
    }
  }

  private async runMediaPhase(username: string): Promise<void> {
    const pending = await this.outboxRepo.fetchPendingMedia(username, 5);
    for (const item of pending) {
      try {
        const base64Data = await this.readPhotoBase64(item.localFilePath);
        if (!base64Data) {
          await this.outboxRepo.markMediaAcked(item.mediaId);
          continue;
        }
        await this.api.pushClientMedia(item.mediaId, {
          clientUid: item.entityUid,
          profilPhoto: item.fieldName === 'profilPhoto' ? base64Data : undefined,
          cardPhoto: item.fieldName === 'cardPhoto' ? base64Data : undefined,
          cardType: item.cardType,
          cardNumber: item.cardNumber
        });
        await this.outboxRepo.markMediaAcked(item.mediaId);
      } catch (err: any) {
        await this.outboxRepo.markMediaFailed(item.mediaId, err?.message ?? 'Échec upload photo');
      }
    }
  }

  private refreshNgRxDomains(domains: Set<SyncEntityType>, commercialUsername: string): void {
    if (domains.has('ARTICLE')) {
      this.store.dispatch(ArticleActions.loadArticles());
    }
    if (domains.has('COMMERCIAL_STOCK')) {
      this.store.dispatch(CommercialStockActions.loadCommercialStock({ commercialUsername }));
    }
    if (domains.has('CLIENT')) {
      this.store.dispatch(ClientActions.loadClients({ commercialUsername }));
    }
    if (domains.has('DISTRIBUTION')) {
      this.store.dispatch(DistributionActions.loadDistributions({ commercialUsername }));
    }
    if (domains.has('RECOVERY')) {
      this.store.dispatch(RecoveryActions.loadRecoveries({ commercialUsername }));
    }
    if (
      domains.has('TONTINE_SESSION') ||
      domains.has('TONTINE_MEMBER') ||
      domains.has('TONTINE_COLLECTION') ||
      domains.has('TONTINE_DELIVERY')
    ) {
      this.store.dispatch(TontineActions.loadTontineSession());
    }
  }

  private readFrom(path: string, directory: Directory) {
    return Filesystem.readFile({ path, directory });
  }

  private async readPhotoBase64(pathOrData: string): Promise<string> {
    if (pathOrData.startsWith('data:') || pathOrData.startsWith('/9j/') || pathOrData.startsWith('iVBOR')) {
      return pathOrData;
    }
    // Les fiches clients écrivent leurs photos dans ExternalStorage ; Data couvre les fichiers mis en cache.
    let read;
    try {
      read = await this.readFrom(pathOrData, Directory.ExternalStorage);
    } catch {
      read = await this.readFrom(pathOrData, Directory.Data);
    }
    return typeof read.data === 'string' ? read.data : '';
  }

  /**
   * Le serveur exige la photo de la pièce dès la création : elle est jointe à l'envoi,
   * sans être recopiée dans la file. Illisible, la fiche part sans elle et le serveur dit pourquoi.
   */
  private async attachCardPhoto(mutation: OutboxMutation, payload: Record<string, any>): Promise<void> {
    if (mutation.aggregateType !== 'CLIENT' || mutation.operation !== 'CREATE' || payload['cardPhoto']) {
      return;
    }
    try {
      const result = await this.databaseService.query(
        'SELECT cardPhoto FROM clients WHERE id = ?',
        [mutation.aggregateUid]
      );
      const stored = result.values?.[0]?.cardPhoto;
      const photo = stored ? await this.readPhotoBase64(String(stored)) : '';
      if (photo) {
        payload['cardPhoto'] = photo;
      }
    } catch (error) {
      console.warn('Photo de pièce illisible', error);
    }
  }

  private async toWireMutation(m: OutboxMutation) {
    const payload = { ...(m.payload ?? {}) };
    const attemptId = await this.resolveLocalRenewalAttemptId(m, payload);
    if (attemptId) {
      payload['localRenewalAttemptId'] = attemptId;
    }
    await this.attachCardPhoto(m, payload);
    return {
      mutationId: m.mutationId,
      aggregateType: m.aggregateType,
      aggregateUid: m.aggregateUid,
      operation: m.operation,
      payload,
      dirtyFields: m.dirtyFields,
      baseServerSeq: m.baseServerSeq,
      operationConsentCode: m.operationConsentCode
    };
  }

  /**
   * RG-22 : un renouvellement refusé remet la fiche en DORMANT.
   * Le marqueur localRenewalAttemptId reste pour que la vente déjà saisie
   * parte encore avec X-Local-Renewal-Attempt-Id et crée l'anomalie V112.
   */
  private async restoreClientAfterRejectedRenewal(mutation: OutboxMutation): Promise<void> {
    if (mutation.aggregateType !== 'CLIENT' || mutation.operation !== 'RENEW') {
      return;
    }
    await this.databaseService.execute(
      `UPDATE clients
       SET activationStatus = 'DORMANT', pendingRenewal = 0, updatedInfo = 0
       WHERE id = ?`,
      [mutation.aggregateUid]
    );
  }

  private async resolveLocalRenewalAttemptId(
    mutation: OutboxMutation,
    payload: Record<string, any>
  ): Promise<string | null> {
    if (mutation.aggregateType === 'CLIENT' && mutation.operation === 'RENEW') {
      return null;
    }
    const clientUid = mutation.aggregateType === 'CLIENT'
      ? mutation.aggregateUid
      : (payload['clientUid'] ?? payload['clientId'] ?? null);
    if (!clientUid) {
      return null;
    }
    const result = await this.databaseService.query(
      'SELECT localRenewalAttemptId FROM clients WHERE id = ?',
      [String(clientUid)]
    );
    const value = result.values?.[0]?.localRenewalAttemptId;
    return value ? String(value) : null;
  }

  private emitProgress(progress: SyncEngineProgress): void {
    this.progressSubject.next(progress);
  }

  private emptySummary(success: boolean, durationMs: number): SyncCycleSummary {
    return {
      success,
      pushedApplied: 0,
      pushedRejected: 0,
      pulledUpserts: 0,
      pulledDeletes: 0,
      rebootstrapped: false,
      domainsChanged: [],
      serverOverriddenNoticeCount: 0,
      durationMs,
      errors: []
    };
  }

  private isNetworkError(err: any): boolean {
    const msg = String(err?.message ?? '').toLowerCase();
    return msg.includes('network') || msg.includes('timeout') || msg.includes('fetch') || msg.includes('offline');
  }
}
