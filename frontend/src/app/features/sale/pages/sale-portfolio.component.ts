import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { SaleAging, SaleLateItem, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

const BUCKET_LABELS: Record<string, string> = {
  CURRENT: 'À jour',
  DAYS_1_7: '1 à 7 jours',
  DAYS_8_30: '8 à 30 jours',
  DAYS_31_90: '31 à 90 jours',
  DAYS_OVER_90: 'Plus de 90 jours',
};

@Component({
  selector: 'app-sales-portfolio',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="Portefeuille"
        subtitle="Balance âgée des ventes encore dues, et part en retard de plus de 30 jours."
        icon="account_balance"
      />

      <section class="sale-kpis">
        @for (bucket of aging()?.buckets || []; track bucket.bucket) {
          <ely-kpi-card
            [label]="label(bucket.bucket)"
            [value]="(bucket.outstanding | number: '1.0-0') + ' F'"
            [subtext]="bucket.count + ' vente(s)'"
          />
        }
        <ely-kpi-card
          label="PAR30"
          [value]="((aging()?.par30 || 0) * 100 | number: '1.0-1') + ' %'"
          subtext="Retard de plus de 30 jours"
          tone="late"
        />
        <ely-kpi-card label="Promesses ouvertes" [value]="'' + (aging()?.openPromises || 0)" />
      </section>

      <ely-data-table title="Retards" subtitle="Ventes dont la fin prévue est dépassée.">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement des retards…" [loading]="true" />
        } @else if (late().length === 0) {
          <ely-empty-state icon="task_alt" title="Aucun retard" subtitle="Toutes les ventes en cours sont dans les délais." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Commercial</th>
                <th class="sale-num">Jours</th>
                <th class="sale-num">Reste dû</th>
              </tr>
            </thead>
            <tbody>
              @for (row of late(); track row.id) {
                <tr>
                  <td><a [routerLink]="['/sales', row.id]">{{ row.reference || row.id }}</a></td>
                  <td>{{ row.commercial || '—' }}</td>
                  <td class="sale-num">{{ row.daysLate }}</td>
                  <td class="sale-num">{{ row.remaining | number: '1.0-0' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesPortfolioComponent implements OnInit {
  private readonly sales = inject(SalesService);
  readonly loading = signal(true);
  readonly aging = signal<SaleAging | null>(null);
  readonly late = signal<SaleLateItem[]>([]);

  ngOnInit(): void {
    this.sales.aging().subscribe({
      next: (view) => this.aging.set(view),
      error: () => this.aging.set(null),
    });
    this.sales.lateSales(0, 20).subscribe({
      next: (page) => {
        this.late.set(page.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  label(bucket: string): string {
    return BUCKET_LABELS[bucket] || bucket;
  }
}
