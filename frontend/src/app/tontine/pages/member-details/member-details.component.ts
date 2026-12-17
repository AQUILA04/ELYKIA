import { Component, OnInit, OnDestroy, ViewEncapsulation } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, firstValueFrom } from 'rxjs';
import { takeUntil, finalize } from 'rxjs/operators';
import { MatTableDataSource } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import {
  TontineDeliverPreviewData,
  TontineDeliverPreviewDialogComponent,
  TontineDeliverPreviewResult
} from '../../components/modals/tontine-deliver-preview-dialog/tontine-deliver-preview-dialog.component';
import { TontineService } from '../../services/tontine.service';
import { TontineDeliveryService } from '../../services/tontine-delivery.service';
import { TontinePlannedDateDialogComponent } from '../../components/modals/tontine-planned-date-dialog/tontine-planned-date-dialog.component';
import {
  TontineMember,
  TontineCollection,
  TontineMemberAmountHistory,
  TontineMemberAmountHistoryArchive,
  CreateDeliveryDto,
  formatCurrency,
  formatDate,
  formatDateTime,
  TontineMemberDeliveryStatus,
  TontineSessionStatus,
  TONTINE_DELIVERY_STATUS_LABELS,
  TONTINE_DELIVERY_STATUS_COLORS,
  TontineMemberContributionByCommercial
} from '../../types/tontine.types';
import { collectionEquivalentDays } from '../../utils/tontine-amount-history.util';
import { AuthService } from 'src/app/auth/service/auth.service';
import { AlertService } from 'src/app/shared/service/alert.service';
import { RecordCollectionModalComponent } from '../../components/modals/record-collection-modal/record-collection-modal.component';
import { RecordCatchupCollectionModalComponent } from '../../components/modals/record-catchup-collection-modal/record-catchup-collection-modal.component';
import {
  DeliveryArticleSelectionModalComponent,
  DeliveryEditorData,
  DeliveryEditorMode,
  DeliveryEditorResult
} from '../../components/modals/delivery-article-selection-modal/delivery-article-selection-modal.component';
import { AddMemberModalComponent } from '../../components/modals/add-member-modal/add-member-modal.component';
import { TontineFieldControlModalComponent } from '../../components/modals/tontine-field-control-modal/tontine-field-control-modal.component';
import { EditAdhesionDateModalComponent } from '../../components/modals/edit-adhesion-date-modal/edit-adhesion-date-modal.component';
import {
  AdjustSocietyShareModalComponent,
  AdjustSocietyShareModalResult
} from '../../components/modals/adjust-society-share-modal/adjust-society-share-modal.component';
import { TontineSocietyShareAdjustment, TontineSocietyShareAdjustmentMode } from '../../types/tontine.types';
import { UserProfilConstant } from 'src/app/shared/constants/user-profil.constant';
import { UserService } from 'src/app/user/service/user.service';
import { UserProfile } from 'src/app/shared/models/user-profile.enum';
import {
  TontineFieldControlCollectorOption,
  TontineMemberFieldControlDto
} from '../../models/tontine-member-field-control.model';

/** Mois calendaires de la session tontine (Fév = 1 … Nov = 10, index JS Date.getMonth()). */
const TONTINE_JS_MONTHS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] as const;

export interface MonthlyCollectionSummary {
  monthName: string;
  year: number;
  jsMonth: number;
  count: number;
  totalAmount: number;
  equivalentDays: number;
  isCurrent: boolean;
  isFuture: boolean;
}

@Component({
  selector: 'app-member-details',
  templateUrl: './member-details.component.html',
  styleUrls: ['./member-details.component.scss'],
  encapsulation: ViewEncapsulation.None
})
export class MemberDetailsComponent implements OnInit, OnDestroy {
  private destroy$ = new Subject<void>();
  private dateIntervalId?: ReturnType<typeof setInterval>;

  currentDate = new Date();
  lastUpdate = new Date();

  member: TontineMember | null = null;
  amountHistory: TontineMemberAmountHistory[] = [];
  amountHistoryArchives: TontineMemberAmountHistoryArchive[] = [];
  loadingAmountHistoryArchives = false;
  showArchives = false;
  collectionsDataSource = new MatTableDataSource<TontineCollection>([]);
  displayedColumns: string[] = ['date', 'amount', 'commercial', 'consent', 'actions'];
  loadingCollections = false;
  loadingAmountHistory = false;
  contributionsByCommercial: TontineMemberContributionByCommercial[] = [];
  loadingContributionsByCommercial = false;
  loading: boolean = false;
  currentSessionStatus: TontineSessionStatus | null = null;
  currentSessionMode: TontineSocietyShareAdjustmentMode | null = null;
  isSessionActive: boolean = false;

  /** Rattrapage : session ouverte ou déjà clôturée. Fermé seulement quand la campagne est terminée. */
  get canRecordCatchup(): boolean {
    return this.currentSessionStatus === TontineSessionStatus.ACTIVE
      || this.currentSessionStatus === TontineSessionStatus.CLOSED;
  }
  /** Faux tant que la commande du membre n'est pas relue : évite d'afficher « Commande » puis « Valider ». */
  deliveryLoaded = false;
  plannedDateBusy = false;
  private editOrderRequested = false;
  private editOrderOpened = false;

