import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { SaleOperationsService, TransferFilter, TransferRow, TransferSummary } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

/** Ventes en cours passées d'un commercial à un autre (relais de portefeuille). */
@Component({
  selector: 'app-sales-transfers',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent,
    ElyEmptyStateComponent, ElyPaginatorComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="PORTEFEUILLE" title="Transferts de ventes" subtitle="Ventes en cours passées d’un commercial à un autre." icon="swap_horiz" />
      <section class="sale-card">
        <div class="sale-form">
          <label>Ancien commercial <input class="sale-input" [(ngModel)]="filter.oldCollector" (change)="reload(0)" /></label>
          <label>Nouveau commercial <input class="sale-input" [(ngModel)]="filter.newCollector" (change)="reload(0)" /></label>
          <label>Du <input class="sale-input" type="date" [(ngModel)]="filter.fromDate" (change)="reload(0)" /></label>
          <label>Au <input class="sale-input" type="date" [(ngModel)]="filter.toDate" (change)="reload(0)" /></label>
        </div>
      </section>
      @if (summary(); as s) {
        <section class="sale-kpis">
          <ely-kpi-card label="Ventes transférées" [value]="'' + s.creditCount" tone="primary" />
          <ely-kpi-card label="Montant des ventes" [value]="(s.totalSalesAmount | number: '1.0-0') + ' F'" tone="ok" />
          <ely-kpi-card label="Reste au transfert" [value]="(s.totalRemainingAtTransfer | number: '1.0-0') + ' F'" tone="late" />
        </section>
      }
      <ely-data-table title="Transferts" [subtitle]="page().page.totalElements + ' transfert(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="swap_horiz" title="Aucun transfert" subtitle="Changez les filtres." />
        } @else {
          <table class="ely-table">
            <thead><tr><th>Date</th><th>Vente</th><th>Client</th><th>De</th><th>Vers</th><th class="sale-num">Montant</th><th class="sale-num">Reste actuel</th></tr></thead>
            <tbody>
              @for (row of page().content; track row.historyId) {
                <tr>
                  <td>{{ row.changeDate | date: 'dd/MM/yyyy' }}</td>
                  <td><a [routerLink]="['/sales', row.creditId]">{{ row.creditReference }}</a></td>
                  <td>{{ row.clientName }}</td>
                  <td>{{ row.oldCollector }}</td>
                  <td>{{ row.newCollector }}</td>
                  <td class="sale-num">{{ row.totalAmount | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.currentAmountRemaining | number: '1.0-0' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="page().page.number" [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements" [totalPages]="page().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesTransfersComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  filter: TransferFilter = {};
  readonly loading = signal(true);
  readonly page = signal<ElyPage<TransferRow>>(emptyElyPage(25));
  readonly summary = signal<TransferSummary | null>(null);

  ngOnInit(): void {
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  reload(page: number, size = this.page().page.size || 25): void {
    this.loading.set(true);
    this.ops.transferSummary(this.filter).subscribe({ next: (value) => this.summary.set(value), error: () => this.summary.set(null) });
    this.ops.transfers(this.filter, page, size).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
