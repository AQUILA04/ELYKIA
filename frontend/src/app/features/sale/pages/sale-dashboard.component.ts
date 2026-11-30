import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { SaleDashboard, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

@Component({
  selector: 'app-sales-dashboard',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="Vue d'ensemble"
        subtitle="Ventes du mois en cours, par type, et livraisons magasin encore ouvertes."
        icon="receipt_long"
      >
        <div elyHeaderActions class="sale-actions">
          <a class="sale-btn" routerLink="/sales/list">Registre</a>
          <a class="sale-btn sale-btn--primary" routerLink="/sales/pos">Point de vente</a>
        </div>
      </ely-page-header>

      @if (loading()) {
        <p class="sale-muted">Chargement…</p>
      } @else if (data(); as dash) {
        <section class="sale-kpis">
          <ely-kpi-card label="À livrer au magasin" [value]="'' + dash.awaitingDelivery" tone="warn" />
          @for (bucket of dash.byType; track bucket.type) {
            <ely-kpi-card
              [label]="label(bucket.type)"
              [value]="(bucket.amount | number: '1.0-0') + ' F'"
              [subtext]="bucket.count + ' vente(s)'"
              tone="primary"
            />
          }
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesDashboardComponent implements OnInit {
  private readonly sales = inject(SalesService);
  readonly loading = signal(true);
  readonly data = signal<SaleDashboard | null>(null);

  ngOnInit(): void {
    this.sales.dashboard().subscribe({
      next: (dash) => {
        this.data.set(dash);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  label(type: string): string {
    switch (type) {
      case 'CASH':
        return 'Comptant';
      case 'CREDIT':
        return 'Crédit';
      case 'TONTINE':
        return 'Tontine';
      default:
        return type;
    }
  }
}
