import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, takeUntil } from 'rxjs';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElyPillTone,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { PositionRow, PositionsSummary, StockV2Service } from '../../services/stock-v2.service';

@Component({
  selector: 'app-warehouse-stock-list',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="stock-v2-page" data-testid="e2e-warehouse-stock-list">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE"
        title="Stock magasin"
        subtitle="Positions en temps réel de l'agence : en stock, réservé, disponible, en transit et quarantaine."
        icon="inventory_2"
        [lastUpdate]="lastUpdate()"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <button type="button" class="ely-btn ely-btn--ghost" [disabled]="exporting()" (click)="exportExcel()">
            {{ exporting() ? 'Export…' : 'Exporter Excel' }}
          </button>
          <button type="button" class="ely-btn ely-btn--primary" (click)="refresh()">
            Actualiser
          </button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card
          label="Articles suivis"
          [value]="'' + (summary()?.totalArticles ?? 0)"
          [subtext]="(summary()?.totalOnHand ?? 0) + ' u. en stock'"
          tone="primary"
        />
        <ely-kpi-card
          label="Disponible"
          [value]="'' + (summary()?.totalAvailable ?? 0)"
          [subtext]="(summary()?.totalReserved ?? 0) + ' u. réservées'"
          tone="ok"
        />
        <ely-kpi-card
          label="Ruptures"
          [value]="'' + (summary()?.outOfStockCount ?? 0)"
          subtext="Disponible nul"
          tone="late"
        />
        <ely-kpi-card
          label="Sous le seuil"
          [value]="'' + (summary()?.reorderCount ?? 0)"
          [subtext]="(summary()?.totalInTransit ?? 0) + ' u. en transit'"
          tone="accent"
        />
      </section>

      <section class="stock-v2-toolbar">
        <div class="stock-v2-tabs" role="tablist" aria-label="Filtrer par état de stock">
          @for (tab of stateTabs; track tab.key) {
            <button
              type="button"
              role="tab"
              class="stock-v2-tab"
              [class.stock-v2-tab--active]="selectedState() === tab.key"
              (click)="selectState(tab.key)"
            >
              {{ tab.label }}
              @if (tab.key && summary()?.countsByState) {
                <span class="stock-v2-tab__count">{{ summary()!.countsByState[tab.key] ?? 0 }}</span>
              }
            </button>
          }
        </div>
        <div class="stock-v2-filters">
          <input
            type="search"
            class="stock-v2-input"
            placeholder="Rechercher un article ou un code…"
            [ngModel]="searchTerm()"
            (ngModelChange)="onSearchChange($event)"
            aria-label="Rechercher un article"
          />
          <input
            type="text"
            class="stock-v2-input stock-v2-input--sm"
            placeholder="Rayon / emplacement"
            [ngModel]="binFilter()"
            (ngModelChange)="onBinChange($event)"
            aria-label="Filtrer par rayon"
          />
        </div>
      </section>

      <ely-data-table title="Positions du magasin" [subtitle]="pageData().page.totalElements + ' position(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement du stock magasin…" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state
            icon="inventory_2"
            title="Aucune position trouvée"
            description="Ajustez vos filtres ou enregistrez une réception fournisseur."
          />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th>
                <th>Rayon</th>
                <th class="ely-num">En stock</th>
                <th class="ely-num">Réservé</th>
                <th class="ely-num">Disponible</th>
                <th class="ely-num">Transit</th>
                <th class="ely-num">Valeur FIFO</th>
                <th>État</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              @for (row of pageData().content; track row.id) {
                <tr>
                  <td>
                    <div class="stock-v2-article">
                      <strong>{{ row.articleName }}</strong>
                      @if (row.articleCode) {
                        <span class="stock-v2-mono-sub">{{ row.articleCode }}</span>
                      }
                    </div>
                  </td>
                  <td class="stock-v2-mono-sub">{{ row.binLocation || '—' }}</td>
                  <td class="ely-num">{{ row.onHand }}</td>
                  <td class="ely-num">{{ row.reserved }}</td>
                  <td class="ely-num"><strong>{{ row.available }}</strong></td>
                  <td class="ely-num">{{ row.inTransit }}</td>
                  <td class="ely-num">{{ row.fifoValue | number: '1.0-0' }} F</td>
                  <td>
                    <ely-pill [tone]="stateTone(row.stockState)" >{{ stateLabel(row.stockState) }}</ely-pill>
                  </td>
                  <td>
                    <a class="ely-btn ely-btn--sm" [routerLink]="['/stock/magasin', row.articleId]">
                      Fiche
                    </a>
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
          (pageChange)="onPageChange($event)"
        />
      </ely-data-table>
    </div>
  `,
  styles: [
    `
      .stock-v2-page {
        display: flex;
        flex-direction: column;
        gap: 16px;
        font-family: var(--ely-font-sans);
      }

      .stock-v2-actions {
        display: flex;
        gap: 8px;
        align-items: center;
      }

      .stock-v2-kpis {
        display: grid;
        grid-template-columns: repeat(4, minmax(0, 1fr));
        gap: 14px;
      }

      .stock-v2-toolbar {
        display: flex;
        flex-wrap: wrap;
        gap: 12px;
        justify-content: space-between;
        align-items: center;
        padding: 12px 16px;
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
      }

      .stock-v2-tabs {
        display: flex;
        flex-wrap: wrap;
        gap: 6px;
      }

      .stock-v2-tab {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        padding: 6px 12px;
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card);
        color: var(--ely-text-muted);
        font-size: 12px;
        font-weight: 600;
        cursor: pointer;
      }

      .stock-v2-tab--active {
        background: var(--ely-color-primary);
        border-color: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
      }

      .stock-v2-tab__count {
        font-family: var(--ely-font-mono);
        font-size: 11px;
        opacity: 0.85;
      }

      .stock-v2-filters {
        display: flex;
        gap: 8px;
        flex-wrap: wrap;
      }

      .stock-v2-input {
        padding: 7px 12px;
        border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-size: 13px;
        min-width: 220px;
      }

      .stock-v2-input--sm {
        min-width: 150px;
      }

      .stock-v2-article {
        display: flex;
        flex-direction: column;
        gap: 2px;
      }

      .stock-v2-mono-sub {
        font-family: var(--ely-font-mono);
        font-size: 11px;
        color: var(--ely-text-subtle);
      }

      .ely-btn {
        display: inline-flex;
        align-items: center;
        justify-content: center;
        padding: 7px 14px;
        border-radius: var(--ely-radius-sm);
        font-size: 12px;
        font-weight: 600;
        text-decoration: none;
        cursor: pointer;
        border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card);
        color: var(--ely-text);
      }

      .ely-btn--primary {
        background: var(--ely-color-primary);
        border-color: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
      }

      .ely-btn--ghost {
        background: transparent;
      }

      .ely-btn--sm {
        padding: 4px 10px;
        font-size: 11px;
      }

      @media (max-width: 900px) {
        .stock-v2-kpis {
          grid-template-columns: repeat(2, minmax(0, 1fr));
        }
      }
    `,
  ],
})
export class WarehouseStockListComponent implements OnInit, OnDestroy {
  private readonly service = inject(StockV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly alert = inject(AlertService);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<string>();

  readonly loading = signal(false);
  readonly exporting = signal(false);
  readonly lastUpdate = signal<string | null>(null);
  readonly searchTerm = signal('');
  readonly binFilter = signal('');
  readonly selectedState = signal('');
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly pageData = signal<ElyPage<PositionRow>>(emptyElyPage(20));
  readonly summary = signal<PositionsSummary | null>(null);

  readonly stateTabs = [
    { key: '', label: 'Tous' },
    { key: 'OUT_OF_STOCK', label: 'Rupture' },
    { key: 'REORDER', label: 'À commander' },
    { key: 'RESERVED', label: 'Réservé' },
    { key: 'OVERSTOCK', label: 'Surstock' },
    { key: 'FROZEN', label: 'Gelé' },
  ];

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    this.searchTerm.set(qp.get('q') ?? '');
    this.binFilter.set(qp.get('bin') ?? '');
    this.selectedState.set(qp.get('state') ?? '');
    this.pageIndex.set(Number(qp.get('page') ?? 0) || 0);
    this.pageSize.set(Number(qp.get('size') ?? 20) || 20);

    this.search$.pipe(debounceTime(300), distinctUntilChanged(), takeUntil(this.destroy$)).subscribe(() => {
      this.pageIndex.set(0);
      this.syncUrlAndLoad();
    });

    this.refresh();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onSearchChange(value: string): void {
    this.searchTerm.set(value);
    this.search$.next(value);
  }

  onBinChange(value: string): void {
    this.binFilter.set(value);
    this.pageIndex.set(0);
    this.syncUrlAndLoad();
  }

  selectState(state: string): void {
    this.selectedState.set(state);
    this.pageIndex.set(0);
    this.syncUrlAndLoad();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.pageIndex.set(ev.page);
    this.pageSize.set(ev.size);
    this.syncUrlAndLoad();
  }

  /** Export Excel des positions avec les filtres affichés (téléchargement authentifié). */
  exportExcel(): void {
    this.exporting.set(true);
    this.service
      .exportPositions({ q: this.searchTerm(), state: this.selectedState(), bin: this.binFilter() })
      .subscribe({
        next: () => this.exporting.set(false),
        error: () => {
          this.exporting.set(false);
          this.alert.showError('L’export Excel du stock a échoué.');
        },
      });
  }

  refresh(): void {
    this.loading.set(true);
    this.service
      .getPositions({
        q: this.searchTerm(),
        state: this.selectedState(),
        bin: this.binFilter(),
        page: this.pageIndex(),
        size: this.pageSize(),
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (page) => {
          this.pageData.set(page);
          this.lastUpdate.set(new Date().toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }));
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });

    this.service
      .getPositionsSummary({ q: this.searchTerm(), bin: this.binFilter() })
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (s) => this.summary.set(s) });
  }

  private syncUrlAndLoad(): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        q: this.searchTerm() || null,
        state: this.selectedState() || null,
        bin: this.binFilter() || null,
        page: this.pageIndex() || null,
        size: this.pageSize() !== 20 ? this.pageSize() : null,
      },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    this.refresh();
  }

  stateLabel(state: string): string {
    const labels: Record<string, string> = {
      OUT_OF_STOCK: 'Rupture',
      REORDER: 'À commander',
      RESERVED: 'Réservé',
      OVERSTOCK: 'Surstock',
      DORMANT: 'Dormant',
      FROZEN: 'Gelé',
      NORMAL: 'Normal',
    };
    return labels[state] ?? state;
  }

  stateTone(state: string): ElyPillTone {
    switch (state) {
      case 'OUT_OF_STOCK':
        return 'late';
      case 'REORDER':
      case 'FROZEN':
        return 'warn';
      case 'NORMAL':
        return 'ok';
      default:
        return 'info';
    }
  }
}
