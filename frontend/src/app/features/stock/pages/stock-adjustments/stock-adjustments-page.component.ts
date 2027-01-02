import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { StockAdjustment, StockV2Service } from '../../services/stock-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

export const ADJUSTMENT_ORIGIN_LABELS: Record<string, string> = {
  MANUAL: 'Saisie manuelle',
  STOCK_COUNT: 'Inventaire',
  TRANSFER: 'Transfert',
  RETURN: 'Retour',
  RETURN_QUARANTINE: 'Rebut sur retour',
  RETURN_MISSING: 'Manquant sur retour',
};

@Component({
  selector: 'app-stock-adjustments-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    CommonModule,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · CONTRÔLE"
        title="Ajustements motivés"
        subtitle="Casse, péremption, vol, échantillon, correction ou écart d'inventaire avec circuit d'approbation."
        icon="tune"
      >
        <div elyHeaderActions>
          <button type="button" class="ely-btn ely-btn--primary" (click)="refresh()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="En attente d'approbation" [value]="'' + (kpis()?.pendingApprovalCount ?? 0)" tone="warn" />
        <ely-kpi-card label="Passés en stock" [value]="'' + (kpis()?.postedCount ?? 0)" tone="ok" />
        <ely-kpi-card label="Total documents" [value]="'' + (pageData().page.totalElements)" tone="primary" />
        <ely-kpi-card label="Séparation des rôles" value="Active" subtext="L'auteur ne peut pas approuver" tone="accent" />
      </section>

      <div class="stock-v2-filters" role="tablist" aria-label="Filtrer par statut">
        @for (t of statusTabs; track t.key) {
          <button
            type="button"
            class="stock-v2-filter"
            [class.stock-v2-filter--active]="status() === t.key"
            (click)="selectStatus(t.key)"
          >
            {{ t.label }}
          </button>
        }
      </div>

      <ely-data-table title="Documents d'ajustement">
        @if (pageData().content.length === 0) {
          <ely-empty-state icon="tune" title="Aucun ajustement enregistré" />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Motif</th>
                <th>Origine</th>
                <th class="ely-num">Valeur</th>
                <th>Auteur</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (a of pageData().content; track a.id) {
                <tr>
                  <td><code>{{ a.reference }}</code></td>
                  <td>{{ a.reasonCode }}</td>
                  <td>{{ originLabel(a.originType) }}</td>
                  <td class="ely-num">{{ a.totalValue | number: '1.0-0' }} F</td>
                  <td>{{ a.createdBy || '—' }}</td>
                  <td><ely-pill [tone]="a.status === 'POSTED' ? 'ok' : (a.status === 'REJECTED' ? 'late' : 'warn')" >{{ a.status | statusFr }}</ely-pill></td>
                  <td class="stock-v2-row-actions">
                    @if (a.status === 'DRAFT') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="action(a.id, 'submit')">Soumettre</button>
                    }
                    @if (a.status === 'SUBMITTED') {
                      <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="action(a.id, 'approve')">Approuver</button>
                      <button type="button" class="ely-btn ely-btn--sm" (click)="action(a.id, 'reject')">Rejeter</button>
                    }
                    <button
                      type="button"
                      class="ely-btn ely-btn--sm"
                      [disabled]="downloadingId() === a.id"
                      (click)="downloadPdf(a)"
                      title="Bon d'ajustement (PDF)"
                    >
                      {{ downloadingId() === a.id ? 'PDF…' : 'PDF' }}
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator
          elyTableFooter
          [pageIndex]="pageData().page.number"
          [pageSize]="pageData().page.size"
          [totalElements]="pageData().page.totalElements"
          [totalPages]="pageData().page.totalPages"
          (pageChange)="onPage($event)"
        />
      </ely-data-table>
    </div>
  `,
  styles: [
    `
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-filters { display: flex; gap: 6px; flex-wrap: wrap; }
      .stock-v2-filter {
        padding: 6px 12px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card); color: var(--ely-text-muted); font-size: 12px; font-weight: 600; cursor: pointer;
      }
      .stock-v2-filter--active { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .stock-v2-row-actions { display: flex; gap: 6px; }
      .ely-btn {
        padding: 7px 14px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
        border: 1px solid var(--ely-border-strong); background: var(--ely-surface-card); color: var(--ely-text);
      }
      .ely-btn--primary {
        background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      .ely-btn--sm { padding: 4px 10px; font-size: 11px; }
      @media (max-width: 900px) { .stock-v2-kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    `,
  ],
})
export class StockAdjustmentsPageComponent implements OnInit {
  originLabel(origin: string): string {
    return ADJUSTMENT_ORIGIN_LABELS[origin] ?? origin;
  }

  private readonly service = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly pageData = signal<ElyPage<StockAdjustment>>(emptyElyPage(20));
  readonly kpis = signal<any>(null);
  readonly status = signal('');
  readonly downloadingId = signal<number | null>(null);

  readonly statusTabs = [
    { key: '', label: 'Tous' },
    { key: 'DRAFT', label: 'Brouillons' },
    { key: 'SUBMITTED', label: 'À approuver' },
    { key: 'POSTED', label: 'Passés' },
    { key: 'REJECTED', label: 'Refusés' },
  ];

  ngOnInit(): void {
    this.status.set(this.route.snapshot.queryParamMap.get('status') ?? '');
    this.refresh(readIntParam(this.route, 'page', 0), readIntParam(this.route, 'size', 20) || 20);
  }

  selectStatus(key: string): void {
    this.status.set(key);
    this.refresh(0, this.pageData().page.size || 20);
  }

  refresh(page = 0, size = 20): void {
    writeListState(this.router, this.route, {
      status: this.status() || null,
      page: page || null,
      size: size !== 20 ? size : null,
    });
    this.service.getAdjustments({ status: this.status(), page, size }).subscribe((p) => this.pageData.set(p));
    this.service.getAdjustmentKpis().subscribe((k) => this.kpis.set(k));
  }

  onPage(ev: ElyPageChangeEvent): void {
    this.refresh(ev.page, ev.size);
  }

  downloadPdf(a: StockAdjustment): void {
    this.downloadingId.set(a.id);
    this.service.download(`/adjustments/${a.id}/pdf`, `AJ-${a.reference}.pdf`).subscribe({
      next: () => this.downloadingId.set(null),
      error: () => {
        this.downloadingId.set(null);
        this.alert.showError('Le bon d’ajustement n’a pas pu être téléchargé.');
      },
    });
  }

  action(id: number, act: string): void {
    this.service.adjustmentAction(id, act).subscribe({
      next: () => {
        this.alert.showSuccess('Ajustement mis à jour.');
        this.refresh(this.pageData().page.number, this.pageData().page.size || 20);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Opération refusée.'),
    });
  }
}
