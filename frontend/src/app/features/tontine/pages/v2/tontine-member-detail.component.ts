import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineCollectionRow,
  TontineMemberRow,
  TontineV2Service,
  apiMessage,
  downloadBlob,
  fcfa,
} from '../../tontine-v2.service';

import { TontineMemberPacksPanelComponent } from './tontine-member-packs-panel.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-member-detail',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyEmptyStateComponent,
    ElyPillComponent,
    ElySegmentedComponent,
    TontineMemberPacksPanelComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Sessions & membres · Fiche membre"
        [title]="member() ? member()!.clientName + ' · #' + member()!.id : 'Fiche membre'"
        [subtitle]="member() ? (member()!.sessionName + ' · Commercial ' + (member()!.commercialUsername || '—')) : 'Chargement…'"
        icon="person"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/members">Retour à la liste</a>
          <a class="tontine-btn tontine-btn--primary" routerLink="/tontine/collections/new" [queryParams]="{ memberId: memberId() }">
            Saisir une collecte
          </a>
        </div>
      </ely-page-header>

      @if (loading()) {
        <ely-empty-state title="Chargement du dossier membre" [loading]="true" icon="hourglass_empty" />
      } @else if (member(); as m) {
        <section class="tontine-kpis" aria-label="Soldes du membre">
          <ely-kpi-card label="Cotisé brut" [value]="money(m.totalContribution)" [subtext]="'Mise : ' + money(m.dailyStake)" tone="primary" />
          <ely-kpi-card label="Part société" [value]="money(m.societyShare)" [subtext]="'Règle V3 · ' + m.societyShareStatus" tone="accent" />
          <ely-kpi-card label="Solde disponible" [value]="money(m.availableContribution)" subtext="Base plafond de commande" tone="ok" />
          <ely-kpi-card label="État" [value]="m.deliveryStatus || '—'" [subtext]="m.carnetVerified ? 'Carnet vérifié' : 'Carnet à contrôler'" [tone]="m.dormant ? 'late' : 'primary'" />
        </section>

        <section class="tontine-card">
          <div class="tontine-toolbar">
            <ely-segmented [options]="tabOptions" [value]="activeTab()" ariaLabel="Onglets membre" (valueChange)="activeTab.set($event)" />
          </div>

          @if (activeTab() === 'packs') {
            <app-tontine-member-packs-panel [memberId]="memberId()" [sessionId]="m.sessionId" />
          }

          @if (activeTab() === 'collections') {
            @if (collections().length === 0) {
              <ely-empty-state title="Aucune collecte enregistrée" icon="savings" />
            } @else {
              <div class="tontine-table-wrap">
                <table class="tontine-table">
                  <thead>
                    <tr>
                      <th>Référence</th>
                      <th>Jour de cotisation</th>
                      <th>Jour d'encaissement</th>
                      <th>Commercial</th>
                      <th class="tontine-num">Montant</th>
                      <th>Nature</th>
                      <th>État</th>
                      <th>Reçu</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (c of collections(); track c.id) {
                      <tr>
                        <td class="tontine-mono">{{ c.reference || '#' + c.id }}</td>
                        <td class="tontine-mono">{{ c.cotisationDate || '—' }}</td>
                        <td class="tontine-mono">{{ c.receivedOn || '—' }}</td>
                        <td class="tontine-mono">{{ c.commercialUsername || '—' }}</td>
                        <td class="tontine-num">{{ money(c.amount) }}</td>
                        <td>
                          @if (c.balanceTopUp) {
                            <ely-pill tone="accent">Complément</ely-pill>
                          } @else if (c.catchup) {
                            <ely-pill tone="info">Rattrapage</ely-pill>
                          } @else {
                            <ely-pill tone="primary">Cotisation</ely-pill>
                          }
                        </td>
                        <td><ely-pill [tone]="c.state === 'ENABLED' ? 'ok' : 'late'">{{ c.state === 'ENABLED' ? 'Valide' : 'Annulée' }}</ely-pill></td>
                        <td>
                          <button type="button" class="tontine-btn tontine-btn--sm" (click)="downloadReceipt(c.id)">Reçu PDF</button>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          }

          @if (activeTab() === 'societyShare') {
            <dl class="tontine-kv">
              <div class="tontine-kv__row"><dt>Règle en vigueur</dt><dd>V3 (seule règle active)</dd></div>
              <div class="tontine-kv__row"><dt>Part société retenue</dt><dd>{{ money(m.societyShare) }}</dd></div>
              <div class="tontine-kv__row"><dt>Statut</dt><dd>{{ m.societyShareStatus | statusFr }}</dd></div>
            </dl>
            <div class="tontine-actions">
              <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="busy()" (click)="validateShare()">
                Valider la part société V3
              </button>
            </div>
          }

          @if (activeTab() === 'settlement') {
            <div class="tontine-note">
              <span>
                Le solde sans livraison retient la part société V3 acquise et crédite intégralement le solde disponible
                ({{ money(m.availableContribution) }}) au compte client avec pièce de trésorerie.
              </span>
            </div>
            <label class="tontine-field">
              <span>Motif obligatoire du solde sans livraison</span>
              <input class="tontine-input" [(ngModel)]="settleReason" placeholder="Ex. Déménagement, renonciation à la marchandise…" />
            </label>
            <div class="tontine-actions">
              <button
                type="button"
                class="tontine-btn tontine-btn--danger"
                [disabled]="busy() || m.deliveryStatus === 'DELIVERED' || m.deliveryStatus === 'SETTLED_NO_DELIVERY'"
                (click)="settleWithoutDelivery()"
              >
                Solder sans livraison
              </button>
            </div>
          }
        </section>
      }
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineMemberDetailComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly alerts = inject(AlertService);

  readonly memberId = signal<number>(0);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly member = signal<TontineMemberRow | null>(null);
  readonly collections = signal<TontineCollectionRow[]>([]);
  readonly activeTab = signal<'collections' | 'packs' | 'societyShare' | 'settlement'>('collections');

  settleReason = '';

  readonly tabOptions: readonly ElySegmentedOption<'collections' | 'packs' | 'societyShare' | 'settlement'>[] = [
    { value: 'collections', label: 'Cotisations' },
    { value: 'packs', label: 'Packs' },
    { value: 'societyShare', label: 'Part société' },
    { value: 'settlement', label: 'Solde sans livraison' },
  ];

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.memberId.set(id);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.members({ page: 0, size: 500 }).subscribe({
      next: (page) => {
        const found = page.content.find((m) => m.id === this.memberId()) || null;
        this.member.set(found);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger la fiche membre.'));
      },
    });
    this.api.collections({ memberId: this.memberId(), includeCancelled: true, page: 0, size: 100 }).subscribe({
      next: (page) => this.collections.set(page.content),
    });
  }

  downloadReceipt(collectionId: number): void {
    this.api.collectionReceiptPdf(collectionId).subscribe({
      next: (blob) => downloadBlob(blob, `recu-cotisation-${collectionId}.pdf`),
      error: (err) => this.alerts.showError(apiMessage(err, 'Téléchargement du reçu impossible.')),
    });
  }

  validateShare(): void {
    this.busy.set(true);
    this.api.validateSocietyShare(this.memberId()).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Part société V3 validée.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Validation refusée.'));
      },
    });
  }

  settleWithoutDelivery(): void {
    if (!this.settleReason.trim()) {
      this.alerts.showWarning('Indiquez un motif pour solder ce membre sans livraison.');
      return;
    }
    this.busy.set(true);
    this.api.settleMemberWithoutDelivery(this.memberId(), this.settleReason.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.settleReason = '';
        this.alerts.showSuccess('Membre soldé sans livraison : solde net crédité au compte client.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Solde sans livraison refusé.'));
      },
    });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
