import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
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
import {
  Coverage,
  RequestBoardRow,
  RequestKpis,
  RequestStage,
  StockPreparationService,
} from '../../services/stock-preparation.service';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

export const REQUEST_STAGE_LABELS: Record<RequestStage, string> = {
  TO_VALIDATE: 'À valider',
  TO_PREPARE: 'À préparer',
  READY: 'Prêtes à remettre',
  BACKORDER: 'Reliquats',
  DELIVERED: 'Remises',
  CLOSED: 'Refusées / annulées',
};

const STAGE_TONES: Record<RequestStage, ElyPillTone> = {
  TO_VALIDATE: 'warn',
  TO_PREPARE: 'info',
  READY: 'accent',
  BACKORDER: 'late',
  DELIVERED: 'ok',
  CLOSED: 'neutral',
};

/** Libellé de couverture du stock, comme sur la maquette 06. */
export function coverageLabel(row: Pick<RequestBoardRow, 'coverage' | 'quantityReserved' | 'quantityRequested' | 'stage'>): {
  label: string;
  tone: ElyPillTone;
} {
  if (row.stage === 'READY') {
    return { label: 'Préparée', tone: 'accent' };
  }
  if (row.stage === 'DELIVERED' || row.stage === 'CLOSED') {
    return { label: '—', tone: 'neutral' };
  }
  // Avant validation rien n'est réservé : cela ne dit rien du stock du magasin.
  if (row.stage === 'TO_VALIDATE' && row.coverage === 'NONE') {
    return { label: 'Non réservée', tone: 'neutral' };
  }
  const labels: Record<Coverage, { label: string; tone: ElyPillTone }> = {
    COMPLETE: { label: row.stage === 'TO_VALIDATE' ? 'Complète' : 'Réservée', tone: 'ok' },
    PARTIAL: { label: `${row.quantityReserved} / ${row.quantityRequested}`, tone: 'warn' },
    NONE: { label: 'Aucun stock', tone: 'late' },
  };
  return labels[row.coverage];
}

