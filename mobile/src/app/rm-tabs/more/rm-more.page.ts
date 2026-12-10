import { RmPendingSyncCoordinator } from '../../core/services/rm/rm-pending-sync.coordinator';
import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Store } from '@ngrx/store';
import { Subscription } from 'rxjs';
import * as AuthActions from '../../store/auth/auth.actions';
import { AppUpdateService } from '../../core/services/app-update.service';
import { runManualAppUpdate } from '../../core/services/app-update-flow';
import { RmOfflinePackService } from '../../core/services/rm/rm-offline-pack.service';
import { RmScopeService } from '../../core/services/rm/rm-scope.service';
import { RmCloseQueueService } from '../../core/services/rm/rm-close-queue.service';
import { RmCloseSyncService } from '../../core/services/rm/rm-close-sync.service';
import { RmContactQueueService } from '../../core/services/rm/rm-contact-queue.service';
import { RmContactSyncService } from '../../core/services/rm/rm-contact-sync.service';
import { RmFieldControlQueueService } from '../../core/services/rm/rm-field-control-queue.service';
import { RmFieldControlSyncService } from '../../core/services/rm/rm-field-control-sync.service';
import { RmTontineFieldControlQueueService } from '../../core/services/rm/rm-tontine-field-control-queue.service';
import { RmTontineFieldControlSyncService } from '../../core/services/rm/rm-tontine-field-control-sync.service';
import { RmCarnetVerificationQueueService } from '../../core/services/rm/rm-carnet-verification-queue.service';
import { RmCarnetVerificationSyncService } from '../../core/services/rm/rm-carnet-verification-sync.service';
import { RmCreditCarnetVerificationQueueService } from '../../core/services/rm/rm-credit-carnet-verification-queue.service';
import { RmCreditCarnetVerificationSyncService } from '../../core/services/rm/rm-credit-carnet-verification-sync.service';
import { RmCollectorAssignQueueService } from '../../core/services/rm/rm-collector-assign-queue.service';
import { RmCollectorAssignSyncService } from '../../core/services/rm/rm-collector-assign-sync.service';
import { FieldDayPlan, RmOfflinePack } from '../../core/services/rm/rm.models';
import { RmCloseOp } from '../../core/services/rm/rm-close.models';
import { RmContactPatch } from '../../core/services/rm/rm-contact.models';
import { RmFieldControlOp } from '../../core/services/rm/rm-field-control.models';
import { RmTontineFieldControlOp } from '../../core/services/rm/rm-tontine-field-control.models';
import { RmCarnetVerificationOp } from '../../core/services/rm/rm-carnet-verification.models';
import { RmCreditCarnetVerificationOp } from '../../core/services/rm/rm-credit-carnet-verification.models';
import { RmCollectorAssignOp } from '../../core/services/rm/rm-collector-assign.models';
import { RmDailyJournalService } from '../../core/services/rm/rm-daily-journal.service';
import { DataInitializationService } from '../../core/services/data-initialization.service';
import { environment } from 'src/environments/environment';
import { AlertController, LoadingController, ToastController } from '@ionic/angular';
import { SyncErrorService } from '../../core/services/sync-error.service';
import { LoggerService } from '../../core/services/logger.service';
import { AuthService } from '../../core/services/auth.service';
import { SyncLogsExportService } from '../../core/services/sync-logs-export.service';
import { senraiseErrorMessage, SenraiseTestPrintService } from '../../core/printer/senraise-test-print.service';

@Component({
  selector: 'app-rm-more',
  templateUrl: './rm-more.page.html',
  styleUrls: ['./rm-more.page.scss'],
  standalone: false,
})
export class RmMorePage implements OnInit, OnDestroy {
  plan: FieldDayPlan | null = null;
  pack: RmOfflinePack | null = null;
  pendingOps: RmCloseOp[] = [];
  pendingContacts: RmContactPatch[] = [];
  pendingControls: RmFieldControlOp[] = [];
  pendingTontineControls: RmTontineFieldControlOp[] = [];
  pendingCarnetVerifications: RmCarnetVerificationOp[] = [];
  pendingCreditCarnetVerifications: RmCreditCarnetVerificationOp[] = [];
  pendingAssigns: RmCollectorAssignOp[] = [];
  appVersion = environment.version;
  pendingErrorCount = 0;
  updateInProgress = false;
  updateProgressLabel = '';
  senraisePrinterAvailable = false;
  senraisePrinting = false;
  private subs: Subscription[] = [];

