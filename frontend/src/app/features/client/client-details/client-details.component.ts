import { CommonModule } from '@angular/common';
import { Component, OnInit, ViewEncapsulation } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { ClientService, Client, ClientHistoryResponse, AdhesionSubmission, ClientAdhesion, ClientCommercialAssignmentDto, ClientCommercialAssignmentHistoryDto, PortfolioActivityType } from '../service/client.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { NgxSpinnerService } from 'ngx-spinner';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { CreditService } from '@features/sale/api/credit-api.service';
import { PageEvent } from '@angular/material/paginator';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTabsModule } from '@angular/material/tabs';
import { NgxPermissionsModule } from 'ngx-permissions';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { AlertService } from '@shared/service/alert.service';
import { ClientPhotoUrlService } from '@shared/service/client-photo-url.service';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { ClientKpiCardsComponent } from '../components/client-kpi-cards/client-kpi-cards.component';
import { ClientInfoCardComponent } from '../components/client-info-card/client-info-card.component';
import { ClientCreditListComponent } from '../components/client-credit-list/client-credit-list.component';
import { ClientCotisationHistoryComponent } from '../components/client-cotisation-history/client-cotisation-history.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-client-details',
  templateUrl: './client-details.component.html',
  styleUrls: ['./client-details.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [StatusFrPipe, 
    CommonModule,
    FormsModule,
    RouterModule,
    NgxPermissionsModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatTabsModule,
    ClientKpiCardsComponent,
    ClientInfoCardComponent,
    ClientCreditListComponent,
    ClientCotisationHistoryComponent,
  ],
})
export class ClientDetailsComponent implements OnInit {
  client: Client | undefined;
  clientDetails: any = {};
  clientHistory: ClientHistoryResponse | null = null;
  isLoading = true;
  /** Plain https string or trusted blob: SafeUrl for legacy PhotoStore streams. */
  safeProfilPhotoUrl: string | SafeUrl | null = null;
  clientId: number = 0;

  // Credits (Achats)
  credits: any[] = [];
  currentCreditPage = 0;
  creditPageSize = 5;
  totalCreditElements = 0;

  // Cotisations (Timeline)
  cotisations: any[] = [];
  currentCotisationPage = 0;
  cotisationPageSize = 10;
  totalCotisationElements = 0;

  isGestionnaire = false;
  dualCreditEnabled = false;
  adhesions: ClientAdhesion[] = [];
  adhesionSubmissions: AdhesionSubmission[] = [];
  adhesionLoading = false;
  topUpAmounts: Record<string, number> = {};

  commercialAssignments: ClientCommercialAssignmentDto[] = [];
  commercialHistory: ClientCommercialAssignmentHistoryDto[] = [];
  availableCommercials: any[] = [];
  newAssignmentCommercial = '';
  newAssignmentActivity: PortfolioActivityType = 'CREDIT';
  newAssignmentHandover = true;
  newAssignmentReason = '';
  portfolioBusy = false;

  constructor(
    private route: ActivatedRoute,
    private clientService: ClientService,
    private creditService: CreditService,
    private router: Router,
    private tokenStorage: TokenStorageService,
    private spinner: NgxSpinnerService,
    private sanitizer: DomSanitizer,
    private userService: UserService,
    private alertService: AlertService,
    private clientPhotoUrlService: ClientPhotoUrlService,
    private featureFlagService: FeatureFlagService
  ) {
    this.tokenStorage.checkConnectedUser();
  }

  ngOnInit(): void {
    this.isGestionnaire = this.userService.hasProfile(UserProfile.GESTIONNAIRE);
    this.dualCreditEnabled = this.featureFlagService.isFeatureEnabled(FeatureFlags.DualCreditAuthorization);
    this.route.params.subscribe(params => {
      this.clientId = +params['id'];
      this.loadAllData();
    });
  }

  loadAllData(): void {
    this.isLoading = true;
    this.safeProfilPhotoUrl = null;
    this.loadClient(this.clientId);
    this.loadClientDetails(this.clientId);
    this.loadCredits(this.clientId);
    this.loadCotisations(this.clientId);
    this.loadCommercialPortfolio(this.clientId);
    this.loadClientHistory(this.clientId);
  }

  loadClientHistory(clientId: number): void {
    this.clientService.getClientHistory(clientId).subscribe({
      next: (history) => { this.clientHistory = history; },
      error: () => { this.clientHistory = null; }
    });
  }

