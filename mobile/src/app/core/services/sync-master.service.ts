import { TontineSocietyShareService } from './tontine-society-share.service';
import { Injectable, Optional } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Store } from '@ngrx/store';

import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { DatabaseService } from './database.service';
import { SyncErrorService } from './sync-error.service';
import { SyncArchiveService } from './sync-archive.service';
import { CrashlyticsReporterService } from './crashlytics-reporter.service';
import { updateSyncProgress } from '../../store/sync/sync.actions';

// Domain Specific Services
import { LocalitySyncService } from './sync/locality-sync.service';
import { ClientSyncService } from './sync/client-sync.service';
import { AccountSyncService } from './sync/account-sync.service';
import { OrderSyncService } from './sync/order-sync.service';
import { DistributionSyncService } from './sync/distribution-sync.service';
import { RecoverySyncService } from './sync/recovery-sync.service';
import { TontineMemberSyncService } from './sync/tontine-member-sync.service';
import { TontineCollectionSyncService } from './sync/tontine-collection-sync.service';
import { TontineDeliverySyncService } from './sync/tontine-delivery-sync.service';
import { ReliquatSyncService } from './sync/reliquat-sync.service';
import { ReliquatService } from './reliquat.service';
import { firstValueFrom } from 'rxjs';
import { ClientService } from './client.service';
import { FinanceMirrorService } from './finance-mirror.service';
import { SyncConsentPresenterService } from '../../features/sync-consent/sync-consent-presenter.service';

import {
  SyncResult,
  SyncBatchResult
} from '../../models/sync.model';
import { DateFilter } from '../models/date-filter.model';
import { SyncEngineService } from '../sync-v2/sync-engine.service';


@Injectable({
  providedIn: 'root'
})
export class SyncMasterService {
  private readonly baseUrl = environment.apiUrl;

  // State for dependency management
  private failedClientIds: string[] = [];
  private failedDistributionIds: string[] = [];
  private failedTontineMemberIds: string[] = [];

  constructor(
    private readonly http: HttpClient,
    private readonly store: Store,
    private readonly authService: AuthService,
    private readonly databaseService: DatabaseService,
    private readonly syncErrorService: SyncErrorService,
    private readonly syncArchiveService: SyncArchiveService,
    private readonly crashlyticsReporterService: CrashlyticsReporterService,
    private readonly financeMirror: FinanceMirrorService,
    // Domain Services
    private readonly localitySyncService: LocalitySyncService,
    private readonly clientSyncService: ClientSyncService,
    private readonly accountSyncService: AccountSyncService,
    private readonly orderSyncService: OrderSyncService,
    private readonly distributionSyncService: DistributionSyncService,
    private readonly recoverySyncService: RecoverySyncService,
    private readonly tontineMemberSyncService: TontineMemberSyncService,
    private readonly tontineCollectionSyncService: TontineCollectionSyncService,
    private readonly tontineDeliverySyncService: TontineDeliverySyncService,
    private readonly reliquatSyncService: ReliquatSyncService,
    private readonly reliquatService: ReliquatService,
    private readonly syncConsentPresenter: SyncConsentPresenterService,
    private readonly clientService: ClientService,
    @Optional() private readonly societyShareService?: TontineSocietyShareService,
    @Optional() private readonly syncEngine?: SyncEngineService
  ) { }

