import { Router } from '@angular/router';
import { Store } from '@ngrx/store';
import { selectAutomaticSyncStatus } from '../../../../store/sync/sync.selectors';
import { Observable, Subscription, combineLatest, of } from 'rxjs';
import { PrintingService } from '../../../../core/services/printing.service';
import { RapportJournalierService, DailyReportData } from '../../services/rapport-journalier.service';
import { Printer } from '@bcyesil/capacitor-plugin-printer';
import {
  IonBadge,
  IonButton,
  IonContent,
  IonFooter,
  IonIcon,
  IonInput,
  IonItem,
  IonLabel,
  IonSegment,
  IonSegmentButton,
  IonSpinner,
  IonToolbar,
  LoadingController,
  ToastController,
} from '@ionic/angular';
import { CommonModule, DecimalPipe, registerLocaleData } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Component, OnInit, LOCALE_ID, ChangeDetectionStrategy, ChangeDetectorRef, OnDestroy, ViewChild } from '@angular/core';
import { CdkVirtualScrollViewport, ScrollingModule } from '@angular/cdk/scrolling';
import localeFr from '@angular/common/locales/fr';
import localeFrExtra from '@angular/common/locales/extra/fr';
import { DatabaseService } from '../../../../core/services/database.service';
import * as html2pdf from 'html2pdf.js';
import { PdfReportService } from '../../../../core/services/pdf-report.service';
import { SyncStatus } from '../../../../models/sync.model';
import * as KpiActions from '../../../../store/kpi/kpi.actions';
import * as KpiSelectors from '../../../../store/kpi/kpi.selectors';
import { selectAuthUser } from '../../../../store/auth/auth.selectors';
import { map, take, filter, distinctUntilChanged, tap, withLatestFrom } from 'rxjs/operators';
import { Storage } from '@ionic/storage-angular';

// Store Imports
import * as DistributionActions from '../../../../store/distribution/distribution.actions';
import * as DistributionSelectors from '../../../../store/distribution/distribution.selectors';
import * as RecoveryActions from '../../../../store/recovery/recovery.actions';
import * as RecoverySelectors from '../../../../store/recovery/recovery.selectors';
import * as ClientActions from '../../../../store/client/client.actions';
import * as ClientSelectors from '../../../../store/client/client.selectors';
import * as TontineActions from '../../../../store/tontine/tontine.actions';
import * as TontineSelectors from '../../../../store/tontine/tontine.selectors';
import { deliveredFilters } from '../../../../core/utils/tontine-report-filters.util';

// Register French locale data
registerLocaleData(localeFr, 'fr-FR', localeFrExtra);

