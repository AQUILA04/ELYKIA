import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineCancelRequestRow,
  TontineMembershipRequestRow,
  TontineSyncRejectionRow,
  TontineV2Service,
  apiMessage,
  fcfa,
} from '../../tontine-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-inbox',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="À traiter · Tontine"
        title="Demandes et rejets"
        subtitle="Annulations COM → ADM (décision administrateur seul), adhésions espace client et journal en lecture seule des synchronisations rejetées."
        icon="inbox"
      />

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <ely-segmented [options]="tabOptions" [value]="activeTab()" ariaLabel="Onglets à traiter" (valueChange)="onTabChange($event)" />
          <a class="tontine-link" routerLink="/tontine/society-share">Réajustements part société</a>
        </div>

        @if (activeTab() === 'cancels') {
          <div class="tontine-note">
            <span>
              Une collecte déjà versée au guichet reste annulable (contre-passation sur le registre Finance).
              Toute annulation laissant une commande validée non couverte est refusée automatiquement.
            </span>
          </div>
          @if (loading()) {
            <ely-empty-state title="Chargement des demandes d'annulation" [loading]="true" icon="hourglass_empty" />
          } @else if (cancels().content.length === 0) {
            <ely-empty-state title="Aucune demande d'annulation" icon="inbox" />
          } @else {
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Collecte</th>
                    <th>Commercial</th>
                    <th class="tontine-num">Montant</th>
                    <th>Versement</th>
                    <th>Motif</th>
                    <th>État</th>
                    <th>Décision ADM</th>
                  </tr>
                </thead>
                <tbody>
                  @for (req of cancels().content; track req.id) {
                    <tr>
                      <td class="tontine-mono">#{{ req.tontineCollectionId }}</td>
                      <td class="tontine-mono">{{ req.commercialUsername }}</td>
                      <td class="tontine-num">{{ money(req.amount) }}</td>
                      <td>
                        <ely-pill [tone]="req.alreadyDeposited ? 'primary' : 'neutral'">
                          {{ req.alreadyDeposited ? ('Versée · ' + (req.depositReference || '')) : 'Non versée' }}
                        </ely-pill>
                      </td>
                      <td>{{ req.reason }}</td>
                      <td><ely-pill [tone]="req.status === 'PENDING' ? 'warn' : req.status === 'APPROVED' ? 'ok' : 'late'">{{ req.status | statusFr }}</ely-pill></td>
                      <td>
                        @if (req.status === 'PENDING') {
                          <div class="tontine-actions">
                            <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="decideCancel(req.id, false)">Refuser</button>
                            <button type="button" class="tontine-btn tontine-btn--sm tontine-btn--primary" [disabled]="busy()" (click)="decideCancel(req.id, true)">Approuver</button>
                          </div>
                        } @else {
                          <span class="tontine-muted">{{ req.decidedBy || '—' }}</span>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <ely-paginator
              [pageIndex]="cancels().page.number"
              [pageSize]="cancels().page.size"
              [totalElements]="cancels().page.totalElements"
              [totalPages]="cancels().page.totalPages"
              (pageChange)="onPageChange($event)"
            />
          }
        }

        @if (activeTab() === 'memberships') {
          <div class="tontine-note">
            <span>
              Demandes d'adhésion reçues de l'espace client. Attribuez le commercial initiateur avant validation.
            </span>
          </div>
          @if (loading()) {
            <ely-empty-state title="Chargement des demandes d'adhésion" [loading]="true" icon="hourglass_empty" />
          } @else if (memberships().content.length === 0) {
            <ely-empty-state title="Aucune demande d'adhésion" icon="person_add" />
          } @else {
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Demande</th>
                    <th>Client</th>
                    <th>Session</th>
                    <th>Pack</th>
                    <th>Source</th>
                    <th class="tontine-num">Mise proposée</th>
                    <th class="tontine-num">Droit d'entrée</th>
                    <th>Commercial attribué</th>
                    <th>État</th>
                    <th>Décision</th>
                  </tr>
                </thead>
                <tbody>
                  @for (req of memberships().content; track req.id) {
                    <tr>
                      <td class="tontine-mono">#{{ req.id }}</td>
                      <td>{{ req.clientName || ('Client #' + req.clientId) }}</td>
                      <td class="tontine-mono">Session #{{ req.tontineSessionId }}</td>
                      <td>
                        {{ req.packName || (req.tontinePackId ? ('Pack #' + req.tontinePackId) : 'Formule libre') }}
                        @if (hasChoices(req.packSlots)) {
                          @for (slot of req.packSlots; track slot.packItemId) {
                            <div class="tontine-muted">{{ slot.slotLabel }} : {{ slot.articleName }}</div>
                          }
                        }
                      </td>
                      <td>{{ req.source === 'CUSTOMER_SPACE' ? 'Espace client' : (req.source || 'Espace client') }}</td>
                      <td class="tontine-num">{{ money(req.proposedAmount) }}</td>
                      <td class="tontine-num">
                        {{ req.membershipFeeAmount ? money(req.membershipFeeAmount) : 'Adhésion gratuite' }}
                        @if (req.membershipFeeStatus && req.membershipFeeAmount) {
                          <div class="tontine-muted">{{ feeStatusLabel(req.membershipFeeStatus) }}</div>
                        }
                        @if (req.membershipFeeReference) {
                          <div class="tontine-muted tontine-mono">{{ req.membershipFeePhone }} · réf. {{ req.membershipFeeReference }}</div>
                        }
                      </td>
                      <td>
                        @if (req.status === 'PENDING') {
                          <input
                            class="tontine-input tontine-mono"
                            [(ngModel)]="commercialByRequest[req.id]"
                            placeholder="COM003"
                            [attr.aria-label]="'Commercial pour demande ' + req.id"
                          />
                        } @else {
                          <span class="tontine-mono">{{ req.assignedCommercialUsername || '—' }}</span>
                        }
                      </td>
                      <td><ely-pill [tone]="req.status === 'PENDING' ? 'warn' : req.status === 'APPROVED' ? 'ok' : 'late'">{{ membershipStatusLabel(req.status) }}</ely-pill></td>
                      <td>
                        @if (req.status === 'PENDING') {
                          <div class="tontine-actions">
                            <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="decideMembership(req.id, false)">Refuser</button>
                            <button type="button" class="tontine-btn tontine-btn--sm tontine-btn--primary" [disabled]="busy()" (click)="decideMembership(req.id, true)">Valider</button>
                          </div>
                        } @else if (req.membershipFeeStatus === 'REFUND_DUE' && req.membershipFeePaymentId) {
                          <div class="tontine-actions">
                            <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="settleFee(req.membershipFeePaymentId, true)">Remboursé</button>
                            <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="settleFee(req.membershipFeePaymentId, false)">Action manuelle</button>
                          </div>
                        } @else {
                          <span class="tontine-muted">{{ req.decidedBy || '—' }}</span>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <ely-paginator
              [pageIndex]="memberships().page.number"
              [pageSize]="memberships().page.size"
              [totalElements]="memberships().page.totalElements"
              [totalPages]="memberships().page.totalPages"
              (pageChange)="onPageChange($event)"
            />
          }
        }

        @if (activeTab() === 'rejections') {
          <div class="tontine-note">
            <span>
              Historique en lecture seule (pas de litige de synchronisation) : le commercial corrige sur son téléphone selon le message d'erreur et renvoie.
            </span>
          </div>
          @if (loading()) {
            <ely-empty-state title="Chargement du journal des rejets" [loading]="true" icon="hourglass_empty" />
          } @else if (rejections().content.length === 0) {
            <ely-empty-state title="Aucune synchronisation rejetée" icon="check_circle" />
          } @else {
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Commercial</th>
                    <th>Pièce</th>
                    <th>Référence mobile</th>
                    <th>Code HTTP</th>
                    <th>Message d'erreur</th>
                    <th>Suite</th>
                  </tr>
                </thead>
                <tbody>
                  @for (rej of rejections().content; track rej.id) {
                    <tr>
                      <td class="tontine-mono">{{ rej.rejectedAt }}</td>
                      <td class="tontine-mono">{{ rej.commercialUsername }}</td>
                      <td>{{ rej.itemType }}</td>
                      <td class="tontine-mono">{{ rej.mobileReference || '—' }}</td>
                      <td><ely-pill [tone]="rej.httpStatus >= 500 ? 'late' : 'warn'">{{ rej.httpStatus }}</ely-pill></td>
                      <td>{{ rej.errorMessage }}</td>
                      <td>
                        <ely-pill [tone]="rej.resolvedAt ? 'ok' : 'warn'">
                          {{ rej.resolvedAt ? 'Renvoyée' : 'Non renvoyée' }}
                        </ely-pill>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <ely-paginator
              [pageIndex]="rejections().page.number"
              [pageSize]="rejections().page.size"
              [totalElements]="rejections().page.totalElements"
              [totalPages]="rejections().page.totalPages"
              (pageChange)="onPageChange($event)"
            />
          }
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineInboxComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly activeTab = signal<'cancels' | 'memberships' | 'rejections'>('cancels');
  readonly page = signal(0);
  readonly size = signal(20);

  readonly cancels = signal<ElyPage<TontineCancelRequestRow>>(emptyElyPage());
  readonly memberships = signal<ElyPage<TontineMembershipRequestRow>>(emptyElyPage());
  readonly rejections = signal<ElyPage<TontineSyncRejectionRow>>(emptyElyPage());

  commercialByRequest: Record<number, string> = {};

  readonly tabOptions: readonly ElySegmentedOption<'cancels' | 'memberships' | 'rejections'>[] = [
    { value: 'cancels', label: "Demandes d'annulation" },
    { value: 'memberships', label: "Demandes d'adhésion" },
    { value: 'rejections', label: 'Synchronisations rejetées' },
  ];

  ngOnInit(): void {
    this.load();
  }

  onTabChange(tab: 'cancels' | 'memberships' | 'rejections'): void {
    this.activeTab.set(tab);
    this.page.set(0);
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    const tab = this.activeTab();
    if (tab === 'cancels') {
      this.api.cancelRequests(undefined, this.page(), this.size()).subscribe({
        next: (data) => {
          this.cancels.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, "Impossible de charger les demandes d'annulation."));
        },
      });
    } else if (tab === 'memberships') {
      this.api.membershipRequests(undefined, this.page(), this.size()).subscribe({
        next: (data) => {
          this.memberships.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, "Impossible de charger les demandes d'adhésion."));
        },
      });
    } else {
      this.api.syncRejections(false, this.page(), this.size()).subscribe({
        next: (data) => {
          this.rejections.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, 'Impossible de charger les rejets de synchronisation.'));
        },
      });
    }
  }

  decideCancel(id: number, approve: boolean): void {
    this.busy.set(true);
    this.api.decideCancelRequest(id, approve, approve ? 'Approuvée par administrateur' : 'Refusée par administrateur').subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess(approve ? 'Annulation approuvée.' : 'Demande refusée.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Décision refusée.'));
      },
    });
  }

  decideMembership(id: number, approve: boolean): void {
    const commercial = (this.commercialByRequest[id] || '').trim();
    if (approve && !commercial) {
      this.alerts.showWarning('Indiquez le commercial initiateur à attribuer avant de valider.');
      return;
    }
    this.busy.set(true);
    this.api
      .decideMembershipRequest(id, approve, commercial || undefined, approve ? 'Validée' : 'Refusée par back-office')
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.alerts.showSuccess(approve ? 'Adhésion validée et membre créé.' : 'Demande refusée.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alerts.showError(apiMessage(err, 'Décision refusée.'));
        },
      });
  }

  /** Le détail des articles ne s'affiche que pour un pack à variantes. */
  hasChoices(slots?: Array<{ customizable: boolean }>): boolean {
    return !!slots?.some((s) => s.customizable);
  }

  money(v: number): string {
    return fcfa(v);
  }

  membershipStatusLabel(status: string): string {
    if (status === 'PENDING') return 'En attente';
    if (status === 'APPROVED') return 'Acceptée';
    if (status === 'REJECTED') return 'Refusée';
    if (status === 'EXPIRED') return 'Expirée';
    return status;
  }

  feeStatusLabel(status: string): string {
    if (status === 'DUE') return 'À payer';
    if (status === 'DECLARED') return 'Déclaré';
    if (status === 'IN_PROGRESS') return 'Paiement en cours';
    if (status === 'COLLECTED') return 'Encaissé';
    if (status === 'REFUND_DUE') return 'À régulariser';
    if (status === 'REFUNDED') return 'Remboursé';
    if (status === 'MANUAL_SETTLED') return 'Action manuelle tracée';
    return status;
  }

  async settleFee(paymentId: number, refunded: boolean): Promise<void> {
    const note = await this.alerts.showPrompt({
      title: refunded ? 'Remboursement du droit d’entrée' : 'Action manuelle',
      message: 'Indiquez le motif. Le paiement reçu ne doit pas rester sans suite.',
      inputLabel: 'Motif',
      minLength: 3,
    });
    if (!note) {
      return;
    }
    this.busy.set(true);
    this.api.settleMembershipFee(paymentId, refunded, note).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess(refunded ? 'Remboursement tracé.' : 'Action manuelle tracée.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Régularisation refusée.'));
      },
    });
  }
}
