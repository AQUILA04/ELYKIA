import { CommonModule, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineNeedArticleRow, TontinePackV2Service } from '../../services/tontine-pack-v2.service';

/**
 * Prévision des besoins en articles pour les packs (`/tontine/packs/needs`) — Lot 3.3, RG-31.
 */
@Component({
  selector: 'app-tontine-packs-needs',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, DecimalPipe, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-needs">
      <ely-page-header
        surtitle="TONTINE · PACKS"
        title="Prévision des besoins par article"
        subtitle="Compare les quantités engagées sur les packs au stock magasin disponible pour anticiper les achats."
        icon="fact_check"
      >
        <div header-actions class="tp-actions">
          <a class="tp-btn" routerLink="/tontine/packs">Catalogue packs</a>
          <button type="button" class="tp-btn tp-btn--primary" (click)="refresh()" [disabled]="loading()">
            {{ loading() ? 'Calcul…' : 'Recalculer' }}
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-kpis">
        <ely-kpi-card label="Articles engagés" [value]="'' + rows().length" icon="category" />
        <ely-kpi-card label="Besoin probable total" [value]="'' + sum('probableQty')" icon="inventory" />
        <ely-kpi-card label="Total à acheter" [value]="'' + sum('toBuyQty')" icon="shopping_cart" />
      </section>

      <section class="tontine-card">
        <ely-data-table>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th>
                <th>Besoin max</th>
                <th>Besoin probable</th>
                <th>Stock magasin dispo</th>
                <th>À acheter</th>
              </tr>
            </thead>
            <tbody>
              @for (r of rows(); track r.articleId) {
                <tr>
                  <td><strong>{{ r.articleName }}</strong></td>
                  <td class="tp-mono">{{ r.maxQty | number:'1.0-0' }}</td>
                  <td class="tp-mono">{{ r.probableQty | number:'1.0-0' }}</td>
                  <td class="tp-mono">{{ r.warehouseAvailable | number:'1.0-0' }}</td>
                  <td class="tp-mono" [class.tp-warn]="r.toBuyQty > 0"><strong>{{ r.toBuyQty | number:'1.0-0' }}</strong></td>
                </tr>
              } @empty {
                <tr><td colspan="5" class="tp-muted">Aucun besoin d'article calculé pour le moment.</td></tr>
              }
            </tbody>
          </table>
        </ely-data-table>
      </section>
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .tp-actions { display: flex; gap: 10px; }
      .tp-btn {
        padding: 7px 12px;
        border-radius: var(--ely-radius-sm);
        border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-weight: 600;
        font-size: 12px;
        text-decoration: none;
        cursor: pointer;
      }
      .tp-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .tp-mono { font-family: var(--ely-font-mono); }
      .tp-muted { font-size: 12px; color: var(--ely-text-muted); }
      .tp-warn { color: var(--ely-status-warn); }
    `,
  ],
})
export class TontinePacksNeedsComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly rows = signal<TontineNeedArticleRow[]>([]);
  readonly loading = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.service.listNeeds().subscribe({
      next: (list) => {
        this.rows.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(err?.error?.message || 'Impossible de charger les besoins en articles.');
      },
    });
  }

  refresh(): void {
    this.loading.set(true);
    this.service.refreshNeeds().subscribe({
      next: (list) => {
        this.rows.set(list);
        this.loading.set(false);
        this.alerts.showSuccess('Instantané des besoins recalculé.');
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(err?.error?.message || 'Impossible de recalculer les besoins en articles.');
      },
    });
  }

  sum(field: 'probableQty' | 'toBuyQty'): number {
    return this.rows().reduce((acc, r) => acc + (r[field] || 0), 0);
  }
}