@Component({
  selector: 'app-stock-demandes-page',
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
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · SORTIES"
        title="Demandes de sortie"
        subtitle="Une seule liste pour le crédit et la tontine : la validation réserve le stock, la préparation prélève, la remise sort."
        icon="outbox"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <a class="ely-btn" routerLink="/stock/request/create" data-testid="e2e-stock-request-new-btn">Nouvelle demande</a>
          @if (stage() === 'TO_VALIDATE') {
            <button type="button" class="ely-btn ely-btn--primary" [disabled]="selected().size === 0 || busy()" (click)="validateSelection()">
              Valider la sélection ({{ selected().size }})
            </button>
          }
          <button type="button" class="ely-btn" (click)="load()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="À valider" [value]="'' + (counters().TO_VALIDATE ?? 0)" tone="warn" />
        <ely-kpi-card label="À préparer" [value]="'' + (counters().TO_PREPARE ?? 0)" subtext="stock réservé" tone="primary" />
        <ely-kpi-card label="Prêtes à remettre" [value]="'' + (counters().READY ?? 0)" tone="accent" />
        <ely-kpi-card label="Reliquats" [value]="'' + (counters().BACKORDER ?? 0)"
          [subtext]="(kpis()?.openBackorderUnits ?? 0) + ' unité(s) attendue(s)'" tone="late" />
      </section>

      <div class="stock-v2-filters" role="tablist" aria-label="Étapes des demandes">
        @for (s of stages; track s) {
          <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="stage() === s" (click)="setStage(s)">
            {{ stageLabel(s) }}<span class="stock-v2-count">{{ counters()[s] ?? 0 }}</span>
          </button>
        }
        <input class="stock-v2-input" type="search" [ngModel]="q()" (ngModelChange)="onSearch($event)" placeholder="Référence ou commercial…" aria-label="Rechercher une demande" />
      </div>

      @if (bulkResults().length) {
        <section class="stock-v2-card" aria-label="Résultat de la validation">
          <h3>Résultat de la validation</h3>
          @for (r of bulkResults(); track r.id) {
            <div [class.stock-v2-gap]="!r.ok">{{ r.reference }} : {{ r.ok ? 'validée' : r.message }}</div>
          }
        </section>
      }

      <ely-data-table [title]="stageLabel(stage())" [subtitle]="totalElements() + ' demande(s)'">
        @if (rows().length === 0) {
          <ely-empty-state icon="outbox" title="Rien à traiter" subtitle="Aucune demande à cette étape." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                @if (stage() === 'TO_VALIDATE') {
                  <th><input type="checkbox" [checked]="allSelected()" (change)="toggleAll()" aria-label="Tout sélectionner" /></th>
                }
                <th>Demande</th><th>Commercial</th><th>Activité</th><th class="ely-num">Lignes</th>
                <th class="ely-num">Demandé</th><th>Couverture stock</th><th>Étape</th><th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (r of rows(); track r.id) {
                <tr>
                  @if (stage() === 'TO_VALIDATE') {
                    <td><input type="checkbox" [checked]="selected().has(r.id)" (change)="toggle(r.id)" [attr.aria-label]="'Sélectionner ' + r.reference" /></td>
                  }
                  <td>
                    <code>{{ r.reference }}</code>
                    <div class="stock-v2-muted">
                      @if (r.parentRequestId) { reliquat · }
                      {{ (r.validationDate || r.requestDate) | date: 'dd/MM/yyyy' }}
                      @if (r.priority) { · <strong>prioritaire</strong> }
                    </div>
                  </td>
                  <td>{{ r.commercialUsername }}</td>
                  <td>{{ r.activityType === 'TONTINE' ? 'Tontine' : 'Crédit' }}</td>
                  <td class="ely-num">{{ r.lineCount }}</td>
                  <td class="ely-num">{{ r.quantityRequested }}</td>
                  <td><ely-pill [tone]="coverage(r).tone">{{ coverage(r).label }}</ely-pill></td>
                  <td><ely-pill [tone]="stageTone(r.stage)">{{ stageLabel(r.stage) }}</ely-pill></td>
                  <td class="stock-v2-row-actions">
                    @switch (r.stage) {
                      @case ('TO_VALIDATE') {
                        <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" [disabled]="busy()" (click)="validateOne(r)">Valider</button>
                      }
                      @case ('TO_PREPARE') {
                        <a class="ely-btn ely-btn--sm ely-btn--primary" [routerLink]="['/stock/demandes', r.id, 'preparation']">Préparer</a>
                      }
                      @case ('READY') {
                        <a class="ely-btn ely-btn--sm ely-btn--primary" [routerLink]="['/stock/demandes', r.id, 'preparation']">Remettre</a>
                      }
                      @case ('BACKORDER') {
                        @if (priorityFor() === r.id) {
                          <input class="stock-v2-text" type="text" [ngModel]="priorityReason()" (ngModelChange)="priorityReason.set($event)" placeholder="Motif obligatoire" aria-label="Motif de priorité" />
                          <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" [disabled]="!priorityReason().trim()" (click)="savePriority(r)">
                            {{ r.priority ? 'Retirer la priorité' : 'Prioriser' }}
                          </button>
                        } @else {
                          <button type="button" class="ely-btn ely-btn--sm" (click)="priorityFor.set(r.id); priorityReason.set('')">
                            {{ r.priority ? 'Retirer la priorité' : 'Prioriser' }}
                          </button>
                        }
                      }
                      @case ('DELIVERED') {
                        <span class="stock-v2-muted">{{ r.handedOverTo ? 'reçu par ' + r.handedOverTo : 'remise' }}</span>
                      }
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="pageIndex()" [pageSize]="pageSize()" [totalElements]="totalElements()" [totalPages]="totalPages()" (pageChange)="onPage($event)" />
      </ely-data-table>

      @if (kpis(); as k) {
        <section class="stock-v2-card" aria-label="Service du mois">
          <h3>Service sur 30 jours</h3>
          <div class="stock-v2-kpis">
            <ely-kpi-card label="Taux de service (quantité)" [value]="(k.serviceRate30d | number: '1.0-1') + ' %'" tone="ok" />
            <ely-kpi-card label="Délai validation → remise" [value]="(k.avgLeadTimeDays30d | number: '1.0-1') + ' j'" tone="primary" />
            <ely-kpi-card label="Unités remises" [value]="'' + k.deliveredUnits30d" tone="accent" />
            <ely-kpi-card label="Reliquats ouverts" [value]="'' + k.openBackorderRequests" [subtext]="k.openBackorderUnits + ' unité(s)'" tone="late" />
          </div>
        </section>
      }
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class StockDemandesPageComponent implements OnInit {
  private readonly api = inject(StockPreparationService);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly stages = Object.keys(REQUEST_STAGE_LABELS) as RequestStage[];
  readonly stage = signal<RequestStage>('TO_VALIDATE');
  readonly q = signal('');
  readonly rows = signal<RequestBoardRow[]>([]);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly counters = signal<Partial<Record<RequestStage, number>>>({});
  readonly kpis = signal<RequestKpis | null>(null);
  readonly selected = signal<Set<number>>(new Set());
  readonly bulkResults = signal<{ id: number; reference: string; ok: boolean; message: string }[]>([]);
  readonly busy = signal(false);
  readonly priorityFor = signal<number | null>(null);
  readonly priorityReason = signal('');
  readonly allSelected = computed(() => this.rows().length > 0 && this.rows().every((r) => this.selected().has(r.id)));

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const st = qp.get('stage') as RequestStage | null;
    if (st && st in REQUEST_STAGE_LABELS) {
      this.stage.set(st);
    }
    this.q.set(qp.get('q') ?? '');
    this.pageIndex.set(readIntParam(this.route, 'page', 0));
    this.pageSize.set(readIntParam(this.route, 'size', 20) || 20);
    this.load();
  }

  load(): void {
    writeListState(this.router, this.route, {
      stage: this.stage() !== 'TO_VALIDATE' ? this.stage() : null,
      q: this.q() || null,
      page: this.pageIndex() || null,
      size: this.pageSize() !== 20 ? this.pageSize() : null,
    });
    this.api.board({ stage: this.stage(), q: this.q(), page: this.pageIndex(), size: this.pageSize() }).subscribe({
      next: (page) => {
        this.rows.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.totalPages.set(page.page.totalPages);
      },
      error: () => this.alert.showError('Les demandes n’ont pas pu être chargées.'),
    });
    this.api.counters().subscribe({ next: (c) => this.counters.set(c), error: () => this.counters.set({}) });
    this.api.kpis().subscribe({ next: (k) => this.kpis.set(k), error: () => this.kpis.set(null) });
  }

  setStage(s: RequestStage): void {
    this.stage.set(s);
    this.pageIndex.set(0);
    this.selected.set(new Set());
    this.bulkResults.set([]);
    this.load();
  }

  onSearch(value: string): void {
    this.q.set(value);
    this.pageIndex.set(0);
    this.load();
  }

  onPage(ev: ElyPageChangeEvent): void {
    this.pageIndex.set(ev.page);
    this.pageSize.set(ev.size);
    this.load();
  }

  stageLabel(s: RequestStage): string {
    return REQUEST_STAGE_LABELS[s] ?? s;
  }

  stageTone(s: RequestStage): ElyPillTone {
    return STAGE_TONES[s] ?? 'info';
  }

  coverage(r: RequestBoardRow): { label: string; tone: ElyPillTone } {
    return coverageLabel(r);
  }

  toggle(id: number): void {
    this.selected.update((s) => {
      const next = new Set(s);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  }

  toggleAll(): void {
    this.selected.set(this.allSelected() ? new Set() : new Set(this.rows().map((r) => r.id)));
  }

  validateOne(r: RequestBoardRow): void {
    this.runValidation([r.id]);
  }

  validateSelection(): void {
    this.runValidation([...this.selected()]);
  }

  private runValidation(ids: number[]): void {
    this.busy.set(true);
    this.api.bulkValidate(ids).subscribe({
      next: (results) => {
        this.busy.set(false);
        this.bulkResults.set(results);
        this.selected.set(new Set());
        const ok = results.filter((r) => r.ok).length;
        if (ok > 0) {
          this.alert.showSuccess(`${ok} demande(s) validée(s) : le stock disponible est réservé.`);
        }
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Validation refusée.');
      },
    });
  }

  savePriority(r: RequestBoardRow): void {
    this.api.setPriority(r.id, !r.priority, this.priorityReason()).subscribe({
      next: () => {
        this.priorityFor.set(null);
        this.alert.showSuccess(r.priority ? 'Priorité retirée.' : `Reliquat ${r.reference} servi en priorité à la prochaine réception.`);
        this.load();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Priorité refusée.'),
    });
  }
}
