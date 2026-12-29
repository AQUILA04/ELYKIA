import { Injectable } from '@angular/core';
import { Store } from '@ngrx/store';

import { AuthService } from './auth.service';
import { SyncErrorService } from './sync-error.service';
import { CrashlyticsReporterService } from './crashlytics-reporter.service';
import { updateSyncProgress } from '../../store/sync/sync.actions';
import { ClientService } from './client.service';
import { FinanceMirrorService } from './finance-mirror.service';
import { RemunerationMirrorService } from './remuneration-mirror.service';
import { SyncResult } from '../../models/sync.model';
import { DateFilter } from '../models/date-filter.model';
import { SyncEngineService } from '../sync-v2/sync-engine.service';
import { requireSyncEngine } from '../sync-v2/require-sync-engine';

/**
 * Orchestration unique : Sync Engine v2 (push outbox + delta pull + media).
 * L'ancien circuit v1 n'est plus appelé.
 */
@Injectable({
  providedIn: 'root'
})
export class SyncMasterService {
  constructor(
    private readonly store: Store,
    private readonly authService: AuthService,
    private readonly syncErrorService: SyncErrorService,
    private readonly crashlyticsReporterService: CrashlyticsReporterService,
    private readonly financeMirror: FinanceMirrorService,
    private readonly remunerationMirror: RemunerationMirrorService,
    private readonly clientService: ClientService,
    private readonly syncEngine: SyncEngineService
  ) { }

  async synchronizeAllData(dateFilter?: DateFilter): Promise<SyncResult> {
    const engine = requireSyncEngine(this.syncEngine);
    const startTime = Date.now();
    const commercialUsername = this.authService.currentUser?.username || '';
    const sub = engine.progress$.subscribe(p => {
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
      const summary = await engine.syncNow({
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
        try {
          await this.remunerationMirror.pull();
        } catch (error) {
          await this.syncErrorService.logSyncError(
            'PAYROLL_MIRROR',
            commercialUsername,
            'PULL',
            error,
            { month: 'current' },
            'Ma rémunération',
            { commercialUsername },
          );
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
}