  constructor(
    private readonly scope: RmScopeService,
    private readonly packService: RmOfflinePackService,
    private readonly closeQueue: RmCloseQueueService,
    private readonly closeSync: RmCloseSyncService,
    private readonly contactQueue: RmContactQueueService,
    private readonly contactSync: RmContactSyncService,
    private readonly fieldControlQueue: RmFieldControlQueueService,
    private readonly fieldControlSync: RmFieldControlSyncService,
    private readonly tontineFieldControlQueue: RmTontineFieldControlQueueService,
    private readonly tontineFieldControlSync: RmTontineFieldControlSyncService,
    private readonly carnetQueue: RmCarnetVerificationQueueService,
    private readonly carnetSync: RmCarnetVerificationSyncService,
    private readonly creditCarnetQueue: RmCreditCarnetVerificationQueueService,
    private readonly creditCarnetSync: RmCreditCarnetVerificationSyncService,
    private readonly assignQueue: RmCollectorAssignQueueService,
    private readonly assignSync: RmCollectorAssignSyncService,
    private readonly dailyJournal: RmDailyJournalService,
    private readonly store: Store,
    private readonly router: Router,
    private readonly loadingCtrl: LoadingController,
    private readonly toastCtrl: ToastController,
    private readonly alertController: AlertController,
    private readonly appUpdateService: AppUpdateService,
    private readonly cdr: ChangeDetectorRef,
    private readonly syncErrorService: SyncErrorService,
    private readonly syncLogsExport: SyncLogsExportService,
    private readonly dataInitialization: DataInitializationService,
    private readonly rmPendingSync: RmPendingSyncCoordinator,
    private readonly logger: LoggerService,
    private readonly auth: AuthService,
    private readonly senraiseTestPrint: SenraiseTestPrintService
  ) {}

  ngOnInit(): void {
    this.plan = this.scope.getPlan();
    this.pack = this.scope.getPack();
    this.subs.push(
      this.closeQueue.ops$.subscribe(ops => {
        this.pendingOps = ops.filter(o => !o.isSync);
      }),
      this.contactQueue.patches$.subscribe(patches => {
        this.pendingContacts = patches.filter(p => !p.isSync);
      }),
      this.fieldControlQueue.ops$.subscribe(ops => {
        this.pendingControls = ops.filter(o => !o.isSync);
      }),
      this.tontineFieldControlQueue.ops$.subscribe(ops => {
        this.pendingTontineControls = ops.filter(o => !o.isSync);
      }),
      this.carnetQueue.ops$.subscribe(ops => {
        this.pendingCarnetVerifications = ops.filter(o => !o.isSync);
      }),
      this.creditCarnetQueue.ops$.subscribe(ops => {
        this.pendingCreditCarnetVerifications = ops.filter(o => !o.isSync);
      }),
      this.assignQueue.ops$.subscribe(ops => {
        this.pendingAssigns = ops.filter(o => !o.isSync);
      })
    );
    void this.refreshErrorCount();
    void this.loadSenraisePrinter();
  }

  ngOnDestroy(): void {
    this.subs.forEach(s => s.unsubscribe());
  }

  get pendingTotal(): number {
    return this.pendingOps.length
      + this.pendingContacts.length
      + this.pendingControls.length
      + this.pendingTontineControls.length
      + this.pendingCarnetVerifications.length
      + this.pendingCreditCarnetVerifications.length
      + this.pendingAssigns.length;
  }

  async refreshPack(): Promise<void> {
    const loading = await this.loadingCtrl.create({ message: 'Actualisation du pack…', spinner: 'crescent' });
    await loading.present();
    try {
      const result = await this.packService.refreshPack();
      this.pack = result.pack;
      this.plan = this.scope.getPlan();
      await loading.dismiss();
      await this.toast('Pack actualisé', 'success');
    } catch (e: any) {
      await loading.dismiss();
      await this.toast(e?.message || 'Échec actualisation', 'danger');
    }
  }

  async syncPending(): Promise<void> {
    const loading = await this.loadingCtrl.create({ message: 'Synchronisation…', spinner: 'crescent' });
    await loading.present();
    let failed = 0;
    try {
      const assigns = await this.assignSync.syncPending();
      const contacts = await this.contactSync.syncPending();
      const controls = await this.fieldControlSync.syncPending();
      const tontineControls = await this.tontineFieldControlSync.syncPending();
      const carnets = await this.carnetSync.syncPending();
      const creditCarnets = await this.creditCarnetSync.syncPending();
      const closes = await this.closeSync.syncPending();
      const synced = assigns.synced + contacts.synced + controls.synced + tontineControls.synced
        + carnets.synced + creditCarnets.synced + closes.synced;
      failed = assigns.failed + contacts.failed + controls.failed + tontineControls.failed
        + carnets.failed + creditCarnets.failed + closes.failed;
      const firstError = assigns.errors[0]
        || contacts.errors[0]
        || controls.errors[0]
        || tontineControls.errors[0]
        || carnets.errors[0]
        || creditCarnets.errors[0]
        || closes.errors[0];
      if (failed === 0) {
        await this.toast(`${synced} opération(s) synchronisée(s)`, 'success');
      } else {
        await this.toast(
          `${synced} OK · ${failed} échec(s)${firstError ? ' — ' + firstError : ''}`,
          'warning'
        );
      }
    } catch (e: any) {
      failed = Math.max(failed, 1);
      await this.toast(e?.message || 'Échec sync', 'danger');
    }
    if (failed > 0) {
      await this.syncLogsExport.exportSyncLogsAfterSync();
    }
    await this.refreshErrorCount();
    try {
      loading.message = 'Enregistrement du rapport du jour…';
      await this.dailyJournal.saveToday();
      await this.toast('Rapport PDF généré automatiquement', 'success');
    } catch (reportError) {
      console.error(reportError);
      await this.toast('Le rapport du jour n’a pas pu être enregistré.', 'warning');
    } finally {
      await loading.dismiss();
    }
  }

