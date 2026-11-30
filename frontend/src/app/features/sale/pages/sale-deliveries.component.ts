import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { PosDelivery, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

/** Remises magasin des ventes caisse payées : sortie FIFO de l'agence et vente soldée. */
@Component({
  selector: 'app-sales-deliveries',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent, ElyPaginatorComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="CAISSE"
        title="Remises magasin"
        subtitle="Ventes payées à la caisse, à remettre au client. La remise sort le stock du magasin et solde la vente."
        icon="local_shipping"
      />

      <ely-data-table title="Ventes payées non remises" [subtitle]="page().page.totalElements + ' vente(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="task_alt" title="Rien à remettre" subtitle="Les ventes payées à la caisse apparaîtront ici." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Ticket</th>
                <th>Date</th>
                <th>Client</th>
                <th>Articles</th>
                <th class="sale-num">Montant</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.saleId) {
                <tr>
                  <td>{{ row.reference }}<br /><span class="sale-code">{{ row.authenticityCode }}</span></td>
                  <td>{{ row.saleDate }}</td>
                  <td>{{ row.customerName }}</td>
                  <td>{{ row.lines.join(', ') }}</td>
                  <td class="sale-num">{{ row.amount | number: '1.0-0' }}</td>
                  <td>
                    <button type="button" class="sale-btn sale-btn--primary" [disabled]="busy() === row.saleId" (click)="deliver(row)">
                      {{ busy() === row.saleId ? 'Remise…' : 'Remettre' }}
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator
          elyTableFooter
          [pageIndex]="page().page.number"
          [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements"
          [totalPages]="page().page.totalPages"
          (pageChange)="onPage($event)"
        />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesDeliveriesComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  readonly loading = signal(true);
  readonly busy = signal<number | null>(null);
  readonly page = signal<ElyPage<PosDelivery>>(emptyElyPage());

  ngOnInit(): void {
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  deliver(row: PosDelivery): void {
    this.busy.set(row.saleId);
    this.sales.deliver(row.saleId).subscribe({
      next: () => {
        this.busy.set(null);
        this.alerts.showSuccess(`Vente ${row.reference} remise au client.`);
        this.reload(this.page().page.number);
      },
      error: (err) => {
        this.busy.set(null);
        this.alerts.showError(err?.error?.message || 'La remise n’a pas pu être enregistrée.');
      },
    });
  }

  private reload(page: number, size = this.page().page.size || 20): void {
    this.loading.set(true);
    this.sales.pendingDeliveries(page, size).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