  /**
   * Orchestrates the complete synchronization process via Sync Engine v2
   * (Push Outbox topologique + Delta Pull monotone + Media Outbox).
   */
  async synchronizeAllData(dateFilter?: DateFilter): Promise<SyncResult> {
    if (this.syncEngine) {
      const startTime = Date.now();
      const commercialUsername = this.authService.currentUser?.username || '';
      const sub = this.syncEngine.progress$.subscribe(p => {
        this.store.dispatch(updateSyncProgress({
          progress: {
            currentPhase: p.phase === 'IDLE' ? 'completed' : 'clients',
            totalItems: p.totalItems,
            processedItems: p.processedItems,
            percentage: p.percentage
          }
        }));
      });

      try {
        const summary = await this.syncEngine.syncNow({
          commercialUsername,
          requireConsentIfNeeded: true,
          reason: dateFilter ? 'automatic-filtered' : 'automatic'
        });

        if (commercialUsername) {
          await this.clientService.reconcileCreditInProgress(commercialUsername);
          try {
            await this.financeMirror.pull();
          } catch (error) {
            console.error('[SyncMaster] Copie des versements impossible', error);
          }
        }

        this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'completed', percentage: 100 } }));

        const syncResult: SyncResult = {
          success: summary.success,
          totalProcessed: summary.pushedApplied + summary.pushedRejected + summary.pulledUpserts + summary.pulledDeletes,
          successCount: summary.pushedApplied + summary.pulledUpserts,
          errorCount: summary.pushedRejected + summary.errors.length,
          errors: await this.syncErrorService.getSyncErrors(),
          duration: summary.durationMs || (Date.now() - startTime)
        };
        await this.crashlyticsReporterService.reportSyncErrors(syncResult);
        return syncResult;
      } finally {
        sub.unsubscribe();
      }
    }

    const syncConsentCode = await this.syncConsentPresenter.requireConsentBeforeSync();

    const startTime = Date.now();
    this.resetState();

    // Propager le syncConsentCode à tous les sync services financiers
    if (syncConsentCode) {
      this.distributionSyncService.setSyncConsentCode(syncConsentCode);
      this.recoverySyncService.setSyncConsentCode(syncConsentCode);
      this.orderSyncService.setSyncConsentCode(syncConsentCode);
      this.tontineMemberSyncService.setSyncConsentCode(syncConsentCode);
      this.tontineCollectionSyncService.setSyncConsentCode(syncConsentCode);
      this.tontineDeliverySyncService.setSyncConsentCode(syncConsentCode);
    }

    // Initialize Result Object
    const batchResult: SyncBatchResult = {
      localitiesSync: { success: 0, errors: 0 },
      clientsSync: { success: 0, errors: 0 },
      updatedClientsSync: { success: 0, errors: 0 }, // Included in clientsSync in new arch, but kept for structure
      updatedPhotoClientsSync: { success: 0, errors: 0 }, // Included in clientsSync
      updatedPhotoUrlClientsSync: { success: 0, errors: 0 }, // Included in clientsSync
      distributionsSync: { success: 0, errors: 0 },
      recoveriesSync: { success: 0, errors: 0 },
      accountsSync: { success: 0, errors: 0 },
      ordersSync: { success: 0, errors: 0 },
      tontineMembersSync: { success: 0, errors: 0 },
      tontineCollectionsSync: { success: 0, errors: 0 },
      tontineDeliveriesSync: { success: 0, errors: 0 },
      reliquatsSync: { success: 0, errors: 0 },
    };

    try {
      // 0. Archive old sync logs before new sync
      await this.syncArchiveService.archiveOldErrors();

      // 1. Calculate Total Items for Progress
      const totalItems = await this.calculateTotalItems();
      let processedItems = 0;
      // Removed invalid 'starting' phase
      this.store.dispatch(updateSyncProgress({ progress: { totalItems, processedItems, percentage: 0 } }));

      // 2. Les versements et les écarts sont copiés en fin de synchronisation.
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'localities' } }));
      const locResult = await this.localitySyncService.syncAll();
      batchResult.localitiesSync = { success: locResult.success, errors: locResult.errors };
      processedItems += (locResult.success + locResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 4. Sync Clients (Includes Create, Update, Photos, Locations)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'clients' } }));
      const clientResult = await this.clientSyncService.syncAll(20, dateFilter);
      batchResult.clientsSync = { success: clientResult.success, errors: clientResult.errors };
      this.failedClientIds = clientResult.failedIds; // Capture failed IDs for dependencies
      processedItems += (clientResult.success + clientResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 5. Sync Accounts
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'accounts' } }));
      const accountResult = await this.accountSyncService.syncAll();
      batchResult.accountsSync = { success: accountResult.success, errors: accountResult.errors };
      processedItems += (accountResult.success + accountResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 6. Sync Orders (Depends on Clients)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'orders' } }));
      this.orderSyncService.setFailedClientIds(this.failedClientIds);
      const orderResult = await this.orderSyncService.syncAll();
      batchResult.ordersSync = { success: orderResult.success, errors: orderResult.errors };
      processedItems += (orderResult.success + orderResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 7. Sync Closing Recoveries (CRITICAL STEP)
      // Sync recoveries for closed distributions FIRST to ensure server closes old distributions
      // before we try to create new ones.
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'recoveries' } }));
      const closingRecResult = await this.recoverySyncService.syncClosingRecoveries();
      batchResult.recoveriesSync.success += closingRecResult.success;
      batchResult.recoveriesSync.errors += closingRecResult.errors;
      processedItems += (closingRecResult.success + closingRecResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 8. Sync Distributions (Depends on Clients)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'distributions' } }));
      this.distributionSyncService.setFailedClientIds(this.failedClientIds);
      const distResult = await this.distributionSyncService.syncAll(50, dateFilter);
      batchResult.distributionsSync = { success: distResult.success, errors: distResult.errors };
      this.failedDistributionIds = distResult.failedIds; // Capture failed IDs for Recoveries
      processedItems += (distResult.success + distResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 9. Sync Remaining Recoveries (Depends on Clients AND Distributions)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'recoveries' } }));
      this.recoverySyncService.setFailedClientIds(this.failedClientIds);
      this.recoverySyncService.setFailedDistributionIds(this.failedDistributionIds);
      const recResult = await this.recoverySyncService.syncAll(50, dateFilter);
      batchResult.recoveriesSync.success += recResult.success;
      batchResult.recoveriesSync.errors += recResult.errors;
      processedItems += (recResult.success + recResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 9.5 Sync Reliquats (Depends on Clients & Recoveries)
      // Pull d'abord (soldes créés ailleurs), puis upload des lignes locales non syncées.
      // Le pull ne remplace pas une ligne isSync=0.
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'reliquats' } }));
      const commercialUsername = this.authService.currentUser?.username || '';
      if (commercialUsername) {
        try {
          await firstValueFrom(this.reliquatService.refreshReliquatsFromServer(commercialUsername));
        } catch (error) {
          console.error('[SyncMaster] Reliquat pull failed, upload continues', error);
        }
      }
      this.reliquatSyncService.setFailedClientIds(this.failedClientIds);
      const reliquatResult = await this.reliquatSyncService.syncAll(50, dateFilter);
      batchResult.reliquatsSync = { success: reliquatResult.success, errors: reliquatResult.errors };
      processedItems += (reliquatResult.success + reliquatResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 10. Sync Tontine Members (Depends on Clients)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'tontine-members' } }));
      // Assuming TontineMemberSyncService has setFailedClientIds (if not, it needs to be added)
      // For now, we assume the pattern holds. If the method is missing in the service, it should be added.
      if (typeof (this.tontineMemberSyncService as any).setFailedClientIds === 'function') {
        (this.tontineMemberSyncService as any).setFailedClientIds(this.failedClientIds);
      }
      const tmResult = await this.tontineMemberSyncService.syncAll(50, dateFilter);
      batchResult.tontineMembersSync = { success: tmResult.success, errors: tmResult.errors };
      this.failedTontineMemberIds = tmResult.failedIds;
      processedItems += (tmResult.success + tmResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 11. Sync Tontine Collections (Depends on Tontine Members)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'tontine-collections' } }));
      this.tontineCollectionSyncService.setFailedMemberIds(this.failedTontineMemberIds);
      const tcResult = await this.tontineCollectionSyncService.syncAll(50, dateFilter);
      batchResult.tontineCollectionsSync = { success: tcResult.success, errors: tcResult.errors };
      processedItems += (tcResult.success + tcResult.errors);
      this.updateProgress(processedItems, totalItems);

      // 11b. Parts société saisies hors ligne sur la fiche membre (avant les commandes, dont le plafond dépend).
      if (this.societyShareService) {
        try {
          await this.societyShareService.syncPending();
        } catch (error) {
          console.error('SyncMaster: envoi des parts société en attente impossible', error);
        }
      }

      // 12. Sync Tontine Deliveries (Depends on Tontine Members)
      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'tontine-deliveries' } }));
      this.tontineDeliverySyncService.setFailedMemberIds(this.failedTontineMemberIds);
      const tdResult = await this.tontineDeliverySyncService.syncAll(50, dateFilter);
      batchResult.tontineDeliveriesSync = { success: tdResult.success, errors: tdResult.errors };
      processedItems += (tdResult.success + tdResult.errors);
      this.updateProgress(processedItems, totalItems);

      if (commercialUsername) {
        await this.clientService.reconcileCreditInProgress(commercialUsername);
        try {
          await this.financeMirror.pull();
        } catch (error) {
          console.error('[SyncMaster] Copie des versements impossible', error);
        }
      }

      this.store.dispatch(updateSyncProgress({ progress: { currentPhase: 'completed', percentage: 100 } }));

      // Final Report
      const duration = Date.now() - startTime;
      const totalSuccess = this.sumSuccess(batchResult);
      const totalErrors = this.sumErrors(batchResult);

      const syncResult: SyncResult = {
        success: totalErrors === 0,
        totalProcessed: totalSuccess + totalErrors,
        successCount: totalSuccess,
        errorCount: totalErrors,
        errors: await this.syncErrorService.getSyncErrors(),
        duration
      };

      // Report errors to Crashlytics
      await this.crashlyticsReporterService.reportSyncErrors(syncResult);

      return syncResult;

    } catch (error) {
      console.error('Erreur critique lors de l\'orchestration de la synchronisation:', error);
      throw error;
    }
  }

  // ==================== HELPERS ====================

  private resetState() {
    this.failedClientIds = [];
    this.failedDistributionIds = [];
    this.failedTontineMemberIds = [];
  }

  private updateProgress(processed: number, total: number) {
    const percentage = total > 0 ? (processed / total) * 100 : 0;
    this.store.dispatch(updateSyncProgress({ progress: { processedItems: processed, percentage } }));
  }

  private async calculateTotalItems(): Promise<number> {
    const counts = await Promise.all([
      this.localitySyncService.getUnsyncedCount(),
      this.clientSyncService.getUnsyncedCount(),
      this.clientSyncService.getUpdatedCount(),
      this.clientSyncService.getUpdatedInfoCount(),
      // Note: Photos/Urls/Locations counts might need specific methods if not covered by getUpdatedCount
      this.accountSyncService.getUnsyncedCount(),
      this.accountSyncService.getUpdatedCount(),
      this.orderSyncService.getUnsyncedCount(),
      this.distributionSyncService.getUnsyncedCount(),
      this.recoverySyncService.getUnsyncedCount(),
      this.tontineMemberSyncService.getUnsyncedCount(),
      this.tontineMemberSyncService.getUpdatedCount(),
      this.tontineCollectionSyncService.getUnsyncedCount(),
      this.tontineDeliverySyncService.getUnsyncedCount(),
      this.reliquatSyncService.getUnsyncedCount()
    ]);

    return counts.reduce((sum, count) => sum + count, 0);
  }

  private sumSuccess(result: SyncBatchResult): number {
    return Object.values(result).reduce((sum, val) => sum + (val.success || 0), 0);
  }

  private sumErrors(result: SyncBatchResult): number {
    return Object.values(result).reduce((sum, val) => sum + (val.errors || 0), 0);
  }
}
