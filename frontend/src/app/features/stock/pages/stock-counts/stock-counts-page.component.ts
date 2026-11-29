import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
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

@Component({
  selector: 'app-stock-counts-page',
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
                  <td><ely-pill [tone]="c.status === 'POSTED' ? 'ok' : 'info'" >{{ c.status }}</ely-pill></td>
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
                  <td class="ely-num">{{ line.discrepancyQuantity !== null ? line.discrepancyQuantity : '—' }}</td>
                  <td><ely-pill [tone]="line.secondCountRequired ? 'late' : 'info'" >{{ line.status }}</ely-pill></td>
                  <td>
                    @if (selectedCount()!.status === 'COUNTING') {
                      <div class="stock-v2-inline-count">
                        <input
                          type="number"
                          min="0"
                          class="stock-v2-qty"
                          [value]="'' + (line.firstCountQuantity ?? '')"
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

  readonly countsPage = signal<ElyPage<StockCount>>(emptyElyPage(20));
  readonly selectedCount = signal<StockCount | null>(null);
  readonly linesPage = signal<ElyPage<StockCountLine>>(emptyElyPage(50));
  readonly activeSummary = signal<any>(null);

  ngOnInit(): void {
    this.loadCounts(0);
  }

  loadCounts(page: number, size = 20): void {
    this.service.getCounts({ page, size }).subscribe((p) => this.countsPage.set(p));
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
    this.service.getCountLines(count.id, { page, size }).subscribe((p) => this.linesPage.set(p));
    this.service.getCountSummary(count.id).subscribe((s) => this.activeSummary.set(s));
  }

  onLinesPage(ev: ElyPageChangeEvent): void {
    const c = this.selectedCount();
    if (c) this.openLines(c, ev.page, ev.size);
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
}