  isDormantOrArchived(): boolean {
    return this.client?.activationStatus === 'DORMANT' || this.client?.activationStatus === 'ARCHIVED';
  }

  navigateToRenew(clientId: number): void {
    this.router.navigate(['/client/renew', clientId]);
  }

  archiveCurrentClient(): void {
    if (!this.client) return;
    void this.alertService
      .showConfirmation(
        'Archiver ce client dormant',
        `Confirmez-vous l'archivage de ${this.client.lastname} ${this.client.firstname} ? Impossible s'il reste un crédit, une tontine, une commande ou un solde en cours (RG-33).`,
        'Archiver',
        'Annuler'
      )
      .then((ok) => {
        if (!ok || !this.client) return;
        this.clientService.archiveClient(this.client.id).subscribe({
          next: () => {
            this.alertService.toastSuccess('Client archivé avec succès.');
            this.loadAllData();
          },
          error: (err) => {
            this.alertService.showError(err?.error?.message || "Impossible d'archiver ce client.");
          },
        });
      });
  }

  loadCommercialPortfolio(clientId: number): void {
    this.clientService.getClientCommercialAssignments(clientId).subscribe({
      next: (rows) => { this.commercialAssignments = rows || []; },
      error: () => { this.commercialAssignments = []; }
    });
    this.clientService.getClientCommercialAssignmentHistory(clientId).subscribe({
      next: (rows) => { this.commercialHistory = rows || []; },
      error: () => { this.commercialHistory = []; }
    });
    if (this.availableCommercials.length === 0) {
      this.clientService.getAgents().subscribe({
        next: (agents) => { this.availableCommercials = agents || []; },
        error: () => { this.availableCommercials = []; }
      });
    }
  }

  submitCommercialAssignment(): void {
    if (!this.newAssignmentCommercial || this.portfolioBusy) return;
    this.portfolioBusy = true;
    this.clientService.assignClientCommercial(this.clientId, {
      commercialUsername: this.newAssignmentCommercial,
      activityType: this.newAssignmentActivity,
      primary: this.newAssignmentHandover,
      handoverFromExisting: this.newAssignmentHandover,
      reason: this.newAssignmentReason || undefined
    }).subscribe({
      next: () => {
        this.portfolioBusy = false;
        this.newAssignmentReason = '';
        this.alertService.toastSuccess('Affectation commerciale enregistrée', 'Portefeuille');
        this.loadClient(this.clientId);
        this.loadCommercialPortfolio(this.clientId);
      },
      error: () => {
        this.portfolioBusy = false;
        this.alertService.toastError('Impossible de mettre à jour l\'affectation commerciale', 'Portefeuille');
      }
    });
  }

  toggleAssignmentStatus(a: ClientCommercialAssignmentDto): void {
    if (this.portfolioBusy) return;
    const nextStatus = a.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.portfolioBusy = true;
    this.clientService.changeClientCommercialStatus(this.clientId, a.id, {
      status: nextStatus,
      primary: nextStatus === 'ACTIVE' ? a.primary : false,
      reason: nextStatus === 'INACTIVE' ? 'Mis en consultation seule' : 'Réactivé pour nouvelles opérations'
    }).subscribe({
      next: () => {
        this.portfolioBusy = false;
        this.alertService.toastSuccess(nextStatus === 'ACTIVE' ? 'Commercial réactivé' : 'Commercial passé en consultation seule (inactif)', 'Portefeuille');
        this.loadClient(this.clientId);
        this.loadCommercialPortfolio(this.clientId);
      },
      error: () => {
        this.portfolioBusy = false;
        this.alertService.toastError('Échec du changement de statut', 'Portefeuille');
      }
    });
  }

  loadClient(clientId: number): void {
    this.clientService.getClientById(clientId).subscribe(
      (response: any) => {
        if (response && response.data) {
          this.client = response.data;
          this.resolveProfilPhoto(response.data);
          if (this.dualCreditEnabled) {
            this.loadAdhesions(this.clientId);
          }
        }
        this.checkLoadingComplete();
      },
      error => {
        console.error('Erreur chargement client', error);
        this.checkLoadingComplete();
      }
    );
  }

