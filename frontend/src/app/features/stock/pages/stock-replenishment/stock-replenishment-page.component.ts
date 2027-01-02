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
import { PurchaseOrder, ReplenishmentSuggestion, StockV2Service } from '../../services/stock-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-stock-replenishment-page',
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
        surtitle="STOCK & LOGISTIQUE"
        title="Réapprovisionnement"
        subtitle="Suggestions calculées sur les seuils par agence, le transit et les reliquats, et suivi des bons de commande fournisseur."
        icon="shopping_cart"
      >
        <div elyHeaderActions>
          <button type="button" class="ely-btn ely-btn--primary" (click)="refresh()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="Suggestions actives" [value]="'' + (sugSummary()?.suggestionCount ?? 0)" tone="primary" />
        <ely-kpi-card label="Articles en rupture" [value]="'' + (sugSummary()?.outOfStockCount ?? 0)" tone="late" />
        <ely-kpi-card
          label="Valeur à commander"
          [value]="((sugSummary()?.estimatedTotalValue ?? 0) | number: '1.0-0') + ' F'"
          tone="accent"
        />
        <ely-kpi-card
          label="Commandé non reçu"
          [value]="((poKpis()?.pendingOrderedValue ?? 0) | number: '1.0-0') + ' F'"
          tone="ok"
        />
      </section>

      <div class="stock-v2-tabs">
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="tab() === 'suggestions'" (click)="selectTab('suggestions')">
          Suggestions de commande
        </button>
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="tab() === 'orders'" (click)="selectTab('orders')">
          Bons de commande ({{ ordersPage().page.totalElements }})
        </button>
      </div>

      @if (tab() === 'suggestions') {
        <ely-data-table title="Suggestions de réapprovisionnement" [subtitle]="suggestionsPage().page.totalElements + ' article(s)'">
          @if (suggestionsPage().content.length === 0) {
            <ely-empty-state icon="check_circle" title="Aucune suggestion de réapprovisionnement" description="Tous les articles sont au-dessus de leur point de commande." />
          } @else {
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Article</th>
                  <th class="ely-num">Disponible</th>
                  <th class="ely-num">En transit</th>
                  <th class="ely-num">Commandé</th>
                  <th class="ely-num">Point cmd.</th>
                  <th class="ely-num">À commander</th>
                  <th class="ely-num">Estimation</th>
                  <th>Motif</th>
                </tr>
              </thead>
              <tbody>
                @for (s of suggestionsPage().content; track s.articleId) {
                  <tr>
                    <td>
                      <strong>{{ s.articleName }}</strong>
                      @if (s.transferHint) {
                        <div class="stock-v2-hint">{{ s.transferHint }}</div>
                      }
                    </td>
                    <td class="ely-num">{{ s.available }}</td>
                    <td class="ely-num">{{ s.inTransit }}</td>
                    <td class="ely-num">{{ s.pendingOrdered }}</td>
                    <td class="ely-num">{{ s.reorderPoint }}</td>
                    <td class="ely-num"><strong>{{ s.suggestedQuantity }}</strong></td>
                    <td class="ely-num">{{ s.estimatedTotal | number: '1.0-0' }} F</td>
                    <td><ely-pill [tone]="s.reason === 'OUT_OF_STOCK' ? 'late' : 'warn'" >{{ s.reason }}</ely-pill></td>
                  </tr>
                }
              </tbody>
            </table>
          }
          <ely-paginator
            elyTableFooter
            [pageIndex]="suggestionsPage().page.number"
            [pageSize]="suggestionsPage().page.size"
            [totalElements]="suggestionsPage().page.totalElements"
            [totalPages]="suggestionsPage().page.totalPages"
            (pageChange)="onSuggestionsPage($event)"
          />
        </ely-data-table>
      }

      @if (tab() === 'orders') {
        <ely-data-table title="Bons de commande fournisseur">
          @if (ordersPage().content.length === 0) {
            <ely-empty-state icon="description" title="Aucun bon de commande" />
          } @else {
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Référence</th>
                  <th>Fournisseur</th>
                  <th>Date</th>
                  <th class="ely-num">Montant</th>
                  <th>Statut</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (po of ordersPage().content; track po.id) {
                  <tr>
                    <td><code>{{ po.reference }}</code></td>
                    <td>{{ po.supplier?.name || '—' }}</td>
                    <td>{{ po.orderDate }}</td>
                    <td class="ely-num">{{ po.totalAmount | number: '1.0-0' }} F</td>
                    <td><ely-pill tone="info" >{{ po.status | statusFr }}</ely-pill></td>
                    <td class="stock-v2-row-actions">
                      @if (po.status === 'DRAFT') {
                        <button type="button" class="ely-btn ely-btn--sm" (click)="transition(po.id, 'submit')">Soumettre</button>
                        <button type="button" class="ely-btn ely-btn--sm" (click)="transition(po.id, 'send')">Envoyer</button>
                      }
                      @if (po.status === 'SUBMITTED') {
                        <button type="button" class="ely-btn ely-btn--sm" (click)="transition(po.id, 'approve')">Approuver</button>
                      }
                      @if (po.status === 'APPROVED') {
                        <button type="button" class="ely-btn ely-btn--sm" (click)="transition(po.id, 'send')">Envoyer</button>
                      }
                      @if (po.status === 'APPROVED' || po.status === 'SENT' || po.status === 'PARTIALLY_RECEIVED') {
                        <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="receive(po)">Réceptionner</button>
                      }
                      @if (po.status === 'SENT' || po.status === 'PARTIALLY_RECEIVED' || po.status === 'RECEIVED') {
                        <button type="button" class="ely-btn ely-btn--sm" (click)="transition(po.id, 'close')">Solder</button>
                      }
                      <button
                        type="button"
                        class="ely-btn ely-btn--sm"
                        [disabled]="downloadingId() === po.id"
                        (click)="downloadPdf(po)"
                        title="Bon de commande fournisseur (PDF)"
                      >
                        {{ downloadingId() === po.id ? 'PDF…' : 'PDF' }}
                      </button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          }
          <ely-paginator
            elyTableFooter
            [pageIndex]="ordersPage().page.number"
            [pageSize]="ordersPage().page.size"
            [totalElements]="ordersPage().page.totalElements"
            [totalPages]="ordersPage().page.totalPages"
            (pageChange)="onOrdersPage($event)"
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
      .stock-v2-hint { font-size: 11px; color: var(--ely-status-warn); margin-top: 2px; }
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
export class StockReplenishmentPageComponent implements OnInit {
  private readonly service = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly tab = signal<'suggestions' | 'orders'>('suggestions');
  readonly suggestionsPage = signal<ElyPage<ReplenishmentSuggestion>>(emptyElyPage(20));
  readonly sugSummary = signal<any>(null);
  readonly ordersPage = signal<ElyPage<PurchaseOrder>>(emptyElyPage(20));
  readonly downloadingId = signal<number | null>(null);
  readonly poKpis = signal<any>(null);

  ngOnInit(): void {
    this.tab.set(this.route.snapshot.queryParamMap.get('tab') === 'orders' ? 'orders' : 'suggestions');
    this.loadSuggestions(readIntParam(this.route, 'spage', 0));
    this.loadOrders(readIntParam(this.route, 'opage', 0));
    this.loadKpis();
  }

  selectTab(tab: 'suggestions' | 'orders'): void {
    this.tab.set(tab);
    this.syncUrl();
  }

  refresh(): void {
    this.loadSuggestions(0);
    this.loadOrders(0);
    this.loadKpis();
  }

  private loadKpis(): void {
    this.service.getSuggestionsSummary().subscribe((s) => this.sugSummary.set(s));
    this.service.getPurchaseOrderKpis().subscribe((k) => this.poKpis.set(k));
  }

  private syncUrl(): void {
    writeListState(this.router, this.route, {
      tab: this.tab() === 'orders' ? 'orders' : null,
      spage: this.suggestionsPage().page.number || null,
      opage: this.ordersPage().page.number || null,
    });
  }

  loadSuggestions(page: number, size = 20): void {
    this.service.getSuggestions({ page, size }).subscribe((p) => {
      this.suggestionsPage.set(p);
      this.syncUrl();
    });
  }

  onSuggestionsPage(ev: ElyPageChangeEvent): void {
    this.loadSuggestions(ev.page, ev.size);
  }

  loadOrders(page: number, size = 20): void {
    this.service.getPurchaseOrders({ page, size }).subscribe((p) => {
      this.ordersPage.set(p);
      this.syncUrl();
    });
  }

  onOrdersPage(ev: ElyPageChangeEvent): void {
    this.loadOrders(ev.page, ev.size);
  }

  downloadPdf(po: PurchaseOrder): void {
    this.downloadingId.set(po.id);
    this.service.download(`/purchase-orders/${po.id}/pdf`, `BC-${po.reference}.pdf`).subscribe({
      next: () => this.downloadingId.set(null),
      error: () => {
        this.downloadingId.set(null);
        this.alert.showError('Le bon de commande n’a pas pu être téléchargé.');
      },
    });
  }

    /** Ouvre l'écran de réception avec ce bon présélectionné (les reliquats sont préremplis à la création). */
    receive(po: PurchaseOrder): void {
    this.router.navigate(['/stock/receptions'], { queryParams: { fromPo: po.id } });
  }

    transition(id: number, action: string): void {
    this.service.transitionPurchaseOrder(id, action).subscribe({
      next: () => {
        this.alert.showSuccess('Bon de commande mis à jour.');
        this.loadOrders(this.ordersPage().page.number);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Transition impossible.'),
    });
  }
}