@Component({
  selector: 'app-rapport-journalier',
  templateUrl: './rapport-journalier.page.html',
  styleUrls: ['./rapport-journalier.page.scss'],
  standalone: true,
  imports: [
    CommonModule,
    DecimalPipe,
    FormsModule,
    IonContent,
    IonFooter,
    IonToolbar,
    IonButton,
    IonIcon,
    IonBadge,
    IonSegment,
    IonSegmentButton,
    IonLabel,
    IonSpinner,
    IonInput,
    IonItem,
    ScrollingModule
  ],
  providers: [
    { provide: LOCALE_ID, useValue: 'fr-FR' }
  ],
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class RapportJournalierPage implements OnDestroy {
  @ViewChild(CdkVirtualScrollViewport) viewport!: CdkVirtualScrollViewport;

  // Data for View from Store (Observables)
  distributions$: Observable<any[]> = of([]);
  recoveries$: Observable<any[]> = of([]);
  clients$: Observable<any[]> = of([]);
  tontineMembers$: Observable<any[]> = of([]);
  tontineCollections$: Observable<any[]> = of([]);
  tontineDeliveries$: Observable<any[]> = of([]);

  // Loading States
  loadingDistributions$: Observable<boolean> = of(false);
  loadingRecoveries$: Observable<boolean> = of(false);
  loadingClients$: Observable<boolean> = of(false);
  loadingTontineMembers$: Observable<boolean> = of(false);
  loadingTontineCollections$: Observable<boolean> = of(false);
  loadingTontineDeliveries$: Observable<boolean> = of(false);

  // Local Report Data (mainly for KPIs and Header)
  reportData: DailyReportData = {
    date: new Date().toLocaleDateString('fr-FR', {
      weekday: 'long',
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    }),
    commercialName: '',
    totalToPay: 0,
    distributions: { count: 0, totalAmount: 0, items: [] },
    recoveries: { count: 0, totalAmount: 0, reliquatNetDuJour: 0, reliquatUtiliseDuJour: 0, items: [] },
    newClients: { count: 0, totalBalance: 0, items: [] },
    advances: { count: 0, totalAmount: 0 },
    tontine: { count: 0, totalAmount: 0 },
    tontineMembers: { count: 0, items: [] },
    tontineCollections: { count: 0, totalAmount: 0, items: [] },
    tontineDeliveries: { count: 0, totalAmount: 0, items: [] },
    tontineOrders: { count: 0, totalAmount: 0, items: [] }
  };

  activeTab: 'distributions' | 'recouvrements' | 'clients' | 'tontine-membres' | 'tontine-collectes' | 'tontine-commandes' | 'tontine-livraisons' = 'distributions';
  loadingTontineOrders = false;
  private subscriptions: Subscription = new Subscription();
  private loadedTabs: Set<string> = new Set();
  private commercialUsername: string | null = null;
  private tontineSessionId: string | null = null;

  /** When false (default), report is locked to today and date picker is hidden. */
  allowPastDailyReports = false;
  /** Local calendar day used for KPIs / lists / PDF (defaults to today). */
  selectedDate: Date = new Date();
  /** Bound to ion-input type=date (YYYY-MM-DD). */
  selectedDateInput = '';
  /** Max selectable day for past-report mode (today, local). */
  maxSelectableDate = '';

  constructor(
    private router: Router,
    private store: Store,
    private printingService: PrintingService,
    private rapportJournalierService: RapportJournalierService,
    private databaseService: DatabaseService,
    private pdfReportService: PdfReportService,
    private toastController: ToastController,
    private loadingController: LoadingController,
    private cdr: ChangeDetectorRef,
    private storage: Storage
  ) {
    this.initializeObservables();
    this.resetSelectedDateToToday();
  }

  private initializeObservables() {
    // Distributions Mapping
    this.distributions$ = this.store.select(DistributionSelectors.selectPaginatedDistributions).pipe(
      map(items => items.map(d => ({
        id: d.id,
        time: d.createdAt ? new Date(d.createdAt).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        clientName: d.clientName || 'Client inconnu',
        details: `Distribution #${d.reference || d.id.substring(0, 8)}`,
        amount: d.totalAmount,
        isSync: d.isSync
      })))
    );
    this.loadingDistributions$ = this.store.select(DistributionSelectors.selectDistributionPaginationLoading);

    // Recoveries Mapping
    this.recoveries$ = this.store.select(RecoverySelectors.selectPaginatedRecoveryViews).pipe(
      map(items => items.map(r => ({
        id: r.id,
        time: r.paymentDate ? new Date(r.paymentDate).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        clientName: r.clientName || 'Client inconnu',
        details: `Recouvrement`,
        amount: r.amount,
        isSync: r.isSync
      })))
    );
    this.loadingRecoveries$ = this.store.select(RecoverySelectors.selectRecoveryPaginationLoading);

    // Clients Mapping
    this.clients$ = this.store.select(ClientSelectors.selectPaginatedClientViews).pipe(
      map(items => items.map(c => ({
        id: c.id,
        time: c.createdAt ? new Date(c.createdAt).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        clientName: (c as any).firstname ? `${(c as any).firstname} ${(c as any).lastname}`.trim() : (c.fullName || 'Client inconnu'),
        accountNumber: c.account?.accountNumber || 'N/A',
        balance: c.account?.accountBalance || 0,
        isSync: c.isSync
      })))
    );
    this.loadingClients$ = this.store.select(ClientSelectors.selectClientPaginationLoading);

    // Tontine Members
    this.tontineMembers$ = this.store.select(TontineSelectors.selectPaginatedTontineMembers).pipe(
      map(items => items.map(m => ({
        id: m.id,
        time: m.registrationDate ? new Date(m.registrationDate).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        memberName: (m as any).clientName || 'Membre inconnu',
        details: `Solde: ${m.totalContribution || 0} FCFA`,
        contribution: m.totalContribution || 0,
        isSync: m.isSync
      })))
    );
    this.loadingTontineMembers$ = this.store.select(TontineSelectors.selectTontineMemberPaginationLoading);

    // Tontine Collections
    this.tontineCollections$ = this.store.select(TontineSelectors.selectPaginatedTontineCollections).pipe(
      map(items => items.map(c => ({
        id: c.id,
        time: c.collectionDate ? new Date(c.collectionDate).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        memberName: (c as any).clientName || 'Membre inconnu',
        details: `Collecte`,
        amount: c.amount,
        isSync: c.isSync
      })))
    );
    this.loadingTontineCollections$ = this.store.select(TontineSelectors.selectTontineCollectionPaginationLoading);

    // Tontine Deliveries
    this.tontineDeliveries$ = this.store.select(TontineSelectors.selectPaginatedTontineDeliveries).pipe(
      map(items => items.map(d => ({
        id: d.id,
        time: (d.deliveryDate || d.requestDate) ? new Date(d.deliveryDate || d.requestDate).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '',
        memberName: (d as any).clientName || 'Membre inconnu',
        details: `Livraison`,
        amount: d.totalAmount,
        isSync: d.isSync
      })))
    );
    this.loadingTontineDeliveries$ = this.store.select(TontineSelectors.selectTontineDeliveryPaginationLoading);
  }

  ionViewWillEnter() {
    void this.refreshPastReportsPreference().then(() => {
      this.loadUserDataAndReport();
      this.listenToSyncCompletion();
    });
  }

  private async refreshPastReportsPreference(): Promise<void> {
    this.allowPastDailyReports = (await this.storage.get('allowPastDailyReports')) === true;
    if (!this.allowPastDailyReports) {
      this.resetSelectedDateToToday();
    }
    this.cdr.markForCheck();
  }

  private resetSelectedDateToToday(): void {
    this.selectedDate = new Date();
    this.selectedDateInput = this.toLocalDateString(this.selectedDate);
    this.maxSelectableDate = this.selectedDateInput;
    this.reportData.date = this.formatDisplayDate(this.selectedDate);
  }

  toLocalDateString(d: Date): string {
    return [
      d.getFullYear(),
      String(d.getMonth() + 1).padStart(2, '0'),
      String(d.getDate()).padStart(2, '0')
    ].join('-');
  }

  private formatDisplayDate(d: Date): string {
    return d.toLocaleDateString('fr-FR', {
      weekday: 'long',
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    });
  }

  private getReportDateFilter(): { startDate: string; endDate: string } {
    const dateString = this.toLocalDateString(this.selectedDate);
    return { startDate: dateString, endDate: dateString };
  }

  onSelectedDateChange(value: string | null | undefined): void {
    if (!this.allowPastDailyReports || !value) {
      return;
    }
    // Noon avoids UTC midnight shifting the calendar day.
    this.selectedDate = new Date(`${value}T12:00:00`);
    this.selectedDateInput = value;
    this.reportData.date = this.formatDisplayDate(this.selectedDate);
    this.loadedTabs.clear();
    if (this.commercialUsername) {
      const dateFilter = this.getReportDateFilter();
      this.store.dispatch(KpiActions.loadAllKpi({
        commercialUsername: this.commercialUsername,
        commercialId: this.commercialUsername,
        dateFilter
      }));
      this.loadTab(this.activeTab, true);
      ['recouvrements', 'clients'].forEach(tab => {
        if (this.activeTab !== tab) {
          this.loadTab(tab as any, true);
        }
      });
    }
    this.cdr.markForCheck();
  }

  ngOnDestroy() {
    this.subscriptions.unsubscribe();
  }

  private loadUserDataAndReport() {
    // Get Tontine Session ID first (needed for members)
    this.subscriptions.add(
      this.store.select(TontineSelectors.selectTontineSession).subscribe(session => {
        this.tontineSessionId = session?.id || null;
        if (!this.tontineSessionId) {
          this.store.dispatch(TontineActions.loadTontineSession());
        }
      })
    );

    this.subscriptions.add(
      this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
        if (user) {
          this.commercialUsername = user.username;
          this.reportData.commercialName = user.username;
          this.reportData.date = this.formatDisplayDate(this.selectedDate);

          const dateFilter = this.getReportDateFilter();

          // 1. Load KPIs for Summary Cards
          this.store.dispatch(KpiActions.loadAllKpi({
            commercialUsername: user.username,
            commercialId: user.username,
            dateFilter: dateFilter
          }));

          // 2. Load First Page for Active Tab (and default loaded tabs)
          this.loadTab(this.activeTab, true);

          // Initial load for default tabs if not active
          ['recouvrements', 'clients'].forEach(tab => {
            if (this.activeTab !== tab) this.loadTab(tab as any, true);
          });
        }
      })
    );

    // Optimize subscriptions: Use combineLatest to reduce the number of separate subscriptions
    this.subscriptions.add(
      combineLatest([
        this.distributions$,
        this.recoveries$,
        this.clients$,
        this.tontineMembers$,
        this.tontineCollections$,
        this.tontineDeliveries$
      ]).pipe(
        map(([distributions, recoveries, clients, tontineMembers, tontineCollections, tontineDeliveries]) => ({
          distributions,
          recoveries,
          clients,
          tontineMembers,
          tontineCollections,
          tontineDeliveries
        }))
      ).subscribe(data => {
        // Update report data items
        this.reportData.distributions.items = data.distributions;
        this.reportData.recoveries.items = data.recoveries;
        this.reportData.newClients.items = data.clients;
        
        if (!this.reportData.tontineMembers) this.reportData.tontineMembers = { count: 0, items: [] };
        this.reportData.tontineMembers.items = data.tontineMembers;
        
        if (!this.reportData.tontineCollections) this.reportData.tontineCollections = { count: 0, totalAmount: 0, items: [] };
        this.reportData.tontineCollections.items = data.tontineCollections;
        
        if (!this.reportData.tontineDeliveries) this.reportData.tontineDeliveries = { count: 0, totalAmount: 0, items: [] };
        this.reportData.tontineDeliveries.items = data.tontineDeliveries;
        
        this.cdr.markForCheck();
      })
    );

    // Subscribe to KPI updates / Pagination Counts
    this.subscriptions.add(this.store.select(KpiSelectors.selectDistributionKpiToday).subscribe(count => {
      this.reportData.distributions.count = count;
      this.cdr.markForCheck();
    }));
    this.subscriptions.add(this.store.select(KpiSelectors.selectDistributionKpiTodayAmount).subscribe(amount => {
      this.reportData.distributions.totalAmount = amount;
      this.cdr.markForCheck();
    }));

    this.subscriptions.add(this.store.select(KpiSelectors.selectRecoveryKpiToday).subscribe(count => {
      this.reportData.recoveries.count = count;
      this.cdr.markForCheck();
    }));
    this.subscriptions.add(this.store.select(KpiSelectors.selectRecoveryKpiTodayAmount).subscribe(amount => {
      this.reportData.recoveries.totalAmount = amount;
      this.updateTotalToPay();
      this.cdr.markForCheck();
    }));
    this.subscriptions.add(this.store.select(KpiSelectors.selectRecoveryKpiTodayReliquatGenerated).subscribe(amount => {
      this.reportData.recoveries.reliquatNetDuJour = amount;
      this.updateTotalToPay();
      this.cdr.markForCheck();
    }));
    this.subscriptions.add(this.store.select(KpiSelectors.selectRecoveryKpiTodayReliquatUsed).subscribe(amount => {
      this.reportData.recoveries.reliquatUtiliseDuJour = amount;
      this.updateTotalToPay();
      this.cdr.markForCheck();
    }));

    this.subscriptions.add(this.store.select(KpiSelectors.selectAccountActivityKpi).subscribe(kpi => {
      this.reportData.newClients.count = kpi.newClientsCount;
      this.reportData.newClients.totalBalance = kpi.newAccountsBalance;
      this.cdr.markForCheck();
    }));
    this.subscriptions.add(this.store.select(KpiSelectors.selectAdvancesKpi).subscribe(kpi => {
      this.reportData.advances.count = kpi.count;
      this.reportData.advances.totalAmount = kpi.totalAmount;
      this.updateTotalToPay();
      this.cdr.markForCheck();
    }));

    this.subscriptions.add(this.store.select(KpiSelectors.selectTontineKpi).subscribe(kpi => {
      this.reportData.tontine.count = kpi.dailyCollectionsCount + kpi.dailyDeliveriesCount;
      this.reportData.tontine.totalAmount = kpi.dailyCollectionsAmount;

      if (this.reportData.tontineMembers) this.reportData.tontineMembers.count = kpi.dailyMembersCount;
      else this.reportData.tontineMembers = { count: kpi.dailyMembersCount, items: [] };

      if (this.reportData.tontineCollections) this.reportData.tontineCollections.count = kpi.dailyCollectionsCount;
      else this.reportData.tontineCollections = { count: kpi.dailyCollectionsCount, totalAmount: kpi.dailyCollectionsAmount, items: [] };

      if (this.reportData.tontineDeliveries) this.reportData.tontineDeliveries.count = kpi.dailyDeliveriesCount;
      else this.reportData.tontineDeliveries = { count: kpi.dailyDeliveriesCount, totalAmount: kpi.dailyDeliveriesAmount, items: [] };

      // Commandes du jour pas encore remises : comptées à part, jamais dans les livraisons ni dans le total à verser.
      this.reportData.tontineOrders = {
        count: kpi.dailyOrdersCount,
        totalAmount: kpi.dailyOrdersAmount,
        items: this.reportData.tontineOrders?.items ?? []
      };

      this.updateTotalToPay();
      this.cdr.markForCheck();
    }));
  }

  private updateTotalToPay() {
    this.reportData.totalToPay =
      (this.reportData.recoveries?.totalAmount || 0) +
      (this.reportData.advances?.totalAmount || 0) +
      (this.reportData.tontine?.totalAmount || 0) +
      (this.reportData.recoveries?.reliquatNetDuJour || 0) -
      (this.reportData.recoveries?.reliquatUtiliseDuJour || 0);
  }

  onSegmentChanged(event: any) {
    const newTab = event.detail.value;
    this.activeTab = newTab;
    this.loadTab(newTab);
  }

  private loadTab(tab: string, forceReset: boolean = false) {
    if (!this.commercialUsername) return;
    if (this.loadedTabs.has(tab) && !forceReset) return;

    const dateFilter = this.getReportDateFilter();

    switch (tab) {
      case 'distributions':
        this.store.dispatch(DistributionActions.loadFirstPageDistributions({
          commercialUsername: this.commercialUsername,
          filters: { dateFilter }
        }));
        break;
      case 'recouvrements':
        this.store.dispatch(RecoveryActions.loadFirstPageRecoveries({
          commercialId: this.commercialUsername,
          filters: { dateFilter: dateFilter as any }
        }));
        break;
      case 'clients':
        this.store.dispatch(ClientActions.loadFirstPageClients({
          commercialUsername: this.commercialUsername,
          filters: { dateFilter: dateFilter as any }
        }));
        break;
      case 'tontine-membres':
        if (this.tontineSessionId) {
          this.store.dispatch(TontineActions.loadFirstPageTontineMembers({
            sessionId: this.tontineSessionId,
            filters: { dateFilter }
          }));
        }
        break;
      case 'tontine-collectes':
        this.store.dispatch(TontineActions.loadFirstPageTontineCollections({
          filters: { dateFilter }
        }));
        break;
      case 'tontine-livraisons':
        // Remises effectives : statut DELIVERED, au jour de la remise (pas de la commande).
        this.store.dispatch(TontineActions.loadFirstPageTontineDeliveries({
          filters: deliveredFilters(dateFilter)
        }));
        break;
      case 'tontine-commandes':
        this.loadTontineOrders();
        break;
    }
    this.loadedTabs.add(tab);
  }

  // Infinite Scroll / Virtual Scroll Event
  onScrollIndexChange(index: number) {
    this.checkLoadMore(index);
  }
  private checkLoadMore(index: number) {
    const threshold = 5;

    switch (this.activeTab) {
      case 'distributions':
        this.store.select(DistributionSelectors.selectDistributionPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold) {
            this.store.dispatch(DistributionActions.loadNextPageDistributions({
              commercialUsername: this.commercialUsername!,
              filters: {
                dateFilter: this.getReportDateFilter()
              } as any
            }));
          }
        });
        break;
      case 'recouvrements':
        this.store.select(RecoverySelectors.selectRecoveryPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold) {
            this.store.dispatch(RecoveryActions.loadNextPageRecoveries({ commercialId: this.commercialUsername! }));
          }
        });
        break;
      case 'clients':
        this.store.select(ClientSelectors.selectClientPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold) {
            this.store.dispatch(ClientActions.loadNextPageClients({ commercialUsername: this.commercialUsername! }));
          }
        });
        break;
      case 'tontine-membres':
        this.store.select(TontineSelectors.selectTontineMemberPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold && this.tontineSessionId) {
            this.store.dispatch(TontineActions.loadNextPageTontineMembers({ sessionId: this.tontineSessionId }));
          }
        });
        break;
      case 'tontine-collectes':
        this.store.select(TontineSelectors.selectTontineCollectionPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold) {
            this.store.dispatch(TontineActions.loadNextPageTontineCollections({}));
          }
        });
        break;
      case 'tontine-livraisons':
        this.store.select(TontineSelectors.selectTontineDeliveryPagination).pipe(take(1)).subscribe(p => {
          if (p.hasMore && !p.loading && index > p.items.length - threshold) {
            this.store.dispatch(TontineActions.loadNextPageTontineDeliveries({}));
          }
        });
        break;
    }
  }

  /** Commandes du jour pas encore remises : liste courte lue dans SQLite, sans pagination. */
  private loadTontineOrders(): void {
    this.loadingTontineOrders = true;
    this.subscriptions.add(
      this.rapportJournalierService.getTontineOrdersData(this.selectedDate).subscribe({
        next: orders => {
          this.reportData.tontineOrders = orders;
          this.loadingTontineOrders = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.loadingTontineOrders = false;
          this.cdr.markForCheck();
        }
      })
    );
  }

  loadMoreData(event: any) {
    if (!this.commercialUsername) {
      event.target.complete(); return;
    }
    const complete = () => event.target.complete();
    complete();
  }

  goBack() {
    if (this.commercialUsername) {
      const now = new Date();
      const startOfMonth = new Date(now.getFullYear(), now.getMonth(), 1);

      this.store.dispatch(KpiActions.loadAllKpi({
        commercialUsername: this.commercialUsername,
        commercialId: this.commercialUsername,
        dateFilter: {
          startDate: startOfMonth.toISOString().split('T')[0],
          endDate: now.toISOString().split('T')[0]
        }
      }));
    }
    this.router.navigate(['/tabs/dashboard']);
  }

  /**
   * Écoute la fin de la synchronisation pour générer automatiquement le PDF
   */
  private listenToSyncCompletion() {
    this.subscriptions.add(
      this.store.select(selectAutomaticSyncStatus).subscribe(status => {
        if (status === SyncStatus.COMPLETED) {
          // Recharger les onglets pour rafraîchir les listes avec les statuts synchronisés
          this.loadTab(this.activeTab, true);
          if (this.activeTab !== 'clients') {
            this.loadTab('clients', true);
          }
          // Générer automatiquement le PDF après synchronisation
          this.generatePDFAfterSync();
        }
      })
    );
  }

  /**
   * Génère automatiquement le PDF après synchronisation
   */
  private async generatePDFAfterSync() {
    this.rapportJournalierService.getAllDailyReportData().subscribe(async (data) => {
      try {
        const htmlContent = this.rapportJournalierService.generatePDFHTML(data);
        const filename = this.pdfReportService.generateFilename();

        // Générer le PDF
        const pdfBase64 = await this.pdfReportService.generatePDF(htmlContent, filename);

        // Sauvegarder dans External Storage
        await this.pdfReportService.savePDFToExternalStorage(pdfBase64, filename);

        console.log('PDF généré automatiquement avec succès:', filename);

        // Afficher un toast discret
        const toast = await this.toastController.create({
          message: `Rapport PDF généré automatiquement`,
          duration: 2000,
          color: 'success',
          position: 'bottom'
        });
        await toast.present();
      } catch (e) { console.error(e); }
    });
  }

  /**
   * Enregistre le rapport en PDF dans External Storage
   */
  async savePDF() {
    const loading = await this.loadingController.create({
      message: 'Enregistrement des données en cours...',
      backdropDismiss: false
    });
    await loading.present();

    try {
      const currentDate = this.selectedDate;

      this.rapportJournalierService.getDailyReportWithDetails(currentDate).subscribe({
        next: async (fullData) => {
          try {
            const htmlContent = this.rapportJournalierService.generatePDFHTML(fullData);
            const filename = this.pdfReportService.generateFilename(currentDate);
            const pdfBase64 = await this.pdfReportService.generatePDF(htmlContent, filename);
            const uri = await this.pdfReportService.savePDFToExternalStorage(pdfBase64, filename);

            await loading.dismiss();

            const successToast = await this.toastController.create({
              message: `PDF sauvegardé : ${filename}`,
              duration: 3000,
              color: 'success',
              position: 'bottom',
              buttons: [{ text: 'OK', role: 'cancel' }]
            });
            await successToast.present();

            console.log('PDF sauvegardé avec succès:', uri);
          } catch (innerError) {
            console.error('Erreur interne lors de la génération PDF:', innerError);
            await loading.dismiss();
            this.showErrorToast('Erreur lors de la génération du contenu PDF');
          }
        },
        error: async (err) => {
          console.error('Erreur lors du chargement des détails pour PDF:', err);
          await loading.dismiss();
          this.showErrorToast('Impossible de charger les détails complets du rapport');
        }
      });

    } catch (error) {
      console.error('Erreur lors de la sauvegarde du PDF:', error);
      await loading.dismiss();
      this.showErrorToast('Erreur lors de la sauvegarde du PDF');
    }
  }

  private async showErrorToast(msg: string) {
    const errorToast = await this.toastController.create({
      message: msg,
      duration: 3000,
      color: 'danger',
      position: 'bottom'
    });
    await errorToast.present();
  }

  async printReport() {
    // Afficher un loader car on va chercher les données complètes
    const loading = await this.loadingController.create({
      message: 'Préparation de l\'impression...',
      duration: 5000
    });
    await loading.present();

    const currentDate = this.selectedDate;

    // Charger les données complètes (lazy loaded inclus)
    this.rapportJournalierService.getDailyReportWithDetails(currentDate).subscribe({
      next: async (fullData) => {
        try {
          const htmlContent = this.rapportJournalierService.generateReportHTML(fullData);
          await loading.dismiss();

          // Utiliser le plugin Capacitor Printer
          await Printer.print({
            content: htmlContent,
            name: `rapport_journalier_${this.toLocalDateString(currentDate)}`
          });

          console.log('Rapport imprimé avec succès');

          // Save the report to the database
          const commercial = this.commercialUsername
            ? await this.databaseService.getCommercial(this.commercialUsername)
            : null;
          if (commercial) {
            await this.databaseService.saveDailyReport(fullData, commercial.id);
          } else {
            console.error('Commercial not found, cannot save daily report.');
          }

        } catch (error) {
          await loading.dismiss();
          console.error('Erreur lors de l\'impression:', error);
          // En cas d'erreur d'impression, proposer de sauvegarder en PDF
          this.saveAsPDF(fullData); // Passer les données complètes si dispo
        }
      },
      error: async (err) => {
        await loading.dismiss();
        console.error('Erreur chargement données impression:', err);
        // Fallback sur les données partielles
        this.fallbackPrintOnly();
      }
    });
  }

  private async fallbackPrintOnly() {
    try {
      const htmlContent = this.rapportJournalierService.generateReportHTML(this.reportData);
      await Printer.print({
        content: htmlContent,
        name: `rapport_journalier_${this.toLocalDateString(this.selectedDate)}`
      });
    } catch (e) {
      console.error('Erreur fallback print:', e);
    }
  }

  private saveAsPDF(data?: any) {
    try {
      const reportToUse = data || this.reportData;
      const htmlContent = this.rapportJournalierService.generateReportHTML(reportToUse);
      const options = {
        margin: 1,
        filename: `rapport_journalier_${this.toLocalDateString(this.selectedDate)}.pdf`,
        image: { type: 'jpeg', quality: 0.98 },
        html2canvas: { scale: 2 },
        jsPDF: { unit: 'in', format: 'letter', orientation: 'portrait' }
      };

      html2pdf().from(htmlContent).set(options).save();

    } catch (error) {
      console.error('Erreur lors de la sauvegarde PDF:', error);
    }
  }

  private generateReportHTML(): string {
    return this.rapportJournalierService.generateReportHTML(this.reportData);
  }
  // Helper trackBy
  trackByFn(index: number, item: any): any {
    return item.id || index;
  }
}