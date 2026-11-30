import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElySegmentedComponent, ElySegmentedOption } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { SaleRequest, SaleSyncFailure, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

type InboxTab = 'DISCOUNT' | 'CANCELLATION' | 'RETURN' | 'FAILURE';

@Component({
  selector: 'app-sales-inbox',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, RouterLink, ElyPageHeaderComponent, ElySegmentedComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="À traiter"
        subtitle="Remises, annulations, retours et ventes refusées à la synchronisation."
        icon="inbox"
      />

      <ely-segmented ariaLabel="File à traiter" [options]="tabs" [value]="tab()" (valueChange)="onTab($event)" />

      @if (loading()) {
        <ely-empty-state icon="hourglass_empty" title="Chargement de la file…" [loading]="true" />
      } @else if (tab() === 'FAILURE') {
        @if (failures().length === 0) {
          <ely-empty-state icon="inbox" title="Aucun échec de synchronisation" subtitle="Les ventes refusées au téléphone apparaîtront ici." />
        } @else {
          @for (item of failures(); track item.id) {
            <article class="sale-card">
              <div class="sale-row">
                <strong>{{ item.saleReference || 'Référence non indiquée' }}</strong>
                <span class="sale-muted">{{ item.commercial || 'Commercial non indiqué' }}</span>
              </div>
              <p>{{ item.message }}</p>
              <p class="sale-muted">{{ item.occurredAt | date: 'dd/MM/yyyy HH:mm' }}</p>
            </article>
          }
        }
      } @else if (requests().length === 0) {
        <ely-empty-state icon="inbox" title="Rien en attente" subtitle="Les nouvelles demandes s'afficheront dans cet onglet." />
      } @else {
        @for (item of requests(); track item.id) {
          <article class="sale-card">
            <div class="sale-row">
              <a [routerLink]="['/sales', item.saleId]"><strong>{{ item.reference || ('Vente ' + item.saleId) }}</strong></a>
              <span class="sale-muted">{{ item.requestedBy }}</span>
            </div>
            <p>
              {{ item.reason }}
              @if (item.amount) {
                · {{ item.amount | number: '1.0-0' }} F
              }
              @if (item.refundMode === 'CASH_REFUND') {
                · Remboursement caisse
              }
              @if (item.refundMode === 'CREDIT_NOTE') {
                · Avoir sur le reste dû
              }
            </p>
            <label class="sale-field">Note
              <input class="sale-input" [value]="note()" (input)="note.set($any($event.target).value)" />
            </label>
            <div class="sale-actions">
              <button type="button" class="sale-btn sale-btn--primary" (click)="decide(item, 'APPROVED')">Approuver</button>
              <button type="button" class="sale-btn" (click)="decide(item, 'REJECTED')">Refuser</button>
            </div>
          </article>
        }
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesInboxComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  readonly tabs: ElySegmentedOption<InboxTab>[] = [
    { value: 'DISCOUNT', label: 'Remises' },
    { value: 'CANCELLATION', label: 'Annulations' },
    { value: 'RETURN', label: 'Retours' },
    { value: 'FAILURE', label: 'Échecs' },
  ];
  readonly tab = signal<InboxTab>('DISCOUNT');
  readonly loading = signal(true);
  readonly requests = signal<SaleRequest[]>([]);
  readonly failures = signal<SaleSyncFailure[]>([]);
  readonly note = signal('');

  ngOnInit(): void {
    this.load();
  }

  onTab(value: string): void {
    this.tab.set(value as InboxTab);
    this.note.set('');
    this.load();
  }

  decide(item: SaleRequest, decision: string): void {
    const call = this.tab() === 'DISCOUNT'
      ? this.sales.decideDiscount(item.saleId, item.id, decision, this.note())
      : this.tab() === 'CANCELLATION'
        ? this.sales.decideCancellation(item.saleId, item.id, decision, this.note())
        : this.sales.decideReturn(item.saleId, item.id, decision, this.note());
    call.subscribe({
      next: () => {
        this.alerts.showSuccess(decision === 'APPROVED' ? 'Demande approuvée.' : 'Demande refusée.');
        this.note.set('');
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La décision n’a pas pu être enregistrée.'),
    });
  }

  private load(): void {
    this.loading.set(true);
    if (this.tab() === 'FAILURE') {
      this.sales.syncFailures().subscribe({
        next: (rows) => {
          this.failures.set(rows);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
      return;
    }
    const source = this.tab() === 'DISCOUNT'
      ? this.sales.discountRequests()
      : this.tab() === 'CANCELLATION'
        ? this.sales.cancelRequests()
        : this.sales.customerReturns();
    source.subscribe({
      next: (rows) => {
        this.requests.set(rows);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