  async downloadDailyReport(): Promise<void> {
    const loading = await this.loadingCtrl.create({ message: 'Enregistrement des données en cours...', spinner: 'crescent' });
    await loading.present();
    try {
      const filename = await this.dailyJournal.saveToday();
      await this.toast(`PDF sauvegardé : ${filename}`, 'success');
    } catch (reportError) {
      console.error(reportError);
      await this.toast('Erreur lors de la sauvegarde du PDF', 'danger');
    } finally {
      await loading.dismiss();
    }
  }

  private async refreshErrorCount(): Promise<void> {
    this.pendingErrorCount = await this.syncErrorService.getPendingErrorsCount();
    this.cdr.markForCheck();
  }

  async changePlan(): Promise<void> {
    await this.router.navigate(['/rm/plan'], { queryParams: { change: '1' } });
  }

  async exportLogs(): Promise<void> {
    const path = await this.logger.exportLogs(this.auth.currentUser?.username ?? null);
    await this.toast(
      path ? `Journal enregistré : Documents/${path}` : "Le journal n'a pas pu être exporté.",
      path ? 'success' : 'danger'
    );
  }

  async backupDatabase(): Promise<void> {
    const loading = await this.loadingCtrl.create({ message: 'Enregistrement de la sauvegarde…', spinner: 'crescent' });
    await loading.present();
    this.dataInitialization.backupDatabase().subscribe({
      next: async (saved) => {
        await loading.dismiss();
        await this.toast(
          saved ? 'Sauvegarde enregistrée.' : 'La sauvegarde n’a pas pu être enregistrée.',
          saved ? 'success' : 'danger'
        );
      },
      error: async () => {
        await loading.dismiss();
        await this.toast('La sauvegarde n’a pas pu être enregistrée.', 'danger');
      }
    });
  }

  /**
   * Ne purge plus rien ici : le nettoyage est fait par AuthEffects, qui conserve toute
   * opération non synchronisée. Si des saisies attendent, on demande confirmation.
   */
  async logout(): Promise<void> {
    if (this.pendingTotal > 0) {
      // Dernière chance d'envoyer les saisies avant de quitter (sans effet hors ligne).
      await this.rmPendingSync.syncNow('déconnexion');
    }
    if (this.pendingTotal > 0) {
      const alert = await this.alertController.create({
        header: 'Saisies non synchronisées',
        message: `${this.pendingTotal} élément(s) n'ont pas encore été envoyés. `
          + "Ils restent sur le téléphone, mais ne partiront qu'après une reconnexion avec du réseau. "
          + "Synchronisez d'abord si possible.",
        buttons: [
          { text: 'Annuler', role: 'cancel' },
          {
            text: 'Se déconnecter quand même',
            role: 'destructive',
            handler: () => {
              this.store.dispatch(AuthActions.logout());
            }
          }
        ]
      });
      await alert.present();
      return;
    }
    this.store.dispatch(AuthActions.logout());
  }

  private async loadSenraisePrinter(): Promise<void> {
    this.senraisePrinterAvailable = await this.senraiseTestPrint.isAvailable();
    this.cdr.markForCheck();
  }

  async printSenraiseTestReceipt(): Promise<void> {
    if (this.senraisePrinting) {
      return;
    }
    this.senraisePrinting = true;
    this.cdr.markForCheck();
    const loading = await this.loadingCtrl.create({
      message: 'Envoi du reçu test…',
      spinner: 'crescent',
    });
    await loading.present();
    try {
      await this.senraiseTestPrint.printSample();
      await loading.dismiss();
      await this.toast('Le terminal a accepté le ticket. Vérifiez le papier qui sort.', 'success');
    } catch (error) {
      await loading.dismiss();
      await this.toast(senraiseErrorMessage(error), 'danger');
    } finally {
      this.senraisePrinting = false;
      this.cdr.markForCheck();
    }
  }

  async checkForAppUpdate(): Promise<void> {
    await runManualAppUpdate(this.appUpdateService, this.alertController, {
      appVersion: this.appVersion,
      notify: (message, color) => this.toast(message, color),
      onState: (busy, label) => {
        this.updateInProgress = busy;
        this.updateProgressLabel = label;
        this.cdr.markForCheck();
      },
    });
  }

  formatOp(op: RmCloseOp): string {
    const kind = op.isPartial ? 'Partiel' : 'Total';
    const amount = new Intl.NumberFormat('fr-FR').format(Math.round(op.amount || 0));
    return `${kind} · ${amount} FCFA`;
  }

  private async toast(message: string, color: string): Promise<void> {
    const t = await this.toastCtrl.create({ message, duration: 2800, color, position: 'top' });
    await t.present();
  }
}
