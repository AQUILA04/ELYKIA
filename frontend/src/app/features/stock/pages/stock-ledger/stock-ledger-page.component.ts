import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, takeUntil } from 'rxjs';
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
import { LedgerEntry, LedgerSummary, StockV2Service } from '../../services/stock-v2.service';

@Component({
  selector: 'app-stock-ledger-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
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
        surtitle="STOCK & LOGISTIQUE"
        title="Journal des mouvements"
        subtitle="Grand livre unique et immuable des entrées, sorties, réservations, transferts et ajustements."
        icon="receipt_long"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <button type="button" class="ely-btn" [disabled]="exporting()" (click)="exportExcel()">
            {{ exporting() ? 'Export…' : 'Exporter Excel' }}
          </button>
          <button type="button" class="ely-btn ely-btn--primary" (click)="refresh()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="Mouvements" [value]="'' + (summary()?.totalMovements ?? 0)" tone="primary" />
        <ely-kpi-card
          label="Entrées (qté)"
          [value]="'' + (summary()?.totalEntriesQty ?? 0)"
          [subtext]="((summary()?.totalEntriesValue ?? 0) | number: '1.0-0') + ' F'"
          tone="ok"
        />
        <ely-kpi-card
          label="Sorties (qté)"
          [value]="'' + (summary()?.totalReleasesQty ?? 0)"
          [subtext]="((summary()?.totalReleasesValue ?? 0) | number: '1.0-0') + ' F'"
          tone="accent"
        />
        <ely-kpi-card
          label="Solde net"
          [value]="'' + ((summary()?.totalEntriesQty ?? 0) - (summary()?.totalReleasesQty ?? 0))"
          tone="primary"
        />
      </section>

      <section class="stock-v2-toolbar">
        <input
          type="search"
          class="stock-v2-input"
          placeholder="Rechercher référence, bénéficiaire, motif…"
          [ngModel]="q()"
          (ngModelChange)="onSearch($event)"
        />
        <input type="date" class="stock-v2-input stock-v2-input--sm" [ngModel]="from()" (ngModelChange)="onDateChange('from', $event)" aria-label="Date début" />
        <input type="date" class="stock-v2-input stock-v2-input--sm" [ngModel]="to()" (ngModelChange)="onDateChange('to', $event)" aria-label="Date fin" />
      </section>

      <ely-data-table title="Écritures du grand livre" [subtitle]="pageData().page.totalElements + ' écriture(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement du journal…" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state icon="receipt_long" title="Aucun mouvement sur cette période" />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Date (GMT)</th>
                <th>Type</th>
                <th class="ely-num">Article</th>
                <th class="ely-num">Delta</th>
                <th class="ely-num">Avant → Après</th>
                <th class="ely-num">Coût total</th>
                <th>Document</th>
                <th>Auteur</th>
                <th>Motif</th>
              </tr>
            </thead>
            <tbody>
              @for (e of pageData().content; track e.id) {
                <tr>
                  <td>{{ e.occurredAt | date: 'dd/MM/yyyy HH:mm' }}</td>
                  <td><ely-pill [tone]="e.quantityDelta > 0 ? 'ok' : (e.quantityDelta < 0 ? 'warn' : 'info')">{{ e.movementType }}</ely-pill></td>
                  <td class="ely-num">#{{ e.articleId }}</td>
                  <td class="ely-num"><strong>{{ e.quantityDelta > 0 ? '+' + e.quantityDelta : e.quantityDelta }}</strong></td>
                  <td class="ely-num">{{ e.onHandBefore }} → {{ e.onHandAfter }}</td>
                  <td class="ely-num">{{ e.totalCost != null ? ((e.totalCost | number: '1.0-0') + ' F') : '—' }}</td>
                  <td>{{ e.referenceCode || e.documentType || '—' }}</td>
                  <td>{{ e.performedBy || '—' }}</td>
                  <td>{{ e.reason || '—' }}</td>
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
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-toolbar {
        display: flex; flex-wrap: wrap; gap: 10px; padding: 12px 16px;
        background: var(--ely-surface-card); border: 1px solid var(--ely-border); border-radius: var(--ely-radius-md);
      }
      .stock-v2-input {
        padding: 7px 12px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card); color: var(--ely-text); font-size: 13px; min-width: 220px;
      }
      .stock-v2-input--sm { min-width: 150px; }
      .stock-v2-actions { display: flex; gap: 8px; }
      .ely-btn {
        padding: 7px 14px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
        border: 1px solid var(--ely-color-primary); background: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      @media (max-width: 900px) { .stock-v2-kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    `,
  ],
})
export class StockLedgerPageComponent implements OnInit, OnDestroy {
  private readonly service = inject(StockV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly alert = inject(AlertService);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<string>();

  readonly loading = signal(false);
  readonly exporting = signal(false);
  readonly q = signal('');
  readonly from = signal('');
  readonly to = signal('');
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly pageData = signal<ElyPage<LedgerEntry>>(emptyElyPage(20));
  readonly summary = signal<LedgerSummary | null>(null);

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    this.q.set(qp.get('q') ?? '');
    this.from.set(qp.get('from') ?? '');
    this.to.set(qp.get('to') ?? '');
    this.pageIndex.set(Number(qp.get('page') ?? 0) || 0);
    this.pageSize.set(Number(qp.get('size') ?? 20) || 20);

    this.search$.pipe(debounceTime(300), distinctUntilChanged(), takeUntil(this.destroy$)).subscribe(() => {
      this.pageIndex.set(0);
      this.syncAndLoad();
    });
    this.refresh();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onSearch(val: string): void {
    this.q.set(val);
    this.search$.next(val);
  }

  onDateChange(field: 'from' | 'to', val: string): void {
    if (field === 'from') this.from.set(val);
    else this.to.set(val);
    this.pageIndex.set(0);
    this.syncAndLoad();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.pageIndex.set(ev.page);
    this.pageSize.set(ev.size);
    this.syncAndLoad();
  }

  /** Export Excel du journal avec la recherche et la période affichées. */
  exportExcel(): void {
    this.exporting.set(true);
    this.service.exportLedger({ q: this.q(), from: this.from(), to: this.to() }).subscribe({
      next: () => this.exporting.set(false),
      error: () => {
        this.exporting.set(false);
        this.alert.showError('L’export Excel du journal a échoué.');
      },
    });
  }

  refresh(): void {
    this.loading.set(true);
    const params = { q: this.q(), from: this.from(), to: this.to(), page: this.pageIndex(), size: this.pageSize() };
    this.service.getLedger(params).pipe(takeUntil(this.destroy$)).subscribe({
      next: (p) => { this.pageData.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
    this.service.getLedgerSummary(params).pipe(takeUntil(this.destroy$)).subscribe((s) => this.summary.set(s));
  }

  private syncAndLoad(): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        q: this.q() || null,
        from: this.from() || null,
        to: this.to() || null,
        page: this.pageIndex() || null,
        size: this.pageSize() !== 20 ? this.pageSize() : null,
      },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    this.refresh();
  }
}
