import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { StockPeriod, StockV2Service } from '../../services/stock-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-stock-periods-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    CommonModule,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · CONTRÔLE"
        title="Clôtures mensuelles"
        subtitle="Fige la valorisation FIFO mensuelle par agence et verrouille les mouvements antidatés."
        icon="lock_clock"
      >
        <div elyHeaderActions>
          <button type="button" class="ely-btn ely-btn--primary" (click)="openCurrent()">
            Ouvrir la période du mois
          </button>
        </div>
      </ely-page-header>

      <ely-data-table title="Périodes mensuelles">
        @if (pageData().content.length === 0) {
          <ely-empty-state icon="lock_clock" title="Aucune période enregistrée" description="Ouvrez la période du mois en cours." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Période</th>
                <th>Statut</th>
                <th class="ely-num">Articles figés</th>
                <th class="ely-num">Valorisation FIFO</th>
                <th>Clôturée par</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (p of pageData().content; track p.id) {
                <tr>
                  <td><strong>{{ p.periodMonth | number: '2.0-0' }}/{{ p.periodYear }}</strong></td>
                  <td><ely-pill [tone]="p.status === 'CLOSED' ? 'ok' : (p.status === 'CLOSING' ? 'warn' : 'info')" >{{ p.status | statusFr }}</ely-pill></td>
                  <td class="ely-num">{{ p.totalArticles }}</td>
                  <td class="ely-num">{{ p.totalValuation | number: '1.0-0' }} F</td>
                  <td>{{ p.closedBy || '—' }}</td>
                  <td class="stock-v2-row-actions">
                    @if (p.status === 'OPEN') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="action(p.id, 'start-closing')">Préparer clôture</button>
                    }
                    @if (p.status === 'OPEN' || p.status === 'CLOSING') {
                      <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="action(p.id, 'close')">Clôturer</button>
                    }
                    @if (p.status === 'CLOSED') {
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloading() === p.id + ':pdf'"
                        (click)="download(p, 'pdf')"
                        title="Rapport de clôture : valorisation figée"
                      >
                        Rapport PDF
                      </button>
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloading() === p.id + ':xlsx'"
                        (click)="download(p, 'xlsx')"
                        title="Valorisation figée au format Excel"
                      >
                        Excel
                      </button>
                    }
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
      .stock-v2-row-actions { display: flex; gap: 6px; }
      .ely-btn {
        padding: 7px 14px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
        border: 1px solid var(--ely-border-strong); background: var(--ely-surface-card); color: var(--ely-text);
      }
      .ely-btn--primary {
        background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      .ely-btn--sm { padding: 4px 10px; font-size: 11px; }
    `,
  ],
})
export class StockPeriodsPageComponent implements OnInit {
  private readonly service = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly pageData = signal<ElyPage<StockPeriod>>(emptyElyPage(20));
  readonly downloading = signal<string | null>(null);

  ngOnInit(): void {
    this.load(readIntParam(this.route, 'page', 0), readIntParam(this.route, 'size', 20) || 20);
  }

  load(page = 0, size = 20): void {
    writeListState(this.router, this.route, { page: page || null, size: size !== 20 ? size : null });
    this.service.getPeriods(page, size).subscribe((p) => this.pageData.set(p));
  }

  onPage(ev: ElyPageChangeEvent): void {
    this.load(ev.page, ev.size);
  }

  openCurrent(): void {
    this.service.ensureCurrentPeriod().subscribe({
      next: () => {
        this.alert.showSuccess('Période courante initialisée.');
        this.load(0);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur.'),
    });
  }

  download(p: StockPeriod, format: 'pdf' | 'xlsx'): void {
    const month = String(p.periodMonth).padStart(2, '0');
    this.downloading.set(`${p.id}:${format}`);
    this.service.download(`/periods/${p.id}/report.${format}`, `CLOTURE-${p.periodYear}-${month}.${format}`).subscribe({
      next: () => this.downloading.set(null),
      error: () => {
        this.downloading.set(null);
        this.alert.showError('Le rapport de clôture n’a pas pu être téléchargé.');
      },
    });
  }

    action(id: number, act: string): void {
    this.service.periodAction(id, act).subscribe({
      next: () => {
        this.alert.showSuccess('Statut de la période mis à jour.');
        this.load(this.pageData().page.number);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Opération refusée.'),
    });
  }
}
