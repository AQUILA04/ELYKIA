import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineCollectionReceiptVerification,
  TontineCollectionRow,
  TontineCollectionsSummary,
  TontineV2Service,
  apiMessage,
  downloadBlob,
  fcfa,
} from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-collections',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Cotisations · Deux dates (cotisation & encaissement)"
        title="Registre des collectes"
        subtitle="Le jour d'encaissement alimente le registre « à verser » Finance ; le jour de cotisation est le jour d'épargne soldé."
        icon="savings"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/inbox">Demandes d'annulation</a>
          <a class="tontine-btn tontine-btn--primary" routerLink="/tontine/collections/new">Saisir une collecte</a>
        </div>
      </ely-page-header>

      @if (summary(); as sum) {
        <section class="tontine-kpis" aria-label="Synthèse des collectes">
          <ely-kpi-card label="Collectes valides" [value]="money(sum.totalAmount)" [subtext]="sum.count + ' collecte(s)'" tone="primary" />
          <ely-kpi-card label="Rattrapages" [value]="String(sum.catchupCount)" [subtext]="money(sum.catchupAmount)" tone="accent" />
          <ely-kpi-card label="Part société sur sélection" [value]="money(sum.totalSocietyShare)" subtext="Politique V3" tone="ok" />
        </section>
      }

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <input class="tontine-input" [(ngModel)]="commercial" placeholder="Commercial (ex. COM003)" aria-label="Commercial" />
          <input class="tontine-input tontine-mono" type="date" [(ngModel)]="dateFrom" aria-label="Du" />
          <input class="tontine-input tontine-mono" type="date" [(ngModel)]="dateTo" aria-label="Au" />
          <label class="tontine-actions">
            <input type="checkbox" [(ngModel)]="catchupOnly" (ngModelChange)="applyFilters()" />
            <span class="tontine-muted">Rattrapages</span>
          </label>
          <label class="tontine-actions">
            <input type="checkbox" [(ngModel)]="includeCancelled" (ngModelChange)="applyFilters()" />
            <span class="tontine-muted">Inclure annulées</span>
          </label>
          <button type="button" class="tontine-btn" (click)="applyFilters()">Filtrer</button>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des collectes" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucune collecte trouvée" icon="savings" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th>Référence</th>
                  <th>Jour d'encaissement</th>
                  <th>Jour de cotisation</th>
                  <th>Membre</th>
                  <th>Commercial</th>
                  <th class="tontine-num">Montant</th>
                  <th>Nature</th>
                  <th>État</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (c of pageData().content; track c.id) {
                  <tr>
                    <td class="tontine-mono">{{ c.reference || '#' + c.id }}</td>
                    <td class="tontine-mono">{{ c.receivedOn || '—' }}</td>
                    <td class="tontine-mono">{{ c.cotisationDate || '—' }}</td>
                    <td>
                      @if (c.memberId) {
                        <a class="tontine-link" [routerLink]="['/tontine/members', c.memberId]">{{ c.clientName }}</a>
                      } @else {
                        {{ c.clientName }}
                      }
                    </td>
                    <td class="tontine-mono">{{ c.commercialUsername || '—' }}</td>
                    <td class="tontine-num">{{ money(c.amount) }}</td>
                    <td>
                      @if (c.catchup) {
                        <ely-pill tone="info">Rattrapage</ely-pill>
                      } @else {
                        <ely-pill tone="primary">Cotisation</ely-pill>
                      }
                    </td>
                    <td>
                      <ely-pill [tone]="c.state === 'ENABLED' ? 'ok' : 'late'">{{ c.state === 'ENABLED' ? 'Valide' : 'Annulée' }}</ely-pill>
                    </td>
                    <td>
                      <div class="tontine-actions">
                        <button type="button" class="tontine-btn tontine-btn--sm" (click)="downloadReceipt(c.id)">Reçu PDF</button>
                        @if (c.state === 'ENABLED') {
                          <button type="button" class="tontine-btn tontine-btn--sm" (click)="selectedForCancel.set(c)">Annulation</button>
                        }
                      </div>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <ely-paginator
            [pageIndex]="pageData().page.number"
            [pageSize]="pageData().page.size"
            [totalElements]="pageData().page.totalElements"
            [totalPages]="pageData().page.totalPages"
            (pageChange)="onPageChange($event)"
          />
        }
      </section>

      <section class="tontine-split">
        @if (selectedForCancel(); as sel) {
          <div class="tontine-card">
            <div class="tontine-sec-head">
              <h2>Demander l'annulation · {{ sel.reference || '#' + sel.id }}</h2>
              <button type="button" class="tontine-btn tontine-btn--sm" (click)="selectedForCancel.set(null)">Fermer</button>
            </div>
            <p class="tontine-muted">
              Membre : {{ sel.clientName }} · Montant : {{ money(sel.amount) }} · Seul l'administrateur décide l'approbation.
            </p>
            <label class="tontine-field">
              <span>Motif obligatoire</span>
              <input class="tontine-input" [(ngModel)]="cancelReason" placeholder="Ex. Double saisie, erreur de membre…" />
            </label>
            <div class="tontine-actions">
              <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="busy()" (click)="submitCancelRequest(sel.id)">
                Envoyer la demande à l'administrateur
              </button>
            </div>
          </div>
        }

        <div class="tontine-card">
          <h2>Vérifier un reçu de cotisation</h2>
          <div class="tontine-toolbar">
            <input class="tontine-input tontine-mono" [(ngModel)]="verifyCode" placeholder="ELY-XXXX-XXXX" aria-label="Code d'authenticité" />
            <button type="button" class="tontine-btn" (click)="verifyReceipt()">Vérifier</button>
          </div>
          @if (verification(); as v) {
            <div class="tontine-note">
              <ely-pill [tone]="v.found ? 'ok' : 'late'">{{ v.found ? 'Authentique' : 'Invalide' }}</ely-pill>
              <span>{{ v.message }} @if (v.found && v.amount) { · {{ v.clientName }} · {{ v.amount }} F }</span>
            </div>
          }
        </div>
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineCollectionsComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly String = String;
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly summary = signal<TontineCollectionsSummary | null>(null);
  readonly selectedForCancel = signal<TontineCollectionRow | null>(null);
  readonly verification = signal<TontineCollectionReceiptVerification | null>(null);
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineCollectionRow>>(emptyElyPage());

  commercial = '';
  dateFrom = '';
  dateTo = '';
  catchupOnly = false;
  includeCancelled = false;
  cancelReason = '';
  verifyCode = '';

  ngOnInit(): void {
    this.load();
  }

  applyFilters(): void {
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
    const params = {
      commercial: this.commercial.trim() || undefined,
      dateFrom: this.dateFrom || undefined,
      dateTo: this.dateTo || undefined,
      catchupOnly: this.catchupOnly,
      includeCancelled: this.includeCancelled,
    };
    this.api.collections({ ...params, page: this.page(), size: this.size() }).subscribe({
      next: (data) => {
        this.pageData.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger les collectes.'));
      },
    });
    this.api.collectionsSummary(params).subscribe({
      next: (s) => this.summary.set(s),
    });
  }

  downloadReceipt(collectionId: number): void {
    this.api.collectionReceiptPdf(collectionId).subscribe({
      next: (blob) => downloadBlob(blob, `recu-cotisation-${collectionId}.pdf`),
      error: (err) => this.alerts.showError(apiMessage(err, 'Téléchargement du reçu impossible.')),
    });
  }

  submitCancelRequest(collectionId: number): void {
    if (!this.cancelReason.trim()) {
      this.alerts.showWarning("Indiquez le motif de la demande d'annulation.");
      return;
    }
    this.busy.set(true);
    this.api.requestCollectionCancel(collectionId, this.cancelReason.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.cancelReason = '';
        this.selectedForCancel.set(null);
        this.alerts.showSuccess("Demande d'annulation transmise à l'administrateur.");
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, "Impossible d'enregistrer la demande d'annulation."));
      },
    });
  }

  verifyReceipt(): void {
    if (!this.verifyCode.trim()) return;
    this.api.verifyCollectionReceipt(this.verifyCode.trim()).subscribe({
      next: (v) => this.verification.set(v),
      error: (err) => this.alerts.showError(apiMessage(err, 'Vérification impossible.')),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
