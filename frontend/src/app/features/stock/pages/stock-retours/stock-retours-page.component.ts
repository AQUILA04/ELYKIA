import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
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
import { ReturnRow, ReturnStage, StockReturnControlService } from '../../services/stock-return-control.service';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

export const RETURN_STAGE_LABELS: Record<ReturnStage, string> = {
  TO_INSPECT: 'À contrôler',
  TO_VALIDATE: 'À valider',
  VALIDATED: 'Validés',
  REFUSED: 'Refusés',
};

const STAGE_TONES: Record<ReturnStage, ElyPillTone> = {
  TO_INSPECT: 'warn',
  TO_VALIDATE: 'info',
  VALIDATED: 'ok',
  REFUSED: 'neutral',
};

/** Résumé du contrôle pour la liste : « — » tant que le retour n'est pas contrôlé. */
export function inspectionSummary(row: Pick<ReturnRow, 'quantityGood' | 'quantityDamaged' | 'quantityExpired' | 'quantityMissing'>): string {
  if (row.quantityGood === null || row.quantityGood === undefined) {
    return '—';
  }
  const parts = [`${row.quantityGood} bon`];
  const unusable = (row.quantityDamaged ?? 0) + (row.quantityExpired ?? 0);
  if (unusable > 0) {
    parts.push(`${unusable} en quarantaine`);
  }
  if ((row.quantityMissing ?? 0) > 0) {
    parts.push(`${row.quantityMissing} manquant`);
  }
  return parts.join(' · ');
}

@Component({
  selector: 'app-stock-retours-page',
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
        surtitle="STOCK & LOGISTIQUE · RETOURS"
        title="Retours des commerciaux"
        subtitle="Chaque retour est contrôlé au magasin avant validation : le bon revient au stock, l'abîmé et le périmé passent en quarantaine, le manquant est imputé."
        icon="assignment_return"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <a class="ely-btn" routerLink="/stock/return/create">Nouveau retour</a>
          <button type="button" class="ely-btn" (click)="load()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="À contrôler" [value]="'' + (counters().TO_INSPECT ?? 0)" tone="warn" />
        <ely-kpi-card label="À valider" [value]="'' + (counters().TO_VALIDATE ?? 0)" subtext="contrôle saisi" tone="primary" />
        <ely-kpi-card label="Validés" [value]="'' + (counters().VALIDATED ?? 0)" tone="ok" />
        <ely-kpi-card label="Refusés" [value]="'' + (counters().REFUSED ?? 0)" tone="late" />
      </section>

      <div class="stock-v2-filters" role="tablist" aria-label="Étapes des retours">
        @for (s of stages; track s) {
          <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="stage() === s" (click)="setStage(s)">
            {{ stageLabel(s) }}<span class="stock-v2-count">{{ counters()[s] ?? 0 }}</span>
          </button>
        }
        <input class="stock-v2-input" type="search" [ngModel]="q()" (ngModelChange)="onSearch($event)" placeholder="Référence ou commercial…" aria-label="Rechercher un retour" />
      </div>

      <ely-data-table [title]="stageLabel(stage())" [subtitle]="totalElements() + ' retour(s)'">
        @if (rows().length === 0) {
          <ely-empty-state icon="assignment_return" title="Rien à traiter" subtitle="Aucun retour à cette étape." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Retour</th><th>Commercial</th><th>Activité</th><th class="ely-num">Lignes</th>
                <th class="ely-num">Déclaré</th><th>Contrôle</th><th>Étape</th><th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (r of rows(); track r.id) {
                <tr>
                  <td>
                    <code>{{ r.reference }}</code>
                    <div class="stock-v2-muted">{{ (r.receivedDate || r.returnDate) | date: 'dd/MM/yyyy' }}</div>
                  </td>
                  <td>{{ r.commercialUsername }}</td>
                  <td>{{ r.activityType === 'TONTINE' ? 'Tontine' : 'Crédit' }}</td>
                  <td class="ely-num">{{ r.lineCount }}</td>
                  <td class="ely-num">{{ r.quantityDeclared }}</td>
                  <td>{{ summary(r) }}</td>
                  <td>
                    <ely-pill [tone]="stageTone(r.stage)">{{ stageLabel(r.stage) }}</ely-pill>
                    @if (r.refusalReason) { <div class="stock-v2-muted">{{ r.refusalReason }}</div> }
                  </td>
                  <td class="stock-v2-row-actions">
                    <a class="ely-btn ely-btn--sm" [class.ely-btn--primary]="r.stage === 'TO_INSPECT' || r.stage === 'TO_VALIDATE'"
                      [routerLink]="['/stock/retours', r.id]">
                      {{ r.stage === 'TO_INSPECT' ? 'Contrôler' : r.stage === 'TO_VALIDATE' ? 'Valider' : 'Ouvrir' }}
                    </a>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="pageIndex()" [pageSize]="pageSize()" [totalElements]="totalElements()" [totalPages]="totalPages()" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class StockRetoursPageComponent implements OnInit {
  private readonly api = inject(StockReturnControlService);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly stages = Object.keys(RETURN_STAGE_LABELS) as ReturnStage[];
  readonly stage = signal<ReturnStage>('TO_INSPECT');
  readonly q = signal('');
  readonly rows = signal<ReturnRow[]>([]);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly counters = signal<Partial<Record<ReturnStage, number>>>({});

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const st = qp.get('stage') as ReturnStage | null;
    if (st && st in RETURN_STAGE_LABELS) {
      this.stage.set(st);
    }
    this.q.set(qp.get('q') ?? '');
    this.pageIndex.set(readIntParam(this.route, 'page', 0));
    this.pageSize.set(readIntParam(this.route, 'size', 20) || 20);
    this.load();
  }

  load(): void {
    writeListState(this.router, this.route, {
      stage: this.stage() !== 'TO_INSPECT' ? this.stage() : null,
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
      error: () => this.alert.showError('Les retours n’ont pas pu être chargés.'),
    });
    this.api.counters().subscribe({ next: (c) => this.counters.set(c), error: () => this.counters.set({}) });
  }

  setStage(s: ReturnStage): void {
    this.stage.set(s);
    this.pageIndex.set(0);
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

  stageLabel(s: ReturnStage): string {
    return RETURN_STAGE_LABELS[s] ?? s;
  }

  stageTone(s: ReturnStage): ElyPillTone {
    return STAGE_TONES[s] ?? 'info';
  }

  summary(r: ReturnRow): string {
    return inspectionSummary(r);
  }
}