  get canVerifyCarnet(): boolean {
    return this.currentSessionStatus === TontineSessionStatus.ACTIVE
      || this.currentSessionStatus === TontineSessionStatus.CLOSED;
  }
  isAdmin = false;
  societyShareAdjustments: TontineSocietyShareAdjustment[] = [];
  loadingSocietyShareAdjustments = false;
  isRecoveryManager = false;
  fieldControlLatest: TontineMemberFieldControlDto | null = null;
  isFieldControlBusy = false;
  isCarnetBusy = false;
  exportingPdf = false;
  receiptBusy = false;

  monthsList = [
    'Février', 'Mars', 'Avril', 'Mai', 'Juin',
    'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre'
  ];

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    public readonly tontineService: TontineService,
    private deliveryService: TontineDeliveryService,
    private dialog: MatDialog,
    private authService: AuthService,
    private alertService: AlertService,
    private userService: UserService
  ) {}

  ngOnInit(): void {
    this.editOrderRequested = this.route.snapshot.queryParamMap.get('editOrder') === '1';
    this.isAdmin = this.authService.hasRole(UserProfilConstant.ADMIN);
    this.isRecoveryManager = this.userService.hasProfile(UserProfile.RECOVERY_MANAGER);

    const memberId = Number(this.route.snapshot.paramMap.get('id'));
    if (memberId) {
      this.loadMemberDetails(memberId);
      this.loadCollections(memberId);
      this.loadAmountHistory(memberId);
      this.loadAmountHistoryArchives(memberId);
      this.loadContributionsByCommercial(memberId);
      this.loadFieldControl(memberId);
      this.loadSocietyShareAdjustments(memberId);
    }

    // Subscribe to current session status
    this.tontineService.state$.pipe(
      takeUntil(this.destroy$)
    ).subscribe(state => {
      this.currentSessionStatus = state.currentSession?.status || null;
      this.currentSessionMode = state.currentSession?.societyShareAdjustmentMode ?? null;
      this.isSessionActive = this.currentSessionStatus === TontineSessionStatus.ACTIVE;
      this.openRequestedOrderEditor();
    });

    // Ensure current session is loaded in the service if it's not already
    this.tontineService.getCurrentSession().pipe(takeUntil(this.destroy$)).subscribe();

    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
  }

  ngOnDestroy(): void {
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
    this.destroy$.next();
    this.destroy$.complete();
  }

  refreshData(): void {
    if (!this.member) return;
    this.loadMemberDetails(this.member.id);
    this.loadCollections(this.member.id);
    this.loadAmountHistory(this.member.id);
    this.loadAmountHistoryArchives(this.member.id);
    this.loadContributionsByCommercial(this.member.id);
    this.loadFieldControl(this.member.id);
    this.lastUpdate = new Date();
  }

  private loadMemberDetails(memberId: number): void {
    this.loading = true;
    this.deliveryLoaded = false;
    this.tontineService.getMemberById(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        if (response.data) {
          this.member = response.data;
          if (this.member && this.member.deliveryStatus !== TontineMemberDeliveryStatus.SESSION_INPROGRESS) {
            this.loadDelivery(memberId);
          } else if (this.member) {
            this.member = { ...this.member, delivery: undefined };
            this.deliveryLoaded = true;
          }
          this.lastUpdate = new Date();
        }
        this.loading = false;
      },
      error: () => {
        this.showError('Erreur lors du chargement des détails');
        this.loading = false;
      }
    });
  }

  private loadDelivery(memberId: number): void {
    this.deliveryService.getDeliveryByMemberId(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        if (this.member) {
          // Une réponse sans identifiant n'est pas une commande (ancien `delivery: { id: null }`).
          this.member = {
            ...this.member,
            delivery: response.data?.id != null ? response.data : undefined
          };
        }
        this.deliveryLoaded = true;
        this.openRequestedOrderEditor();
      },
      error: () => {
        // 404 : aucune commande. Après la clôture, tous les membres sans commande sont en PENDING.
        if (this.member) {
          this.member = { ...this.member, delivery: undefined };
        }
        this.deliveryLoaded = true;
        this.openRequestedOrderEditor();
      }
    });
  }

  private openRequestedOrderEditor(): void {
    if (!this.editOrderRequested || this.editOrderOpened || !this.deliveryLoaded || !this.currentSessionStatus) {
      return;
    }
    this.editOrderOpened = true;
    if (this.canEditOrder) {
      this.onEditOrder();
    }
  }

  /**
   * Commande enregistrée et pas encore remise. Le statut PENDING du membre ne suffit pas :
   * à la clôture, tous les membres sans commande passent aussi en PENDING.
   */
  get hasOpenOrder(): boolean {
    const status = this.member?.deliveryStatus;
    return this.deliveryLoaded
      && this.member?.delivery?.id != null
      && (status === TontineMemberDeliveryStatus.PENDING || status === TontineMemberDeliveryStatus.VALIDATED);
  }

  /** Session ouverte ou clôturée : commande possible ; clôturée : livraison directe aussi (comme le mobile). */
  private get sessionAllowsOrder(): boolean {
    return this.currentSessionStatus === TontineSessionStatus.ACTIVE
      || this.currentSessionStatus === TontineSessionStatus.CLOSED;
  }

  /** Aucune commande ni livraison pour ce membre : on propose d'en créer une. */
  get canCreateOrder(): boolean {
    return !!this.member
      && this.deliveryLoaded
      && this.sessionAllowsOrder
      && this.member.deliveryStatus !== TontineMemberDeliveryStatus.DELIVERED
      && this.member.delivery?.id == null;
  }

  /** Libellé du mobile : commande pendant la session, livraison de fin d'année après la clôture. */
  get createOrderLabel(): string {
    return this.currentSessionStatus === TontineSessionStatus.CLOSED
      ? 'Livraison fin d\'année'
      : 'Commande de tontine';
  }

  /** Commande modifiable tant qu'elle n'est pas livrée et que la session n'est pas terminée. */
  get canEditOrder(): boolean {
    return this.hasOpenOrder && this.sessionAllowsOrder;
  }

  /** Validation par un responsable : seulement une commande réelle en attente. */
  get canValidateOrder(): boolean {
    return this.hasOpenOrder && this.member?.deliveryStatus === TontineMemberDeliveryStatus.PENDING;
  }

  /** Remise : commande en attente ou validée, session clôturée, le jour de la date de livraison. */
  get canDeliverOrder(): boolean {
    return this.showDeliverAction && !this.handoverBlockedReason;
  }

  get showDeliverAction(): boolean {
    return this.hasOpenOrder && this.currentSessionStatus === TontineSessionStatus.CLOSED;
  }

  get handoverBlockedReason(): string | null {
    if (!this.showDeliverAction) {
      return null;
    }
    const planned = (this.member?.delivery?.plannedDeliveryDate || '').substring(0, 10);
    const today = new Date().toISOString().slice(0, 10);
    if (!planned) {
      return 'Indiquez la date de livraison (aujourd\'hui) avant de remettre les articles.';
    }
    if (planned > today) {
      const [year, month, day] = planned.split('-');
      return `La remise n'est possible que le ${day}/${month}/${year}.`;
    }
    if (planned < today) {
      const [year, month, day] = planned.split('-');
      return `La date de livraison (${day}/${month}/${year}) est passée. Modifiez la commande pour la reporter à aujourd'hui.`;
    }
    return null;
  }

  get canCancelOrder(): boolean {
    return this.hasOpenOrder && this.member?.deliveryStatus !== TontineMemberDeliveryStatus.DELIVERED;
  }

  /** Remise déjà faite : l'administrateur peut l'annuler pour qu'une autre livraison soit saisie. */
  get canCancelDelivered(): boolean {
    return this.deliveryLoaded
      && this.member?.delivery?.id != null
      && this.member?.deliveryStatus === TontineMemberDeliveryStatus.DELIVERED;
  }

  private loadCollections(memberId: number): void {
    this.loadingCollections = true;
    this.tontineService.getCollections(memberId, 0, 500).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        const content = response.data?.content ?? [];
        this.collectionsDataSource.data = [...content].sort(
          (a, b) => new Date(b.collectionDate).getTime() - new Date(a.collectionDate).getTime()
        );
        this.loadingCollections = false;
        this.lastUpdate = new Date();
      },
      error: () => {
        this.collectionsDataSource.data = [];
        this.loadingCollections = false;
        this.showError('Erreur lors du chargement de l\'historique');
      }
    });
  }

  private loadAmountHistory(memberId: number): void {
    this.loadingAmountHistory = true;
    this.tontineService.getMemberAmountHistory(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        this.amountHistory = response.data ?? [];
        this.loadingAmountHistory = false;
      },
      error: () => {
        this.amountHistory = [];
        this.loadingAmountHistory = false;
      }
    });
  }

  loadAmountHistoryArchives(memberId: number): void {
    if (!this.isAdmin) {
      return;
    }
    this.loadingAmountHistoryArchives = true;
    this.tontineService.getMemberAmountHistoryArchives(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        this.amountHistoryArchives = response.data ?? [];
        this.loadingAmountHistoryArchives = false;
      },
      error: () => {
        this.amountHistoryArchives = [];
        this.loadingAmountHistoryArchives = false;
      }
    });
  }

  private loadContributionsByCommercial(memberId: number): void {
    this.loadingContributionsByCommercial = true;
    this.tontineService.getMemberContributionsByCommercial(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        this.contributionsByCommercial = response.data ?? [];
        this.loadingContributionsByCommercial = false;
      },
      error: () => {
        this.contributionsByCommercial = [];
        this.loadingContributionsByCommercial = false;
      }
    });
  }

  private loadFieldControl(memberId: number): void {
    this.tontineService.getLatestMemberFieldControl(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        this.fieldControlLatest = response?.data || null;
      },
      error: (error) => {
        if (error?.status === 404) {
          this.fieldControlLatest = null;
          return;
        }
        this.fieldControlLatest = null;
      }
    });
  }

  onFieldControl(): void {
    if (!this.member || this.isFieldControlBusy) {
      return;
    }

    this.isFieldControlBusy = true;
    const dialogRef = this.dialog.open(TontineFieldControlModalComponent, {
      width: '820px',
      maxWidth: '95vw',
      data: {
        memberId: this.member.id,
        memberName: this.getClientName(),
        collectors: this.fieldControlCollectorOptions,
        amountHistory: this.amountHistory,
        memberAmount: this.member.amount || 0
      },
      disableClose: true,
      panelClass: 'tontine-field-control-dialog-panel',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe((saved?: boolean) => {
      this.isFieldControlBusy = false;
      if (saved && this.member) {
        this.loadFieldControl(this.member.id);
        this.loadMemberDetails(this.member.id);
      }
    });
  }

  /** Répartition des montants système par commercial pour le modal de contrôle. */
  get fieldControlCollectorOptions(): TontineFieldControlCollectorOption[] {
    const sessionYear = this.member?.tontineSession?.year ?? new Date().getFullYear();
    const currentCollector = this.member?.client?.tontineCollector
      || this.contributionsByCommercial.find(c => c.currentCollector)?.commercialUsername
      || '';

    const byCommercial = new Map<string, {
      firstDate: number;
      months: Map<number, number>;
    }>();

    for (const collection of this.collectionsDataSource.data) {
      const commercial = (collection.commercialUsername || '').trim();
      if (!commercial) {
        continue;
      }
      const date = new Date(collection.collectionDate);
      if (date.getFullYear() !== sessionYear) {
        continue;
      }
      const jsMonth = date.getMonth();
      if (!(TONTINE_JS_MONTHS as readonly number[]).includes(jsMonth)) {
        continue;
      }
      let entry = byCommercial.get(commercial);
      if (!entry) {
        entry = { firstDate: date.getTime(), months: new Map() };
        byCommercial.set(commercial, entry);
      } else {
        entry.firstDate = Math.min(entry.firstDate, date.getTime());
      }
      entry.months.set(jsMonth, (entry.months.get(jsMonth) || 0) + (collection.amount || 0));
    }

    if (currentCollector && ![...byCommercial.keys()].some(c => c.toLowerCase() === currentCollector.toLowerCase())) {
      byCommercial.set(currentCollector, { firstDate: Number.MAX_SAFE_INTEGER, months: new Map() });
    }

    // Fallback : utiliser la synthèse cotisations si aucune collecte paginée n'est encore chargée.
    if (byCommercial.size === 0) {
      for (const contribution of this.contributionsByCommercial) {
        const commercial = (contribution.commercialUsername || '').trim();
        if (!commercial) {
          continue;
        }
        byCommercial.set(commercial, { firstDate: Number.MAX_SAFE_INTEGER, months: new Map() });
      }
    }

    return [...byCommercial.entries()]
      .sort((a, b) => a[1].firstDate - b[1].firstDate || a[0].localeCompare(b[0], undefined, { sensitivity: 'base' }))
      .map(([commercialUsername, entry]) => {
        const months = this.monthsList.map((monthName, index) => {
          const jsMonth = TONTINE_JS_MONTHS[index];
          return {
            monthName,
            year: sessionYear,
            jsMonth,
            totalAmount: entry.months.get(jsMonth) || 0
          };
        });
        return {
          commercialUsername,
          currentCollector: !!currentCollector
            && commercialUsername.toLowerCase() === currentCollector.toLowerCase(),
          totalAmount: months.reduce((sum, m) => sum + m.totalAmount, 0),
          months
        };
      });
  }

  onToggleCarnetVerification(): void {
    if (!this.member || this.isCarnetBusy || !this.canVerifyCarnet) {
      return;
    }
    const nextVerified = !this.member.carnetVerified;
    const title = nextVerified ? 'Vérifier le carnet' : 'Annuler la vérification';
    const text = nextVerified
      ? 'Marquer le carnet de ce membre comme vérifié ?'
      : 'Retirer la vérification de carnet de ce membre ?';
    void this.alertService.showConfirmation(title, text, nextVerified ? 'Vérifier' : 'Annuler la vérification')
      .then((confirmed) => {
        if (!confirmed || !this.member) {
          return;
        }
        this.isCarnetBusy = true;
        this.tontineService.setMemberCarnetVerification(this.member.id, nextVerified).pipe(
          takeUntil(this.destroy$),
          finalize(() => this.isCarnetBusy = false)
        ).subscribe({
          next: (response) => {
            if (response.data) {
              const incomingControlled = response.data.fieldControlled;
              this.member = {
                ...this.member!,
                ...response.data,
                fieldControlled: typeof incomingControlled === 'boolean'
                  ? incomingControlled
                  : this.member!.fieldControlled
              };
              this.showSuccess(nextVerified ? 'Carnet marqué comme vérifié' : 'Vérification annulée');
            }
          },
          error: (err) => {
            this.showError(err?.message || 'Erreur lors de la vérification du carnet');
          }
        });
      });
  }

  get hasFieldControl(): boolean {
    return this.fieldControlLatest != null || this.member?.fieldControlled === true;
  }

  getFieldControlMonthLabel(month: number): string {
    // calendaire 2–11 → index 0–9 dans monthsList
    const index = month - 2;
    if (index < 0 || index >= this.monthsList.length) {
      return `Mois ${month}`;
    }
    return this.monthsList[index];
  }

  downloadOrderReceipt(deliveryId?: number, reference?: string): void {
    const id = deliveryId ?? this.member?.delivery?.id;
    if (!id || this.receiptBusy) {
      return;
    }
    this.receiptBusy = true;
    this.deliveryService.downloadReceipt(id).pipe(
      finalize(() => this.receiptBusy = false)
    ).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        const safeRef = String(reference || this.member?.delivery?.reference || id).replace(/[^a-zA-Z0-9_-]/g, '_');
        anchor.download = `recu-commande-tontine-${safeRef}.pdf`;
        anchor.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        this.showError('Le reçu n\'a pas pu être téléchargé.');
      }
    });
  }

  onDownloadPdf(): void {
    if (!this.member || this.exportingPdf) {
      return;
    }
    this.exportingPdf = true;
    const memberId = this.member.id;
    const clientCode = this.member.client?.code || String(memberId);
    this.tontineService.exportMemberDetailsPdf(memberId).pipe(
      takeUntil(this.destroy$),
      finalize(() => this.exportingPdf = false)
    ).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        const safeCode = String(clientCode).replace(/[^a-zA-Z0-9_-]/g, '_');
        anchor.download = `cotisations_membre_${safeCode}_${new Date().toISOString().slice(0, 10)}.pdf`;
        anchor.click();
        window.URL.revokeObjectURL(url);
        this.showSuccess('PDF téléchargé avec succès');
      },
      error: () => {
        this.showError('Erreur lors du téléchargement du PDF');
      }
    });
  }

  getClientName(): string {
    if (!this.member) return '';
    return `${this.member.client.firstname} ${this.member.client.lastname}`;
  }

  formatCurrency(amount: number): string {
    return formatCurrency(amount);
  }

  formatDateTime(date: string): string {
    return formatDateTime(date);
  }

  formatDateOnly(date: string): string {
    return formatDate(date);
  }

  get sortedAmountHistory(): TontineMemberAmountHistory[] {
    return [...this.amountHistory].sort(
      (a, b) => new Date(b.startDate).getTime() - new Date(a.startDate).getTime()
    );
  }

  isActiveAmountHistory(entry: TontineMemberAmountHistory): boolean {
    if (!entry.endDate) {
      return true;
    }
    const end = new Date(entry.endDate);
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return end >= today;
  }

  getAmountHistoryStatusLabel(entry: TontineMemberAmountHistory): string {
    return this.isActiveAmountHistory(entry) ? 'En cours' : 'Clôturé';
  }

  getAmountHistoryStatusClass(entry: TontineMemberAmountHistory): string {
    return this.isActiveAmountHistory(entry) ? 'status-active' : 'status-closed';
  }

  // Helper methods for status display in template
  getStatusLabel(status?: TontineMemberDeliveryStatus): string {
    if (!status) return 'N/A';
    return TONTINE_DELIVERY_STATUS_LABELS[status] || status;
  }

  getStatusColor(status?: TontineMemberDeliveryStatus): string {
    if (!status) return 'secondary';
    return TONTINE_DELIVERY_STATUS_COLORS[status] || 'secondary';
  }

  getStatusBadgeClass(status?: TontineMemberDeliveryStatus): string {
    if (!status) return 'status-inprogress';
    const map: Record<string, string> = {
      SESSION_INPROGRESS: 'status-inprogress',
      PENDING: 'status-pending',
      VALIDATED: 'status-validated',
      DELIVERED: 'status-delivered'
    };
    return map[status] || 'status-inprogress';
  }

  getCommercial(): string {
    return this.member?.client?.tontineCollector || '—';
  }

  get contributionsByCommercialTotal(): number {
    return this.contributionsByCommercial.reduce(
      (total, contribution) => total + contribution.totalAmount,
      0
    );
  }

  getInitials(name: string): string {
    if (!name || name === '—') return '?';
    const parts = name.trim().split(/[\s._-]+/).filter(Boolean);
    if (parts.length >= 2) {
      return (parts[0][0] + parts[1][0]).toUpperCase();
    }
    return name.slice(0, 2).toUpperCase();
  }

  get monthlyCollectionSummaries(): MonthlyCollectionSummary[] {
    const sessionYear = this.member?.tontineSession?.year ?? new Date().getFullYear();
    const now = new Date();
    const buckets = new Map<number, { count: number; total: number; equivalentDays: number }>();

    for (const jsMonth of TONTINE_JS_MONTHS) {
      buckets.set(jsMonth, { count: 0, total: 0, equivalentDays: 0 });
    }

    for (const collection of this.collectionsDataSource.data) {
      // Les collectes de livraison sont exemptées de la part société : elles n'ouvrent aucun mois de cotisation.
      if (collection.isDeliveryCollection) {
        continue;
      }
      const date = new Date(collection.collectionDate);
      const jsMonth = date.getMonth();
      if (date.getFullYear() === sessionYear && buckets.has(jsMonth)) {
        const bucket = buckets.get(jsMonth)!;
        bucket.count += 1;
        bucket.total += collection.amount;
        bucket.equivalentDays += this.toEquivalentDaysForCollection(collection);
      }
    }

    return this.monthsList.map((monthName, index) => {
      const jsMonth = TONTINE_JS_MONTHS[index];
      const bucket = buckets.get(jsMonth)!;
      const isCurrent = sessionYear === now.getFullYear() && jsMonth === now.getMonth();
      const isFuture =
        sessionYear > now.getFullYear() ||
        (sessionYear === now.getFullYear() && jsMonth > now.getMonth());

      return {
        monthName,
        year: sessionYear,
        jsMonth,
        count: bucket.count,
        totalAmount: bucket.total,
        equivalentDays: bucket.equivalentDays,
        isCurrent,
        isFuture
      };
    }).sort((a, b) => b.year - a.year || b.jsMonth - a.jsMonth);
  }

  get loadingMonthlySummary(): boolean {
    return this.loadingCollections || this.loadingAmountHistory;
  }

  get canShowEquivalentDays(): boolean {
    return (this.member?.amount ?? 0) > 0 || this.amountHistory.length > 0;
  }

  get memberDailyAmount(): number {
    return this.member?.amount ?? 0;
  }

  toEquivalentDaysForCollection(collection: TontineCollection): number {
    return collectionEquivalentDays(
      collection.amount,
      collection.collectionDate,
      this.amountHistory,
      this.memberDailyAmount
    );
  }

  formatCollectionDaysLabel(days: number): string {
    return days <= 1 ? `${days} jour` : `${days} jours`;
  }

  getDayPastilles(count: number): number[] {
    const total = Math.max(0, Math.floor(count));
    return Array.from({ length: total }, (_, index) => index + 1);
  }

  /** Collectes faites à la livraison, présentées à part de la synthèse mensuelle. */
  get deliveryCollectionsSummary(): { count: number; amount: number } {
    return this.collectionsDataSource.data
      .filter(collection => collection.isDeliveryCollection)
      .reduce(
        (acc, collection) => ({ count: acc.count + 1, amount: acc.amount + collection.amount }),
        { count: 0, amount: 0 }
      );
  }

  get monthlyCollectionsTotals(): { count: number; amount: number; equivalentDays: number } {
    return this.monthlyCollectionSummaries.reduce(
      (acc, s) => ({
        count: acc.count + s.count,
        amount: acc.amount + s.totalAmount,
        equivalentDays: acc.equivalentDays + s.equivalentDays
      }),
      { count: 0, amount: 0, equivalentDays: 0 }
    );
  }

  async onValidateDelivery(): Promise<void> {
    if (!this.canValidateOrder || !this.member?.delivery?.id) return;

    const isConfirmed = await this.alertService.showConfirmation(
      'Confirmation',
      'Êtes-vous sûr de vouloir valider cette livraison ?',
      'Oui',
      'Non'
    );

    if (isConfirmed) {
      this.deliveryService.validateDelivery(this.member.delivery.id).pipe(
        takeUntil(this.destroy$)
      ).subscribe({
        next: () => {
          this.showSuccess('Livraison validée avec succès');
          this.loadMemberDetails(this.member!.id);
        },
        error: (err) => {
          this.showError(err.message || 'Erreur lors de la validation de la livraison');
        }
      });
    }
  }

  onRecordCollection(): void {
    if (!this.member) return;

    const dialogRef = this.dialog.open(RecordCollectionModalComponent, {
      width: '500px',
      data: { member: this.member }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result && this.member) {
        this.loadMemberDetails(this.member.id);
        this.loadCollections(this.member.id);
        this.loadAmountHistory(this.member.id);
        this.loadContributionsByCommercial(this.member.id);
        this.showSuccess('Collecte enregistrée avec succès');
      }
    });
  }

  onRecordCatchupCollection(): void {
    if (!this.member) return;

    const dialogRef = this.dialog.open(RecordCatchupCollectionModalComponent, {
      width: '520px',
      panelClass: 'elykia-tontine-dialog',
      data: { member: this.member }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result && this.member) {
        this.loadMemberDetails(this.member.id);
        this.loadCollections(this.member.id);
        this.loadAmountHistory(this.member.id);
        this.loadContributionsByCommercial(this.member.id);
        this.showSuccess('Collecte de rattrapage enregistrée avec succès');
      }
    });
  }

  async onCancelCollection(collection: TontineCollection): Promise<void> {
    if (!this.member || !collection?.id) return;

    const confirmed = await this.alertService.showConfirmation(
      'Annulation de collecte',
      'Êtes-vous sûr de vouloir annuler cette collecte ? Cette action corrige les agrégations financières.',
      'Oui, annuler',
      'Non'
    );
    if (!confirmed) return;

    this.tontineService.cancelCollection(collection.id).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: () => {
        this.loadMemberDetails(this.member!.id);
        this.loadCollections(this.member!.id);
        this.loadAmountHistory(this.member!.id);
        this.loadContributionsByCommercial(this.member!.id);
        this.showSuccess('Collecte annulée avec succès');
      },
      error: (err) => {
        this.showError(err?.message || 'Erreur lors de l’annulation de la collecte');
      }
    });
  }

  onEditAdhesionDate(): void {
    if (!this.member || !this.isSessionActive) {
      return;
    }

    const dialogRef = this.dialog.open(EditAdhesionDateModalComponent, {
      width: '480px',
      panelClass: 'elykia-tontine-dialog',
      data: { member: this.member }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result && this.member) {
        this.loadMemberDetails(this.member.id);
        this.loadAmountHistory(this.member.id);
        this.showSuccess('Date d\'adhésion mise à jour');
      }
    });
  }

  /** Bouton "Réajuster la part société" : membre non livré, session non terminée, avec des collectes. */
  get canAdjustSocietyShare(): boolean {
    if (!this.member || this.member.deliveryStatus === 'DELIVERED') {
      return false;
    }
    if (this.currentSessionStatus === TontineSessionStatus.ENDED || this.societyShareMode === 'DISABLED') {
      return false;
    }
    return this.regularContribution > 0;
  }

  /** Mode de réajustement de la session du membre (Aucun par défaut). */
  get societyShareMode(): TontineSocietyShareAdjustmentMode {
    return this.member?.tontineSession?.societyShareAdjustmentMode
      ?? this.currentSessionMode
      ?? 'DISABLED';
  }

  private get regularContribution(): number {
    return (this.member?.totalContribution || 0) - (this.member?.totalDeliveryCollections || 0);
  }

  get canViewSocietyShare(): boolean {
    return this.authService.hasRole('ROLE_VIEW_TONTINE_SOCIETY_SHARE')
      || this.authService.hasRole(UserProfilConstant.ADMIN)
      || this.isRecoveryManager;
  }

  societyShareStatusLabel(): string | null {
    const status = this.member?.societyShareStatus;
    if (status === 'ADJUSTED') {
      return this.member?.societyShareLocked ? 'Corrigée (chef de recouvrement)' : 'Corrigée';
    }
    if (status === 'CONFIRMED') {
      return this.member?.societyShareLocked ? 'Validée (chef de recouvrement)' : 'Validée';
    }
    return null;
  }

  adjustmentOutcomeLabel(outcome: string): string {
    switch (outcome) {
      case 'ADJUSTED': return 'Corrigée';
      case 'VALIDATED': return 'Validée';
      case 'REJECTED': return 'Refusée';
      case 'RESET': return 'Calcul automatique';
      default: return outcome;
    }
  }

  adjustmentSourceLabel(source: string): string {
    switch (source) {
      case 'WEB_MEMBER': return 'Fiche membre (web)';
      case 'MOBILE_MEMBER': return 'Fiche membre (mobile)';
      case 'DELIVERY_CREATION': return 'Commande tontine';
      case 'RM_CONTROL': return 'Chef de recouvrement';
      case 'ADMIN_RESET': return 'Administrateur';
      default: return source;
    }
  }

  onAdjustSocietyShare(): void {
    if (!this.member || !this.canAdjustSocietyShare) {
      return;
    }
    this.openSocietyShareDialog(false);
  }

  private openSocietyShareDialog(mandatory = false): void {
    if (!this.member) {
      return;
    }
    const dialogRef = this.dialog.open(AdjustSocietyShareModalComponent, {
      width: '520px',
      panelClass: 'elykia-tontine-dialog',
      data: {
        member: this.member,
        mandatory,
        canReset: !mandatory && this.authService.hasRole('ROLE_RESET_TONTINE_SOCIETY_SHARE')
      }
    });
    dialogRef.afterClosed().subscribe((result: AdjustSocietyShareModalResult | null | undefined) => {
      if (!result || !this.member || ('deferred' in result && result.deferred)) {
        return;
      }
      const saved = result as TontineSocietyShareAdjustment;
      const memberId = this.member.id;
      this.loadSocietyShareAdjustments(memberId);
      this.showSuccess(saved.message || 'Part société enregistrée');
      // Toutes les vues reprennent le disponible après réajustement renvoyé par le serveur.
      this.tontineService.getMemberById(memberId).pipe(takeUntil(this.destroy$)).subscribe({
        next: (response) => {
          if (response.data) {
            this.member = response.data;
          }
          this.loadMemberDetails(memberId);
        },
        error: () => this.loadMemberDetails(memberId)
      });
    });
  }

  private loadSocietyShareAdjustments(memberId: number): void {
    this.loadingSocietyShareAdjustments = true;
    this.tontineService.getMemberSocietyShareAdjustments(memberId).pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: (response) => {
        this.societyShareAdjustments = response.data ?? [];
        this.loadingSocietyShareAdjustments = false;
      },
      error: () => {
        this.societyShareAdjustments = [];
        this.loadingSocietyShareAdjustments = false;
      }
    });
  }

  onEditMember(): void {
    if (!this.member) return;

    const dialogRef = this.dialog.open(AddMemberModalComponent, {
      width: '500px',
      data: { member: this.member }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result && this.member) {
        this.loadMemberDetails(this.member.id);
        this.loadAmountHistory(this.member.id);
        this.loadAmountHistoryArchives(this.member.id);
        this.showSuccess('Membre modifié avec succès');
      }
    });
  }

  async onCancelOrder(): Promise<void> {
    if (!this.canCancelOrder || !this.member?.delivery?.id) {
      return;
    }
    const confirmed = await this.alertService.showConfirmation(
      'Annuler la commande',
      'La commande sera annulée. Une demande de stock pas encore livrée sera annulée avec elle. Si la demande est déjà livrée, elle reste telle quelle : seule la commande en est retirée. Les cotisations déjà encaissées restent sur le solde.',
      'Annuler la commande',
      'Non'
    );
    if (!confirmed) {
      return;
    }
    this.deliveryService.cancelOrder(this.member.delivery.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.showSuccess('Commande annulée.');
        this.loadMemberDetails(this.member!.id);
      },
      error: (err) => this.showError(err?.message || 'La commande n\'a pas pu être annulée.')
    });
  }

  async onCancelDelivered(): Promise<void> {
    if (!this.canCancelDelivered || !this.member?.delivery?.id) {
      return;
    }
    const reason = await this.alertService.showReasonConfirmation(
      'Annuler la livraison',
      'La livraison sera annulée, ainsi que la vente qu\'elle a créée. Les articles reviennent au stock tontine du commercial. Le reliquat versé sur le compte du client est retiré. Les cotisations déjà encaissées restent. Le rapport du jour de la remise est corrigé. Une nouvelle livraison pourra ensuite être saisie.',
      'Annuler la livraison'
    );
    if (!reason) {
      return;
    }
    this.deliveryService.cancelDelivered(this.member.delivery.id, reason).pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.showSuccess('Livraison annulée. Le commercial peut en saisir une nouvelle.');
        this.loadMemberDetails(this.member!.id);
      },
      error: (err) => this.showError(err?.message || 'La livraison n\'a pas pu être annulée.')
    });
  }

  async onMarkAsDelivered(): Promise<void> {
    if (!this.canDeliverOrder || !this.member?.delivery?.id) return;
    if (this.currentSessionStatus !== TontineSessionStatus.CLOSED) {
      this.showError('La remise n\'est possible qu\'une fois la session clôturée.');
      return;
    }

    // « Livrer » présente d'abord l'aperçu : articles, solde net, reste à payer ou reliquat.
    const delivery = this.member.delivery;
    const previewData: TontineDeliverPreviewData = {
      clientName: `${this.member.client?.firstname ?? ''} ${this.member.client?.lastname ?? ''}`.trim(),
      reference: delivery.reference,
      items: delivery.items ?? [],
      totalAmount: delivery.totalAmount ?? 0,
      netContribution: delivery.netContribution ?? this.member.availableContribution ?? 0,
      ceiling: this.member.projectedBalance ?? null
    };
    const choice = await firstValueFrom(this.dialog.open<TontineDeliverPreviewDialogComponent,
      TontineDeliverPreviewData, TontineDeliverPreviewResult>(TontineDeliverPreviewDialogComponent, {
        width: '640px',
        maxWidth: '95vw',
        data: previewData
      }).afterClosed());

    if (choice === 'reduce') {
      this.openDeliveryEditor('REDUCE');
      return;
    }

    if (choice === 'confirm') {
      this.deliveryService.markDeliveryAsDelivered(delivery.id).pipe(
        takeUntil(this.destroy$)
      ).subscribe({
        next: () => {
          this.showSuccess('Commande livrée. Le reçu indique le total cotisé, utilisé et restant.');
          this.loadMemberDetails(this.member!.id);
        },
        error: (err) => {
          this.showError(err.message || 'Erreur lors de la mise à jour du statut de livraison');
        }
      });
    }
  }

  /** Nouvelle commande (session ouverte ou clôturée) ou livraison directe (session clôturée). */
  onPrepareDelivery(): void {
    if (!this.member) return;
    if (!this.sessionAllowsOrder) {
      this.showError('La commande n\'est possible que tant que la session est ouverte ou clôturée.');
      return;
    }
    if (!this.canCreateOrder) {
      return;
    }
    // La part société obligatoire se saisit dans la fenêtre de commande (comme sur le mobile).
    this.openDeliveryEditor('CREATE');
  }

  onChangePlannedDate(): void {
    const deliveryId = this.member?.delivery?.id;
    if (!this.canEditOrder || !deliveryId || this.plannedDateBusy) {
      return;
    }
    this.dialog.open(TontinePlannedDateDialogComponent, {
      width: '420px',
      data: {
        date: this.member?.delivery?.plannedDeliveryDate || null,
        reference: this.member?.delivery?.reference
      }
    }).afterClosed().subscribe((date: string | null) => {
      if (!date) {
        return;
      }
      this.plannedDateBusy = true;
      this.deliveryService.changePlannedDate(deliveryId, date).subscribe({
        next: (response) => {
          this.plannedDateBusy = false;
          if (this.member?.delivery && response.data) {
            this.member = {
              ...this.member,
              delivery: { ...this.member.delivery, plannedDeliveryDate: response.data.plannedDeliveryDate || date }
            };
          }
          this.showSuccess('Date de livraison mise à jour');
        },
        error: (err) => {
          this.plannedDateBusy = false;
          this.showError(err?.error?.message || err?.message || 'La date n\'a pas pu être modifiée.');
        }
      });
    });
  }

  /** Modifier la commande enregistrée, dans la limite du plafond (articles du stock ou du catalogue). */
  onEditOrder(): void {
    if (!this.canEditOrder) return;
    this.openDeliveryEditor('EDIT');
  }

  private openDeliveryEditor(mode: DeliveryEditorMode): void {
    if (!this.member) return;
    const data: DeliveryEditorData = {
      member: this.member,
      mode,
      delivery: mode === 'CREATE' ? undefined : this.member.delivery,
      sessionStatus: this.currentSessionStatus,
      societyShareAdjustmentMode: this.societyShareMode
    };
    const dialogRef = this.dialog.open(DeliveryArticleSelectionModalComponent, {
      width: '900px',
      maxHeight: '90vh',
      data
    });

    dialogRef.afterClosed().subscribe((result: DeliveryEditorResult | undefined) => {
      if (!result || !this.member) {
        return;
      }
      const saved = result.delivery;
      if (result.operation === 'DIRECT') {
        this.showSuccess('Livraison effectuée. Le reçu indique le total cotisé, utilisé et restant.');
      } else if (result.operation === 'EDIT') {
        this.showSuccess('Commande mise à jour');
      } else {
        this.showSuccess('Commande enregistrée');
      }
      this.loadMemberDetails(this.member.id);
      this.loadCollections(this.member.id);
      const deliveryId = saved?.id ?? this.member.delivery?.id;
      if (!deliveryId) {
        return;
      }
      void this.alertService.showConfirmation(
        result.operation === 'DIRECT' ? 'Reçu de livraison' : 'Reçu de commande',
        'Voulez-vous télécharger le reçu ?',
        'Télécharger',
        'Plus tard'
      ).then((confirmed) => {
        if (confirmed) {
          this.downloadOrderReceipt(deliveryId, saved?.reference);
        }
      });
    });
  }

  goBack(): void {
    this.router.navigate(['/tontine']);
  }

  private showSuccess(message: string): void {
    this.alertService.toastSuccess(message, 'Succès');
  }

  private showError(message: string): void {
    this.alertService.toastError(message, 'Erreur');
  }
}

