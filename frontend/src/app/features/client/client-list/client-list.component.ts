import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { BulkPortfolioOperationMode, BulkPortfolioOperationRequest, BulkPortfolioPreviewDto, ClientActivationStatus, ClientService, Client, ClientKpis, PortfolioActivityType } from '../service/client.service';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { Router, RouterModule } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { SharedComponentsModule } from '@shared/components/shared-components.module';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AlertService } from '@shared/service/alert.service';
import { AuthService } from '@features/auth/service/auth.service';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { Collector } from '@features/sale/api/collector.types';
import { NgxSpinnerService } from 'ngx-spinner';

interface ClientListState {
  searchTerm: string;
  currentPage: number;
  pageSize: number;
  sortField: string;
  selectedCommercial: string | null;
  selectedCollectorType?: 'ALL' | 'CREDIT' | 'TONTINE';
  selectedRegistrationSource?: 'ALL' | 'CUSTOMER_SPACE';
  selectedActivationStatus?: 'ACTIVE' | 'DORMANT' | 'ARCHIVED' | 'ALL';
}

@Component({
  selector: 'app-client-list',
  templateUrl: './client-list.component.html',
  styleUrls: ['./client-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterModule,
    NgxPermissionsModule,
    MatPaginatorModule,
    MatCheckboxModule,
    MatIconModule,
    SharedComponentsModule,
  ],
})
export class ClientListComponent implements OnInit, OnDestroy {
  private readonly STATE_KEY = 'clientListState';
  private dateIntervalId?: ReturnType<typeof setInterval>;

  clients: Client[] = [];
  currentPage = 0;
  pageSize = 10;
  totalElement = 0;
  isLoading = true;
  sortField = 'id,desc';
  searchTerm = '';
  selectedCommercial: string | null = null;
  selectedCollectorType: 'ALL' | 'CREDIT' | 'TONTINE' = 'ALL';
  selectedRegistrationSource: 'ALL' | 'CUSTOMER_SPACE' = 'ALL';
  /** RG-27 : filtre « Actifs » sélectionné par défaut. */
  selectedActivationStatus: 'ACTIVE' | 'DORMANT' | 'ARCHIVED' | 'ALL' = 'ACTIVE';

  currentDate = new Date();
  lastUpdate = new Date();
  clientKpis: ClientKpis | null = null;
  dualCreditEnabled = false;
  isGestionnaire = false;

  exportLoading = false;

  selectedClients: Set<number> = new Set();
  isAllSelected = false;
  showBulkAssignCollectorModal = false;
  collectors: Collector[] = [];
  selectedCreditCollector = '';
  selectedTontineCollector = '';
  transferInProgressCredits = false;

  showBulkPortfolioModal = false;
  bulkMode: BulkPortfolioOperationMode = 'HANDOVER_RELAY';
  bulkActivityScope: 'BOTH' | 'CREDIT' | 'TONTINE' = 'BOTH';
  bulkSourceCommercial = '';
  bulkTargetCommercial = '';
  bulkQuarter = '';
  bulkReason = '';
  bulkPreview: BulkPortfolioPreviewDto | null = null;

  constructor(
    private clientService: ClientService,
    private router: Router,
    private tokenStorage: TokenStorageService,
    private alertService: AlertService,
    private authService: AuthService,
    private featureFlagService: FeatureFlagService,
    private userService: UserService,
    private spinner: NgxSpinnerService
  ) {
    this.tokenStorage.checkConnectedUser();
  }

  ngOnInit(): void {
    this.dualCreditEnabled = this.featureFlagService.isFeatureEnabled(FeatureFlags.DualCreditAuthorization);
    this.isGestionnaire = this.userService.hasProfile(UserProfile.GESTIONNAIRE);
    this.restoreState();
    this.loadClientKpis();
    this.loadClient();
    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
  }