  /**
   * Prefer short-lived MinIO URL from the backend; fall back to legacy PhotoStore stream.
   * Never bind raw MinIO public URLs from the DTO (bucket is private).
   */
  resolveProfilPhoto(client: Client): void {
    const hasMinioMarker = !!(client.profilPhotoUrl || client.profilPhotoThumbUrl);
    if (hasMinioMarker) {
      this.clientPhotoUrlService.getUrl(client.id, 'PROFIL', 'THUMB').subscribe({
        next: (entry) => {
          if (entry?.url) {
            // https / signed MinIO — Angular allows plain https in img[src]
            this.safeProfilPhotoUrl = entry.url;
            return;
          }
          if (entry?.legacy) {
            // Transitional: photo still only in PhotoStore
            this.loadLegacyProfilPhotoStream(client.id);
            return;
          }
          // Thumb missing but original may exist — try ORIGINAL once
          this.clientPhotoUrlService.getUrl(client.id, 'PROFIL', 'ORIGINAL').subscribe({
            next: (orig) => {
              if (orig?.url) {
                this.safeProfilPhotoUrl = orig.url;
              } else {
                this.safeProfilPhotoUrl = null;
              }
            },
            error: () => { this.safeProfilPhotoUrl = null; }
          });
        },
        error: () => {
          this.safeProfilPhotoUrl = null;
        }
      });
      return;
    }

    this.loadLegacyProfilPhotoStream(client.id);
  }

  /** @deprecated Transitional PhotoStore path — remove when migration is complete. */
  private loadLegacyProfilPhotoStream(clientId: number): void {
    this.clientService.getProfilPhotoStream(clientId).subscribe(
      (image: Blob) => {
        if (image && image.size > 0) {
          const objectURL = URL.createObjectURL(image);
          // blob: from authenticated API stream — requires trust for img[src]
          this.safeProfilPhotoUrl = this.sanitizer.bypassSecurityTrustUrl(objectURL); // NOSONAR
        } else {
          this.safeProfilPhotoUrl = null;
        }
      },
      error => {
        console.error('Erreur chargement photo de profil', error);
        this.safeProfilPhotoUrl = null;
      }
    );
  }

  loadClientDetails(clientId: number): void {
    this.creditService.getClientDetails(clientId).subscribe(
      (response: any) => {
        if (response.statusCode === 200) {
          this.clientDetails = response.data;
        }
        this.checkLoadingComplete();
      },
      error => {
        console.error('Erreur chargement détails client', error);
        this.checkLoadingComplete();
      }
    );
  }

  loadCredits(clientId: number): void {
    // Use searchCredits instead of getCreditsByClient to fetch all history
    const searchDto = {
      clientId: clientId
    };

    this.creditService.searchCredits(searchDto, this.currentCreditPage, this.creditPageSize).subscribe(
      (response: any) => {
        if (response.statusCode === 200) {
          this.credits = response.data.content;
          // Sort credits by ID descending (newest first)
          this.credits.sort((a: any, b: any) => b.id - a.id);
          this.totalCreditElements = response.data.page.totalElements;
        }
        this.checkLoadingComplete();
      },
      error => {
        console.error('Erreur chargement crédits', error);
        this.checkLoadingComplete();
      }
    );
  }

  loadCotisations(clientId: number): void {
    this.creditService.getCreditHistoryByClient(clientId, this.currentCotisationPage, this.cotisationPageSize, 'id,desc').subscribe(
      data => {
        if (data.statusCode === 200) {
          this.cotisations = data.data.content;
          // Sort cotisations by ID descending (newest first)
          this.cotisations.sort((a: any, b: any) => b.id - a.id);
          this.totalCotisationElements = data.data.page.totalElements;
        }
        this.checkLoadingComplete();
      },
      error => {
        console.error('Erreur chargement cotisations', error);
        this.checkLoadingComplete();
      }
    );
  }

  checkLoadingComplete(): void {
    this.isLoading = false;
  }

  onCancel(): void {
    this.router.navigate(['/client/list']);
  }

  navigateToEdit(clientId: number): void {
    this.router.navigate(['/client/add', clientId]);
  }

  onCreditPageChange(event: PageEvent): void {
    this.currentCreditPage = event.pageIndex;
    this.creditPageSize = event.pageSize;
    this.loadCredits(this.clientId);
  }

  onCotisationPageChange(event: PageEvent): void {
    this.currentCotisationPage = event.pageIndex;
    this.cotisationPageSize = event.pageSize;
    this.loadCotisations(this.clientId);
  }

