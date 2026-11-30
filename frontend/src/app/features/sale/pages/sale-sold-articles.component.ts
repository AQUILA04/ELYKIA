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
import { AlertService } from '@shared/service/alert.service';
import { SaleOperationsService, SoldArticlesResult } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

function iso(date: Date): string {
  return date.toISOString().slice(0, 10);
}

/** Quantités et montants vendus par article et par commercial. */
@Component({
  selector: 'app-sales-sold-articles',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent,
    ElyEmptyStateComponent, ElyPaginatorComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="VENTES" title="Articles vendus" subtitle="Quantités et montants vendus par article et par commercial." icon="shopping_bag">
        <button elyHeaderActions type="button" class="sale-btn" (click)="exportPdf()">Exporter en PDF</button>
      </ely-page-header>
      <section class="sale-card">
        <div class="sale-form">
          <label>Du <input class="sale-input" type="date" [(ngModel)]="startDate" (change)="reload(0)" /></label>
          <label>Au <input class="sale-input" type="date" [(ngModel)]="endDate" (change)="reload(0)" /></label>
          <label>Commercial <input class="sale-input" [(ngModel)]="commercial" (change)="reload(0)" /></label>
        </div>
      </section>
      <section class="sale-kpis">
        <ely-kpi-card label="Montant vendu" [value]="(result().totalAmount | number: '1.0-0') + ' F'" tone="ok" />
      </section>
      <ely-data-table title="Articles" [subtitle]="result().page.totalElements + ' ligne(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (result().content.length === 0) {
          <ely-empty-state icon="shopping_bag" title="Aucun article vendu" subtitle="Changez la période ou le commercial." />
        } @else {
          <table class="ely-table">
            <thead><tr><th>Article</th><th>Commercial</th><th class="sale-num">Quantité</th><th class="sale-num">Prix moyen</th><th class="sale-num">Montant</th></tr></thead>
            <tbody>
              @for (row of result().content; track row.articleId + row.commercial) {
                <tr>
                  <td>{{ row.articleName }}</td>
                  <td>{{ row.commercial }}</td>
                  <td class="sale-num">{{ row.totalQuantity }}</td>
                  <td class="sale-num">{{ row.unitPrice | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.totalAmount | number: '1.0-0' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="result().page.number" [pageSize]="result().page.size"
          [totalElements]="result().page.totalElements" [totalPages]="result().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesSoldArticlesComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  private readonly alerts = inject(AlertService);
  startDate = iso(new Date(new Date().getFullYear(), new Date().getMonth(), 1));
  endDate = iso(new Date());
  commercial = '';
  readonly loading = signal(true);
  readonly result = signal<SoldArticlesResult>({
    content: [], page: { size: 20, number: 0, totalElements: 0, totalPages: 0 }, totalAmount: 0,
  });

  ngOnInit(): void {
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  reload(page: number, size = this.result().page.size || 20): void {
    this.loading.set(true);
    this.ops.soldArticles(this.filter(), page, size).subscribe({
      next: (result) => {
        this.result.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  exportPdf(): void {
    this.ops.soldArticlesPdf(this.filter()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `articles-vendus-${this.startDate}-${this.endDate}.pdf`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.alerts.showError('L’export n’a pas pu être généré.'),
    });
  }

  private filter(): { startDate?: string; endDate?: string; commercial?: string } {
    return {
      startDate: this.startDate || undefined,
      endDate: this.endDate || undefined,
      commercial: this.commercial.trim() || undefined,
    };
  }
}
