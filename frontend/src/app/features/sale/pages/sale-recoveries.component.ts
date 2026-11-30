import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { RecoveryRow, RecoverySummary, SaleOperationsService } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

function iso(date: Date): string {
  return date.toISOString().slice(0, 10);
}

/** Mises encaissées sur la période, par commercial. */
@Component({
  selector: 'app-sales-recoveries',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent,
    ElyEmptyStateComponent, ElyPaginatorComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="RECOUVREMENT" title="Recouvrements" subtitle="Mises encaissées sur la période." icon="payments" />
      <section class="sale-card">
        <div class="sale-form">
          <label>Du <input class="sale-input" type="date" [(ngModel)]="from" (change)="reload(0)" /></label>
          <label>Au <input class="sale-input" type="date" [(ngModel)]="to" (change)="reload(0)" /></label>
          <label>Commercial <input class="sale-input" [(ngModel)]="collector" (change)="reload(0)" /></label>
        </div>
      </section>
      <section class="sale-kpis">
        <ely-kpi-card label="Mises" [value]="'' + (summary()?.totalMises ?? 0)" tone="primary" />
        <ely-kpi-card label="Montant" [value]="((summary()?.totalMontant ?? 0) | number: '1.0-0') + ' F'" tone="ok" />
      </section>
      <ely-data-table title="Mises encaissées" [subtitle]="page().page.totalElements + ' mise(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="payments" title="Aucun recouvrement" subtitle="Changez la période ou le commercial." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Date</th><th>Vente</th><th>Client</th><th>Commercial</th><th class="sale-num">Montant</th><th class="sale-num">Reste</th></tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>{{ row.creationDate | date: 'dd/MM/yyyy HH:mm' }}</td>
                  <td>{{ row.creditReference }}</td>
                  <td>{{ row.clientName }}</td>
                  <td>{{ row.commercial }}</td>
                  <td class="sale-num">{{ row.amount | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.totalAmountRemaining | number: '1.0-0' }}</td>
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
export class SalesRecoveriesComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  from = iso(new Date());
  to = iso(new Date());
  collector = '';
  readonly loading = signal(true);
  readonly page = signal<ElyPage<RecoveryRow>>(emptyElyPage());
  readonly summary = signal<RecoverySummary | null>(null);

  ngOnInit(): void {
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  reload(page: number, size = this.page().page.size || 20): void {
    const collector = this.collector.trim() || undefined;
    this.loading.set(true);
    this.ops.recoverySummary(this.from, this.to, collector).subscribe({ next: (value) => this.summary.set(value) });
    this.ops.recoveries(this.from, this.to, page, size, collector).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