  ngOnDestroy(): void {
    this.saveState();
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  private getEffectiveUsername(): string {
    const currentUser = this.authService.getCurrentUser();
    return this.selectedCommercial || currentUser?.username || '';
  }

  loadClientKpis(): void {
    const username = this.getEffectiveUsername();
    this.clientService.getClientKpis(username, this.selectedCollectorType).subscribe({
      next: (kpis) => {
        this.clientKpis = kpis;
      },
      error: (err) => {
        console.error('Erreur chargement KPI clients', err);
      }
    });
  }

  loadClient(): void {
    this.isLoading = true;
    const usernameToUse = this.getEffectiveUsername();

    this.clientService.getClients(
      this.currentPage,
      this.pageSize,
      this.sortField,
      usernameToUse,
      this.searchTerm,
      false,
      this.selectedCollectorType,
      this.selectedRegistrationSource,
      undefined,
      this.selectedActivationStatus
    ).subscribe({
      next: (data) => {
        if (data.statusCode === 200) {
          this.clients = data.data.content;
          this.totalElement = data.data.page?.totalElements ?? data.data.totalElements ?? 0;
          this.lastUpdate = new Date();
        } else {
          this.alertService.showError(data.message || 'Une erreur est survenue');
        }
        this.isLoading = false;
        this.saveState();
      },
      error: (err) => {
        this.isLoading = false;
        this.alertService.showError('Erreur de communication avec le serveur');
        console.error(err);
      }
    });
  }

  onSearch(): void {
    this.currentPage = 0;
    this.saveState();
    this.loadClientKpis();
    this.loadClient();
  }

  clearSearch(): void {
    this.searchTerm = '';
    this.currentPage = 0;
    this.saveState();
    this.loadClientKpis();
    this.loadClient();
  }

  refresh(): void {
    this.loadClientKpis();
    this.loadClient();
  }

  downloadClientsPdf(): void {
    if (!this.selectedCommercial) {
      return;
    }
    this.exportLoading = true;
    this.clientService.exportClientsPdf(this.selectedCommercial).subscribe({
      next: (data) => {
        const blob = new Blob([data], { type: 'application/pdf' });
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `fiche_client_${this.selectedCommercial}.pdf`;
        link.click();
        window.URL.revokeObjectURL(url);
        this.exportLoading = false;
        this.alertService.toastSuccess('Fiche Client téléchargée avec succès');
      },
      error: (err) => {
        console.error('Export PDF clients', err);
        this.alertService.toastError('Erreur lors du téléchargement du PDF');
        this.exportLoading = false;
      }
    });
  }

  resetFilters(): void {
    this.searchTerm = '';
    this.selectedCommercial = null;
    this.selectedCollectorType = 'ALL';
    this.selectedRegistrationSource = 'ALL';
    this.selectedActivationStatus = 'ACTIVE';
    this.currentPage = 0;
    this.saveState();
    this.loadClientKpis();
    this.loadClient();
  }

  onActivationStatusChange(status: 'ACTIVE' | 'DORMANT' | 'ARCHIVED' | 'ALL'): void {
    if (this.selectedActivationStatus === status) return;
    this.selectedActivationStatus = status;
    this.currentPage = 0;
    this.selectedClients.clear();
    this.isAllSelected = false;
    this.saveState();
    this.loadClient();
  }

  onRegistrationSourceChange(source: 'ALL' | 'CUSTOMER_SPACE'): void {
    if (this.selectedRegistrationSource === source) return;
    this.selectedRegistrationSource = source;
    this.currentPage = 0;
    this.selectedClients.clear();
    this.isAllSelected = false;
    this.saveState();
    this.loadClient();
  }

  isSelfRegistered(client: Client): boolean {
    return client.registrationSource === 'CUSTOMER_SPACE';
  }

  isDormantOrArchived(client: Client): boolean {
    return client.activationStatus === 'DORMANT' || client.activationStatus === 'ARCHIVED';
  }

  renewClient(clientId: number): void {
    this.saveState();
    this.router.navigate(['/client/renew', clientId]);
  }

  archiveClient(client: Client): void {
    void this.alertService
      .showConfirmation(
        'Archiver ce client dormant',
        `Voulez-vous archiver ${client.lastname} ${client.firstname} ? L'opération sera bloquée si le client détient un crédit, une tontine, une commande ou un solde en cours (RG-33).`,
        'Archiver',
        'Annuler'
      )
      .then((confirmed) => {
        if (!confirmed) return;
        this.clientService.archiveClient(client.id).subscribe({
          next: () => {
            this.alertService.toastSuccess('Client archivé avec succès.');
            this.loadClientKpis();
            this.loadClient();
          },
          error: (err) => {
            this.alertService.showError(err?.error?.message || "Impossible d'archiver ce client.");
          },
        });
      });
  }

  goToValidationSettings(): void {
    this.saveState();
    this.router.navigate(['/client/validation-settings']);
  }

  onPageChange(event: PageEvent): void {
    this.currentPage = event.pageIndex;
    this.pageSize = event.pageSize;
    this.selectedClients.clear();
    this.isAllSelected = false;
    this.saveState();
    this.loadClient();
  }

  deleteClient(id: number): void {
    this.alertService.showConfirmation('Confirmation de suppression', 'Êtes-vous sûr de vouloir supprimer ce client ?', 'Oui, supprimer', 'Annuler')
      .then((result) => {
        if (result) {
          this.clientService.deleteClient(id).subscribe({
            next: (resp: any) => {
              if (resp.statusCode === 200) {
                this.alertService.showSuccess('Le client a été supprimé avec succès.', 'Suppression réussie!');
                this.loadClientKpis();
                this.loadClient();
              } else {
                this.alertService.showError('Erreur lors de la suppression du client : ' + resp.message);
              }
            },
            error: (error) => {
              this.alertService.showError('Erreur lors de la suppression du client');
              console.error('Erreur lors de la suppression du client', error);
            }
          });
        }
      });
  }

  addClient(): void {
    this.saveState();
    this.router.navigate(['/client/add']);
  }

  viewDetails(clientId: number): void {
    this.saveState();
    this.router.navigate(['/client/details', clientId]);
  }

  editClient(clientId: number): void {
    this.saveState();
    this.router.navigate(['/client/add', clientId]);
  }

  onCommercialSelected(commercial: string | null): void {
    this.selectedCommercial = commercial;
    this.currentPage = 0;
    this.selectedClients.clear();
    this.isAllSelected = false;
    this.saveState();
    this.loadClientKpis();
    this.loadClient();
  }

  onCollectorTypeChange(type: 'ALL' | 'CREDIT' | 'TONTINE'): void {
    if (this.selectedCollectorType === type) return;
    this.selectedCollectorType = type;
    this.currentPage = 0;
    this.selectedClients.clear();
    this.isAllSelected = false;
    this.saveState();
    this.loadClientKpis();
    this.loadClient();
  }

  toggleSelection(clientId: number): void {
    if (this.selectedClients.has(clientId)) {
      this.selectedClients.delete(clientId);
    } else {
      this.selectedClients.add(clientId);
    }
    this.isAllSelected = this.clients.length > 0 && this.selectedClients.size === this.clients.length;
  }

  toggleAllSelection(): void {
    if (this.isAllSelected) {
      this.selectedClients.clear();
    } else {
      this.clients.forEach(c => this.selectedClients.add(c.id));
    }
    this.isAllSelected = !this.isAllSelected;
  }

  isSelected(clientId: number): boolean {
    return this.selectedClients.has(clientId);
  }

  openBulkPortfolioModal(): void {
    this.loadCollectors();
    this.bulkSourceCommercial = this.selectedCommercial || '';
    this.bulkPreview = null;
    this.showBulkPortfolioModal = true;
  }

  closeBulkPortfolioModal(): void {
    this.showBulkPortfolioModal = false;
    this.bulkPreview = null;
  }

  private buildBulkPortfolioPayload(): BulkPortfolioOperationRequest {
    const activityTypes: PortfolioActivityType[] = this.bulkActivityScope === 'BOTH'
      ? ['CREDIT', 'TONTINE']
      : [this.bulkActivityScope];
    return {
      mode: this.bulkMode,
      activityTypes,
      sourceCommercialUsername: this.bulkSourceCommercial || undefined,
      targetCommercialUsername: this.bulkTargetCommercial || undefined,
      clientIds: this.selectedClients.size > 0 ? Array.from(this.selectedClients) : undefined,
      quarter: this.bulkQuarter || undefined,
      transferInProgressCredits: this.transferInProgressCredits,
      reason: this.bulkReason || undefined
    };
  }

  previewBulkPortfolio(): void {
    this.clientService.previewBulkPortfolioOperation(this.buildBulkPortfolioPayload()).subscribe({
      next: (preview) => { this.bulkPreview = preview; },
      error: (err) => { this.alertService.showError(err?.error?.message || 'Aperçu impossible'); }
    });
  }

  confirmBulkPortfolio(): void {
    this.spinner.show();
    this.clientService.executeBulkPortfolioOperation(this.buildBulkPortfolioPayload()).subscribe({
      next: (res) => {
        this.spinner.hide();
        this.alertService.showSuccess(
          `Opération de portefeuille exécutée sur ${res.impactedClientsCount} client(s) (${res.impactedAssignmentsCount} affectation(s)).`
        );
        this.closeBulkPortfolioModal();
        this.selectedClients.clear();
        this.isAllSelected = false;
        this.loadClient();
        this.loadClientKpis();
      },
      error: (err) => {
        this.spinner.hide();
        this.alertService.showError(err?.error?.message || 'Erreur lors de l\'opération de portefeuille en masse.');
      }
    });
  }

  openBulkAssignCollectorModal(): void {
    if (this.selectedClients.size === 0) {
      this.alertService.showWarning('Veuillez sélectionner au moins un client.');
      return;
    }
    this.loadCollectors();
    this.showBulkAssignCollectorModal = true;
  }

  closeBulkAssignCollectorModal(): void {
    this.showBulkAssignCollectorModal = false;
    this.selectedCreditCollector = '';
    this.selectedTontineCollector = '';
    this.transferInProgressCredits = false;
  }

  confirmBulkAssignCollector(): void {
    if (!this.selectedCreditCollector && !this.selectedTontineCollector) {
      this.alertService.showWarning('Veuillez sélectionner au moins un commercial crédit ou tontine.');
      return;
    }

    const selected = this.clients.filter(c => this.selectedClients.has(c.id));
    const creditUnchanged = !this.selectedCreditCollector
      || (selected.length > 0 && selected.every(c => c.collector === this.selectedCreditCollector));
    const tontineUnchanged = !this.selectedTontineCollector
      || (selected.length > 0 && selected.every(c => c.tontineCollector === this.selectedTontineCollector));
    if (creditUnchanged && tontineUnchanged) {
      this.alertService.showWarning(
        'Le(s) commercial(aux) sélectionné(s) sont déjà assignés aux clients choisis.'
      );
      return;
    }

    const dto: {
      clientIds: number[];
      collector?: string;
      tontineCollector?: string;
      transferInProgressCredits?: boolean;
    } = {
      clientIds: Array.from(this.selectedClients),
      transferInProgressCredits: this.transferInProgressCredits && !!this.selectedCreditCollector
    };
    if (this.selectedCreditCollector) {
      dto.collector = this.selectedCreditCollector;
    }
    if (this.selectedTontineCollector) {
      dto.tontineCollector = this.selectedTontineCollector;
    }

    this.spinner.show();
    this.clientService.bulkAssignCollectors(dto).subscribe({
      next: () => {
        this.spinner.hide();
        this.alertService.showSuccess(
          this.transferInProgressCredits && this.selectedCreditCollector
            ? 'Changement de commercial effectué. Le transfert des ventes en cours a été lancé.'
            : 'Changement de commercial effectué avec succès.'
        );
        this.closeBulkAssignCollectorModal();
        this.selectedClients.clear();
        this.isAllSelected = false;
        this.loadClient();
      },
      error: (error) => {
        this.spinner.hide();
        this.alertService.showError(error.error?.message || 'Erreur lors du changement de commercial.');
        console.error(error);
      }
    });
  }

  private loadCollectors(): void {
    if (this.collectors.length > 0) {
      return;
    }
    this.clientService.getAgents().subscribe({
      next: (data) => {
        this.collectors = data;
      },
      error: (error) => {
        console.error('Erreur lors du chargement des commerciaux', error);
        this.alertService.showError('Erreur lors du chargement des commerciaux');
        this.collectors = [];
      }
    });
  }

  private saveState(): void {
    const state: ClientListState = {
      searchTerm: this.searchTerm,
      currentPage: this.currentPage,
      pageSize: this.pageSize,
      sortField: this.sortField,
      selectedCommercial: this.selectedCommercial,
      selectedCollectorType: this.selectedCollectorType,
      selectedRegistrationSource: this.selectedRegistrationSource,
      selectedActivationStatus: this.selectedActivationStatus
    };
    sessionStorage.setItem(this.STATE_KEY, JSON.stringify(state));
  }

  private restoreState(): void {
    const saved = sessionStorage.getItem(this.STATE_KEY);
    if (!saved) return;
    try {
      const state = JSON.parse(saved) as ClientListState;
      this.searchTerm = state.searchTerm ?? '';
      this.currentPage = state.currentPage ?? 0;
      this.pageSize = state.pageSize ?? 10;
      this.sortField = state.sortField ?? 'id,desc';
      this.selectedCommercial = state.selectedCommercial ?? null;
      this.selectedCollectorType = state.selectedCollectorType ?? 'ALL';
      this.selectedRegistrationSource = state.selectedRegistrationSource ?? 'ALL';
      this.selectedActivationStatus = state.selectedActivationStatus ?? 'ACTIVE';
    } catch (e) {
      console.error('Erreur restauration état liste clients', e);
    }
  }
}
