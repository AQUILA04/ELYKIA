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
  TontineOrderRow,
  TontineOrdersSummary,
  TontineV2Service,
  apiMessage,
  downloadBlob,
  fcfa,
} from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-orders',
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
        surtitle="Commandes & remises · Pipeline"
        title="Commandes tontine"
        subtitle="Pipeline explicite : En attente de validation → Validée → Prête → Remise au client."
        icon="shopping_bag"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/handovers">Remises</a>
          <button
            type="button"
            class="tontine-btn tontine-btn--primary"
            [disabled]="selectedIds().size === 0 || busy()"
            (click)="validateBatch()"
          >
            Valider la sélection ({{ selectedIds().size }})
          </button>
        </div>
      </ely-page-header>

      @if (summary(); as sum) {
        <section class="tontine-kpis" aria-label="Pipeline des commandes">
          <ely-kpi-card label="En attente validation" [value]="String(sum.awaitingValidation)" tone="warn" />
          <ely-kpi-card label="Validées" [value]="String(sum.validated)" tone="primary" />
          <ely-kpi-card label="Prêtes (magasin)" [value]="String(sum.ready)" tone="accent" />
          <ely-kpi-card label="Remises faites" [value]="String(sum.delivered)" [subtext]="'Total : ' + money(sum.totalAmount)" tone="ok" />
        </section>
      }

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <input class="tontine-input" [(ngModel)]="search" placeholder="Référence, client…" aria-label="Rechercher" />
          <input class="tontine-input" [(ngModel)]="commercial" placeholder="Commercial" aria-label="Commercial" />
          <select class="tontine-input" [(ngModel)]="status" (ngModelChange)="applyFilters()" aria-label="État">
            <option value="">Tous les états</option>
            <option value="ORDER_AWAITING">En attente de validation</option>
            <option value="VALIDATED">Validée</option>
            <option value="READY">Prête</option>
            <option value="DELIVERED">Remise</option>
          </select>
          <button type="button" class="tontine-btn" (click)="applyFilters()">Filtrer</button>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des commandes" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucune commande trouvée" icon="shopping_bag" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th></th>
                  <th>Référence</th>
                  <th>Membre</th>
                  <th>Commercial</th>
                  <th class="tontine-num">Montant</th>
                  <th class="tontine-num">Reliquat</th>
                  <th>Prévue le</th>
                  <th>État</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (o of pageData().content; track o.deliveryId) {
                  <tr>
                    <td>
                      <input
                        type="checkbox"
                        [disabled]="o.status !== 'ORDER_AWAITING' && o.status !== 'PENDING'"
                        [checked]="selectedIds().has(o.deliveryId)"
                        (change)="toggle(o.deliveryId)"
                        [attr.aria-label]="'Sélectionner commande ' + o.deliveryId"
                      />
                    </td>
                    <td class="tontine-mono">{{ o.reference || '#' + o.deliveryId }}</td>
                    <td>{{ o.clientName }}</td>
                    <td class="tontine-mono">{{ o.commercialUsername || '—' }}</td>
                    <td class="tontine-num">{{ money(o.totalAmount) }}</td>
                    <td class="tontine-num">{{ money(o.remainingBalance) }}</td>
                    <td class="tontine-mono">{{ o.plannedDeliveryDate || '—' }}</td>
                    <td><ely-pill [tone]="pillTone(o.status)">{{ labelStatus(o.status) }}</ely-pill></td>
                    <td>
                      <div class="tontine-actions">
                        @if (o.status === 'VALIDATED') {
                          <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="markReady(o.deliveryId)">
                            Marquer prête
                          </button>
                        }
                        <button type="button" class="tontine-btn tontine-btn--sm" (click)="downloadReceipt(o.deliveryId)">Reçu PDF</button>
                        @if (o.status !== 'DELIVERED') {
                          <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="changePlannedDate(o)">Changer la date prévue</button>
                          <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="cancelOrder(o.deliveryId)">Annuler la commande</button>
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
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineOrdersComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly String = String;
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly summary = signal<TontineOrdersSummary | null>(null);
  readonly selectedIds = signal<Set<number>>(new Set());
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineOrderRow>>(emptyElyPage());

  search = '';
  commercial = '';
  status = '';

  ngOnInit(): void {
    this.load();
  }

  applyFilters(): void {
    this.page.set(0);
    this.selectedIds.set(new Set());
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api
      .orders({
        search: this.search.trim() || undefined,
        commercial: this.commercial.trim() || undefined,
        status: this.status || undefined,
        page: this.page(),
        size: this.size(),
      })
      .subscribe({
        next: (data) => {
          this.pageData.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, 'Impossible de charger les commandes.'));
        },
      });
    this.api.ordersSummary(null, this.commercial.trim() || undefined).subscribe({
      next: (s) => this.summary.set(s),
    });
  }

  toggle(id: number): void {
    const next = new Set(this.selectedIds());
    if (next.has(id)) next.delete(id);
    else next.add(id);
    this.selectedIds.set(next);
  }

  validateBatch(): void {
    const ids = Array.from(this.selectedIds());
    if (ids.length === 0) return;
    this.busy.set(true);
    this.api.validateOrdersBatch(ids).subscribe({
      next: (res) => {
        this.busy.set(false);
        this.selectedIds.set(new Set());
        this.alerts.showSuccess(`${res.count} commande(s) validée(s).`);
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Validation par lot refusée.'));
      },
    });
  }

  markReady(deliveryId: number): void {
    this.busy.set(true);
    this.api.markOrderReady(deliveryId).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Commande marquée prête pour remise.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de marquer prête.'));
      },
    });
  }

  changePlannedDate(order: TontineOrderRow): void {
    const today = new Date().toISOString().slice(0, 10);
    void this.alerts.showPrompt({
      title: 'Date de livraison prévue',
      message: 'Indiquez le jour convenu avec le membre. La date ne peut pas être dans le passé.',
      inputLabel: 'Date prévue (AAAA-MM-JJ)',
      initialValue: order.plannedDeliveryDate && order.plannedDeliveryDate >= today ? order.plannedDeliveryDate : today,
      confirmButtonText: 'Enregistrer',
      cancelButtonText: 'Retour',
    }).then((value) => {
      if (!value) return;
      this.busy.set(true);
      this.api.changePlannedDate(order.deliveryId, value).subscribe({
        next: () => {
          this.busy.set(false);
          this.alerts.showSuccess('Date de livraison prévue mise à jour.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alerts.showError(apiMessage(err, 'La date prévue n’a pas pu être changée.'));
        },
      });
    });
  }

  cancelOrder(deliveryId: number): void {
    void this.alerts.showConfirmation(
      'Annuler la commande',
      'La commande sera annulée. Une nouvelle commande pourra ensuite être saisie.',
      'Annuler la commande',
      'Retour',
    ).then((ok) => {
      if (!ok) return;
      this.busy.set(true);
      this.api.cancelOrder(deliveryId).subscribe({
        next: () => {
          this.busy.set(false);
          this.alerts.showSuccess('Commande annulée.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alerts.showError(apiMessage(err, 'Annulation refusée.'));
        },
      });
    });
  }

  downloadReceipt(deliveryId: number): void {
    this.api.orderReceiptPdf(deliveryId).subscribe({
      next: (blob) => downloadBlob(blob, `recu-commande-${deliveryId}.pdf`),
      error: (err) => this.alerts.showError(apiMessage(err, 'Téléchargement du reçu impossible.')),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }

  labelStatus(s: string): string {
    if (s === 'ORDER_AWAITING' || s === 'PENDING') return 'En attente';
    if (s === 'VALIDATED') return 'Validée';
    if (s === 'READY') return 'Prête';
    if (s === 'DELIVERED') return 'Remise';
    return s;
  }

  pillTone(s: string): 'warn' | 'primary' | 'accent' | 'ok' | 'neutral' {
    if (s === 'ORDER_AWAITING' || s === 'PENDING') return 'warn';
    if (s === 'VALIDATED') return 'primary';
    if (s === 'READY') return 'accent';
    if (s === 'DELIVERED') return 'ok';
    return 'neutral';
  }
}