  getStatusClass(status: string): string {
    switch (status) {
      case 'COMPLETED': return 'badge-success';
      case 'PENDING': return 'badge-warning';
      case 'CANCELLED': return 'badge-danger';
      default: return 'badge-secondary';
    }
  }

  loadAdhesions(clientId: number): void {
    this.clientService.getAdhesions(clientId).subscribe({
      next: (adhesions) => { this.adhesions = adhesions; },
      error: (err) => console.error('Erreur chargement des adhésions', err)
    });
    if (this.isGestionnaire) {
      this.clientService.getAdhesionSubmissions(clientId).subscribe({
        next: (rows) => { this.adhesionSubmissions = rows; },
        error: (err) => console.error('Erreur chargement des déclarations d\'adhésion', err)
      });
    }
  }

  adhesionLabel(type: string): string {
    switch (type) {
      case 'BUSINESS': return 'Business';
      case 'EVENT': return 'Événement';
      default: return 'Personnel';
    }
  }

  hasActive(type: ClientAdhesion['adhesionType']): boolean {
    return this.adhesions.some(item => item.adhesionType === type && item.status === 'ACTIVE');
  }

  pendingSubmissions(): AdhesionSubmission[] {
    return this.adhesionSubmissions.filter(item => item.status === 'INITIE');
  }

  subscribeAdhesion(type: ClientAdhesion['adhesionType']): void {
    if (!this.client) {
      return;
    }
    const fee = type === 'PERSONAL' ? '500' : '2 000';
    void this.alertService.showConfirmation(
      'Souscrire une adhésion',
      `Encaisser ${fee} FCFA pour l'adhésion ${this.adhesionLabel(type)} ?`,
      'Encaisser',
      'Annuler'
    ).then((confirmed) => {
      if (!confirmed || !this.client) {
        return;
      }
      this.adhesionLoading = true;
      this.clientService.subscribeAdhesion(this.client.id, type).subscribe({
        next: (adhesions) => {
          this.adhesions = adhesions;
          this.adhesionLoading = false;
          this.alertService.toastSuccess('Adhésion enregistrée');
          this.loadClient(this.clientId);
        },
        error: (err) => {
          this.adhesionLoading = false;
          this.alertService.showError(err.error?.message || 'Impossible d\'enregistrer l\'adhésion');
        }
      });
    });
  }

  topUpAdhesion(type: ClientAdhesion['adhesionType']): void {
    if (!this.client) {
      return;
    }
    const amount = Number(this.topUpAmounts[type]);
    if (!amount || amount <= 0) {
      this.alertService.showWarning('Indiquez un montant à ajouter au solde.');
      return;
    }
    this.adhesionLoading = true;
    this.clientService.topUpAdhesion(this.client.id, type, amount).subscribe({
      next: (adhesions) => {
        this.adhesions = adhesions;
        this.topUpAmounts[type] = 0;
        this.adhesionLoading = false;
        this.alertService.toastSuccess('Solde mis à jour');
      },
      error: (err) => {
        this.adhesionLoading = false;
        this.alertService.showError(err.error?.message || 'Impossible d\'ajouter au solde');
      }
    });
  }

  validateSubmission(submission: AdhesionSubmission): void {
    this.adhesionLoading = true;
    this.clientService.validateAdhesionSubmission(this.clientId, submission.id).subscribe({
      next: () => {
        this.adhesionLoading = false;
        this.alertService.toastSuccess('Déclaration validée');
        this.loadAdhesions(this.clientId);
        this.loadClient(this.clientId);
      },
      error: (err) => {
        this.adhesionLoading = false;
        this.alertService.showError(err.error?.message || 'Validation impossible');
      }
    });
  }

  rejectSubmission(submission: AdhesionSubmission): void {
    void this.alertService.showConfirmation(
      'Rejeter la déclaration',
      'La déclaration Mobile Money sera rejetée.',
      'Rejeter',
      'Annuler'
    ).then((confirmed) => {
      if (!confirmed) {
        return;
      }
      this.adhesionLoading = true;
      this.clientService.rejectAdhesionSubmission(this.clientId, submission.id, 'Rejetée par le gestionnaire').subscribe({
        next: () => {
          this.adhesionLoading = false;
          this.alertService.toastSuccess('Déclaration rejetée');
          this.loadAdhesions(this.clientId);
        },
        error: (err) => {
          this.adhesionLoading = false;
          this.alertService.showError(err.error?.message || 'Rejet impossible');
        }
      });
    });
  }
}

