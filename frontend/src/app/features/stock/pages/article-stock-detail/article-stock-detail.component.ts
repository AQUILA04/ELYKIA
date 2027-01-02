import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { LedgerEntry, StockV2Service } from '../../services/stock-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-article-stock-detail',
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
        surtitle="FICHE STOCK ARTICLE"
        [title]="detail()?.position?.articleName || ('Article #' + articleId())"
        [subtitle]="detail()?.lotConsistency ? 'Cohérence lots FIFO = stock physique vérifiée' : 'Écart détecté entre lots FIFO et position'"
        icon="inventory"
      />

      <section class="stock-v2-kpis">
        <ely-kpi-card label="En stock" [value]="'' + (detail()?.position?.onHand ?? 0)" tone="primary" />
        <ely-kpi-card label="Disponible" [value]="'' + (detail()?.position?.available ?? 0)" tone="ok" />
        <ely-kpi-card label="Réservé" [value]="'' + (detail()?.position?.reserved ?? 0)" tone="accent" />
        <ely-kpi-card
          label="Valeur FIFO"
          [value]="((detail()?.position?.fifoValue ?? 0) | number: '1.0-0') + ' F'"
          tone="primary"
        />
      </section>

      <div class="stock-v2-tabs">
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="activeTab() === 'agencies'" (click)="activeTab.set('agencies')">
          Par agence ({{ agencyPositions().length }})
        </button>
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="activeTab() === 'lots'" (click)="loadLots(0)">
          Lots FIFO
        </button>
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="activeTab() === 'ledger'" (click)="loadLedger(0)">
          Mouvements
        </button>
      </div>

      @if (activeTab() === 'agencies') {
        <ely-data-table title="Positions par agence">
          @if (agencyPositions().length === 0) {
            <ely-empty-state icon="store" title="Aucune position enregistrée" />
          } @else {
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Agence</th>
                  <th class="ely-num">En stock</th>
                  <th class="ely-num">Réservé</th>
                  <th class="ely-num">Disponible</th>
                  <th class="ely-num">Transit</th>
                  <th>État</th>
                </tr>
              </thead>
              <tbody>
                @for (row of agencyPositions(); track row.agencyId) {
                  <tr>
                    <td><strong>{{ row.agencyName }}</strong></td>
                    <td class="ely-num">{{ row.position.onHand }}</td>
                    <td class="ely-num">{{ row.position.reserved }}</td>
                    <td class="ely-num">{{ row.position.available }}</td>
                    <td class="ely-num">{{ row.position.inTransit }}</td>
                    <td><ely-pill tone="info" >{{ row.position.stockState | statusFr }}</ely-pill></td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </ely-data-table>
      }

      @if (activeTab() === 'lots') {
        <ely-data-table title="Lots FIFO de l'agence">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code lot</th>
                <th>Date d'entrée</th>
                <th>Origine</th>
                <th class="ely-num">Initial</th>
                <th class="ely-num">Restant</th>
                <th class="ely-num">Coût unitaire</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              @for (lot of lotsPage().content; track lot.id) {
                <tr>
                  <td><code>{{ lot.lotCode }}</code></td>
                  <td>{{ lot.entryDate }}</td>
                  <td>{{ lot.sourceType }}</td>
                  <td class="ely-num">{{ lot.quantityInitial }}</td>
                  <td class="ely-num"><strong>{{ lot.quantityRemaining }}</strong></td>
                  <td class="ely-num">{{ lot.unitPurchasePrice | number: '1.0-0' }} F</td>
                  <td><ely-pill [tone]="lot.status === 'OPEN' ? 'ok' : 'info'" >{{ lot.status | statusFr }}</ely-pill></td>
                </tr>
              }
            </tbody>
          </table>
          <ely-paginator
            elyTableFooter
            [pageIndex]="lotsPage().page.number"
            [pageSize]="lotsPage().page.size"
            [totalElements]="lotsPage().page.totalElements"
            [totalPages]="lotsPage().page.totalPages"
            (pageChange)="onLotsPage($event)"
          />
        </ely-data-table>
      }

      @if (activeTab() === 'ledger') {
        <ely-data-table title="Journal des mouvements de l'article">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Type</th>
                <th class="ely-num">Variation</th>
                <th class="ely-num">Avant → Après</th>
                <th>Document</th>
                <th>Auteur</th>
              </tr>
            </thead>
            <tbody>
              @for (e of ledgerPage().content; track e.id) {
                <tr>
                  <td>{{ e.occurredAt | date: 'dd/MM/yyyy HH:mm' }}</td>
                  <td><ely-pill [tone]="e.quantityDelta >= 0 ? 'ok' : 'warn'">{{ e.movementType }}</ely-pill></td>
                  <td class="ely-num">{{ e.quantityDelta > 0 ? '+' + e.quantityDelta : e.quantityDelta }}</td>
                  <td class="ely-num">{{ e.onHandBefore }} → {{ e.onHandAfter }}</td>
                  <td>{{ e.referenceCode || e.documentType || '—' }}</td>
                  <td>{{ e.performedBy || '—' }}</td>
                </tr>
              }
            </tbody>
          </table>
          <ely-paginator
            elyTableFooter
            [pageIndex]="ledgerPage().page.number"
            [pageSize]="ledgerPage().page.size"
            [totalElements]="ledgerPage().page.totalElements"
            [totalPages]="ledgerPage().page.totalPages"
            (pageChange)="onLedgerPage($event)"
          />
        </ely-data-table>
      }
    </div>
  `,
  styles: [
    `
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-tabs { display: flex; gap: 8px; }
      .stock-v2-tab {
        padding: 7px 14px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card); color: var(--ely-text-muted); font-size: 12px; font-weight: 600; cursor: pointer;
      }
      .stock-v2-tab--active {
        background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
    `,
  ],
})
export class ArticleStockDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly service = inject(StockV2Service);

  readonly articleId = signal(0);
  readonly activeTab = signal<'agencies' | 'lots' | 'ledger'>('agencies');
  readonly detail = signal<any>(null);
  readonly agencyPositions = signal<any[]>([]);
  readonly lotsPage = signal<ElyPage<any>>(emptyElyPage(20));
  readonly ledgerPage = signal<ElyPage<LedgerEntry>>(emptyElyPage(20));

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('articleId'));
    this.articleId.set(id);
    if (id) {
      this.service.getArticleStock(id).subscribe((d) => this.detail.set(d));
      this.service.getArticlePositions(id).subscribe((p) => this.agencyPositions.set(p));
    }
  }

  loadLots(page = 0, size = 20): void {
    this.activeTab.set('lots');
    this.service.getArticleLots(this.articleId(), page, size).subscribe((p) => this.lotsPage.set(p));
  }

  onLotsPage(ev: ElyPageChangeEvent): void {
    this.loadLots(ev.page, ev.size);
  }

  loadLedger(page = 0, size = 20): void {
    this.activeTab.set('ledger');
    this.service.getLedger({ articleId: this.articleId(), page, size }).subscribe((p) => this.ledgerPage.set(p));
  }

  onLedgerPage(ev: ElyPageChangeEvent): void {
    this.loadLedger(ev.page, ev.size);
  }
}
