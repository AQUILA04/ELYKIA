import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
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
import { StockCount, StockCountLine, StockV2Service } from '../../services/stock-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-stock-counts-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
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
        surtitle="STOCK & LOGISTIQUE · CONTRÔLE"
        title="Campagnes d'inventaire"
        subtitle="Inventaires complets, tournants ou ciblés par agence avec comptage à l'aveugle, gel ciblé et second comptage."
        icon="fact_check"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <button type="button" class="ely-btn ely-btn--primary" (click)="createCampaign('CYCLE')">
            + Inventaire tournant
          </button>
          <button type="button" class="ely-btn" (click)="createCampaign('FULL')">
            + Inventaire complet
          </button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="Campagnes" [value]="'' + (countsPage().page.totalElements)" tone="primary" />
        <ely-kpi-card label="Lignes (sélection)" [value]="'' + (activeSummary()?.totalLines ?? 0)" tone="accent" />
        <ely-kpi-card
          label="Fiabilité"
          [value]="activeSummary() ? (activeSummary().accuracyPercent + ' %') : '—'"
          tone="ok"
        />
        <ely-kpi-card
          label="Écart net"
          [value]="activeSummary() ? ((activeSummary().netDiscrepancyValue | number: '1.0-0') + ' F') : '—'"
          tone="late"
        />
      </section>

      <ely-data-table title="Campagnes de l'agence">
        @if (countsPage().content.length === 0) {
          <ely-empty-state icon="fact_check" title="Aucune campagne d'inventaire" description="Planifiez un inventaire tournant ou complet." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Type</th>
                <th>Date prévue</th>
                <th>Options</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (c of countsPage().content; track c.id) {
                <tr>
                  <td><code>{{ c.reference }}</code></td>
                  <td>{{ c.countType }}</td>
                  <td>{{ c.plannedDate }}</td>
                  <td>
                    @if (c.blindCount) { <ely-pill tone="info" >Aveugle</ely-pill> }
                    @if (c.freezePositions) { <ely-pill tone="warn" >Gel ciblé</ely-pill> }
                  </td>
                  <td><ely-pill [tone]="c.status === 'POSTED' ? 'ok' : 'info'" >{{ c.status | statusFr }}</ely-pill></td>
                  <td class="stock-v2-row-actions">
                    @if (c.status === 'PLANNED') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="doAction(c.id, 'start')">Démarrer</button>
                    }
                    @if (c.status === 'COUNTING' || c.status === 'REVIEW' || c.status === 'POSTED') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="openLines(c)">Lignes</button>
                    }
                    @if (c.status === 'COUNTING') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="doAction(c.id, 'finish-counting')">Fin comptage</button>
                    }
                    @if (c.status === 'REVIEW') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="doAction(c.id, 'submit')">Soumettre</button>
                      <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="doAction(c.id, 'approve')">Approuver</button>
                    }
                    @if (c.status !== 'CANCELLED') {
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloading() === c.id + ':sheet'"
                        (click)="download(c, 'sheet')"
                        title="Feuille de comptage à l'aveugle, sans quantité système"
                      >
                        Feuille PDF
                      </button>
                    }
                    @if (hasReport(c)) {
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloading() === c.id + ':pdf'"
                        (click)="download(c, 'pdf')"
                        title="Rapport d'inventaire : écarts et décisions"
                      >
                        Rapport PDF
                      </button>
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloading() === c.id + ':xlsx'"
                        (click)="download(c, 'xlsx')"
                        title="Rapport d'inventaire au format Excel"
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
          [pageIndex]="countsPage().page.number"
          [pageSize]="countsPage().page.size"
          [totalElements]="countsPage().page.totalElements"
          [totalPages]="countsPage().page.totalPages"
          (pageChange)="onCountsPage($event)"
        />
      </ely-data-table>

      @if (selectedCount()) {
        <ely-data-table
          [title]="'Saisie & revue · ' + selectedCount()!.reference"
          [subtitle]="selectedCount()!.blindCount && selectedCount()!.status === 'COUNTING' ? 'Mode aveugle actif : quantité système masquée' : 'Quantités système et écarts visibles'"
        >
          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th>
                <th>Rayon</th>
                <th class="ely-num">Système</th>
                <th class="ely-num">1er comptage</th>
                <th class="ely-num">2e comptage</th>
                <th class="ely-num">Écart</th>
                <th>Statut</th>
                <th>Saisir</th>
              </tr>
            </thead>
            <tbody>
              @for (line of linesPage().content; track line.id) {
                <tr>
                  <td><strong>{{ line.articleName }}</strong></td>
                  <td>{{ line.binLocation || '—' }}</td>
                  <td class="ely-num">{{ line.systemQuantity !== null ? line.systemQuantity : '•••' }}</td>
                  <td class="ely-num">{{ line.firstCountQuantity ?? '—' }}</td>
                  <td class="ely-num">{{ line.secondCountRequired ? (line.secondCountQuantity ?? 'à faire') : '—' }}</td>
                  <td class="ely-num">{{ line.discrepancyQuantity !== null ? line.discrepancyQuantity : '—' }}</td>
                  <td><ely-pill [tone]="line.secondCountRequired ? 'late' : 'info'" >{{ line.status | statusFr }}</ely-pill></td>
                  <td>
                    @if (canCount(line)) {
                      <div class="stock-v2-inline-count">
                        <input
                          type="number"
                          min="0"
                          class="stock-v2-qty"
                          [value]="'' + ((line.secondCountRequired ? line.secondCountQuantity : line.firstCountQuantity) ?? '')"
                          #qtyInput
                          aria-label="Quantité comptée"
                        />
                        <button
                          type="button"
                          class="ely-btn ely-btn--sm"
                          (click)="saveLineCount(line, qtyInput.value)"
                        >
                          OK
                        </button>
                      </div>
                    } @else {
                      <span>—</span>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
          <ely-paginator
            elyTableFooter
            [pageIndex]="linesPage().page.number"
            [pageSize]="linesPage().page.size"
            [totalElements]="linesPage().page.totalElements"
            [totalPages]="linesPage().page.totalPages"
            (pageChange)="onLinesPage($event)"
          />
        </ely-data-table>

        @if (selectedCount()!.status === 'REVIEW') {
          <ely-data-table
            title="Écarts à décider"
            subtitle="Chaque écart hors tolérance doit être accepté, recompté ou imputé, avec un motif, avant la soumission."
          >
            @if (discrepanciesPage().content.length === 0) {
              <ely-empty-state icon="task_alt" title="Aucun écart" description="Toutes les lignes sont dans la tolérance." />
            } @else {
              <table class="ely-table">
                <thead>
                  <tr>
                    <th>Article</th>
                    <th class="ely-num">Système</th>
                    <th class="ely-num">Compté</th>
                    <th class="ely-num">Écart</th>
                    <th class="ely-num">Valeur</th>
                    <th>Décision</th>
                    <th>Motif</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  @for (d of discrepanciesPage().content; track d.id) {
                    <tr>
                      <td><strong>{{ d.articleName }}</strong></td>
                      <td class="ely-num">{{ d.systemQuantity ?? '—' }}</td>
                      <td class="ely-num">{{ d.finalQuantity ?? '—' }}</td>
                      <td class="ely-num">{{ d.discrepancyQuantity ?? '—' }}</td>
                      <td class="ely-num">{{ d.discrepancyValue !== null ? ((d.discrepancyValue | number: '1.0-0') + ' F') : '—' }}</td>
                      <td><ely-pill [tone]="decisionTone(d)">{{ decisionLabel(d) }}</ely-pill></td>
                      <td>
                        <div class="stock-v2-decision-inputs">
                          <input type="text" class="stock-v2-text" placeholder="Motif (obligatoire)" #reasonInput aria-label="Motif de la décision" />
                          <input type="text" class="stock-v2-text" placeholder="Magasinier imputé" #imputeInput aria-label="Magasinier imputé" />
                        </div>
                      </td>
                      <td class="stock-v2-row-actions">
                        <button type="button" class="ely-btn ely-btn--sm" (click)="decide(d, 'ACCEPT', reasonInput.value)">Accepter</button>
                        <button type="button" class="ely-btn ely-btn--sm" (click)="decide(d, 'RECOUNT', reasonInput.value)">Recompter</button>
                        <button type="button" class="ely-btn ely-btn--sm" (click)="decide(d, 'IMPUTE_STOREKEEPER', reasonInput.value, imputeInput.value)">Imputer</button>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            }
            <ely-paginator
              elyTableFooter
              [pageIndex]="discrepanciesPage().page.number"
              [pageSize]="discrepanciesPage().page.size"
              [totalElements]="discrepanciesPage().page.totalElements"
              [totalPages]="discrepanciesPage().page.totalPages"
              (pageChange)="onDiscrepanciesPage($event)"
            />
          </ely-data-table>
        }
      }
    </div>
  `,
  styles: [
    `
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-actions { display: flex; gap: 8px; }
      .stock-v2-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-row-actions { display: flex; gap: 6px; flex-wrap: wrap; }
      .stock-v2-inline-count { display: inline-flex; gap: 4px; align-items: center; }
      .stock-v2-decision-inputs { display: flex; flex-direction: column; gap: 4px; }
      .stock-v2-text {
        width: 160px; padding: 4px 6px; border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm); font-size: 12px;
      }
      .stock-v2-qty {
        width: 72px; padding: 4px 6px; border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm); font-family: var(--ely-font-mono); font-size: 12px;
      }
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
export class StockCountsPageComponent implements OnInit {
  private readonly service = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly countsPage = signal<ElyPage<StockCount>>(emptyElyPage(20));
  readonly selectedCount = signal<StockCount | null>(null);
  readonly downloading = signal<string | null>(null);
  readonly linesPage = signal<ElyPage<StockCountLine>>(emptyElyPage(50));
  readonly discrepanciesPage = signal<ElyPage<StockCountLine>>(emptyElyPage(50));
  readonly activeSummary = signal<any>(null);

  private countsPageIndex = 0;
  private countsPageSize = 20;

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    this.countsPageIndex = Number(qp.get('page') ?? 0) || 0;
    this.countsPageSize = Number(qp.get('size') ?? 20) || 20;
    const selectedId = Number(qp.get('count') ?? 0) || 0;
    this.loadCounts(this.countsPageIndex, this.countsPageSize, selectedId);
  }

  loadCounts(page: number, size = this.countsPageSize, reopenId = 0): void {
    this.countsPageIndex = page;
    this.countsPageSize = size;
    this.syncUrl();
    this.service.getCounts({ page, size }).subscribe((p) => {
      this.countsPage.set(p);
      if (reopenId) {
        const found = p.content.find((c) => c.id === reopenId);
        if (found) this.openLines(found);
      }
    });
  }

  onCountsPage(ev: ElyPageChangeEvent): void {
    this.loadCounts(ev.page, ev.size);
  }

  createCampaign(type: 'FULL' | 'CYCLE'): void {
    this.service.createCount({ type }).subscribe({
      next: (c) => {
        this.alert.showSuccess(`Campagne ${c.reference} créée.`);
        this.loadCounts(0);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Création impossible.'),
    });
  }

  /** Le rapport d'inventaire existe une fois le comptage terminé. */
  hasReport(c: StockCount): boolean {
    return c.status === 'REVIEW' || c.status === 'APPROVED' || c.status === 'POSTED';
  }

  download(c: StockCount, kind: 'sheet' | 'pdf' | 'xlsx'): void {
    const target = {
      sheet: { path: `/counts/${c.id}/count-sheet.pdf`, name: `COMPTAGE-${c.reference}.pdf` },
      pdf: { path: `/counts/${c.id}/pdf`, name: `INVENTAIRE-${c.reference}.pdf` },
      xlsx: { path: `/counts/${c.id}/report.xlsx`, name: `INVENTAIRE-${c.reference}.xlsx` },
    }[kind];
    this.downloading.set(`${c.id}:${kind}`);
    this.service.download(target.path, target.name).subscribe({
      next: () => this.downloading.set(null),
      error: () => {
        this.downloading.set(null);
        this.alert.showError('Le document n’a pas pu être téléchargé.');
      },
    });
  }

    doAction(id: number, action: string): void {
    this.service.countAction(id, action).subscribe({
      next: (updated) => {
        this.alert.showSuccess(`Campagne ${updated.reference} mise à jour (${updated.status}).`);
        this.loadCounts(this.countsPage().page.number);
        if (this.selectedCount()?.id === id) {
          this.openLines(updated);
        }
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Action impossible.'),
    });
  }

  openLines(count: StockCount, page = 0, size = 50): void {
    this.selectedCount.set(count);
    this.syncUrl();
    this.service.getCountLines(count.id, { page, size }).subscribe((p) => this.linesPage.set(p));
    this.service.getCountSummary(count.id).subscribe((s) => this.activeSummary.set(s));
    if (count.status === 'REVIEW') {
      this.loadDiscrepancies(0, this.discrepanciesPage().page.size || 50);
    } else {
      this.discrepanciesPage.set(emptyElyPage(50));
    }
  }

  onLinesPage(ev: ElyPageChangeEvent): void {
    const c = this.selectedCount();
    if (c) this.openLines(c, ev.page, ev.size);
  }

  /** Saisie possible en comptage, ou en revue pour les lignes renvoyées en recomptage. */
  canCount(line: StockCountLine): boolean {
    const status = this.selectedCount()?.status;
    return status === 'COUNTING' || (status === 'REVIEW' && line.status === 'RECOUNT_REQUIRED');
  }

  loadDiscrepancies(page: number, size: number): void {
    const c = this.selectedCount();
    if (!c) return;
    this.service.getCountDiscrepancies(c.id, { page, size }).subscribe((p) => this.discrepanciesPage.set(p));
  }

  onDiscrepanciesPage(ev: ElyPageChangeEvent): void {
    this.loadDiscrepancies(ev.page, ev.size);
  }

  decide(line: StockCountLine, decision: 'ACCEPT' | 'RECOUNT' | 'IMPUTE_STOREKEEPER', reason: string, impute?: string): void {
    if (!reason?.trim()) {
      this.alert.showError('Le motif de la décision est obligatoire.');
      return;
    }
    if (decision === 'IMPUTE_STOREKEEPER' && !impute?.trim()) {
      this.alert.showError("Indiquez le magasinier à qui l'écart est imputé.");
      return;
    }
    this.service.decideCountLine(line.countId, line.id, decision, reason.trim(), impute?.trim() || null).subscribe({
      next: () => {
        this.alert.showSuccess('Décision enregistrée.');
        const c = this.selectedCount();
        if (c) this.openLines(c, this.linesPage().page.number, this.linesPage().page.size);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Décision impossible.'),
    });
  }

  decisionLabel(line: StockCountLine): string {
    switch (line.decision) {
      case 'ACCEPT':
        return 'Accepté';
      case 'RECOUNT':
        return line.status === 'RECOUNT_REQUIRED' ? 'À recompter' : 'Recompté';
      case 'IMPUTE_STOREKEEPER':
        return 'Imputé';
      default:
        return 'À décider';
    }
  }

  decisionTone(line: StockCountLine): 'ok' | 'warn' | 'late' {
    if (!line.decision) return 'late';
    if (line.status === 'RECOUNT_REQUIRED') return 'warn';
    return 'ok';
  }

  saveLineCount(line: StockCountLine, raw: string): void {
    const qty = Number(raw);
    if (Number.isNaN(qty) || qty < 0) return;
    const round = line.secondCountRequired ? 2 : 1;
    this.service.recordLineCount(line.countId, line.id, round, qty).subscribe({
      next: () => {
        this.alert.showSuccess('Comptage enregistré.');
        const c = this.selectedCount();
        if (c) this.openLines(c, this.linesPage().page.number, this.linesPage().page.size);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur lors de la saisie.'),
    });
  }

  private syncUrl(): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        page: this.countsPageIndex || null,
        size: this.countsPageSize !== 20 ? this.countsPageSize : null,
        count: this.selectedCount()?.id ?? null,
      },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
