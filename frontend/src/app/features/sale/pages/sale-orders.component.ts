import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { ArticleOption, ClientOption, OrderRow, SaleOperationsService } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

type OrderTab = 'PENDING' | 'ACCEPTED' | 'READY' | 'SOLD' | 'CLOSED';

const TAB_STATUSES: Record<OrderTab, string[]> = {
  PENDING: ['PENDING'],
  ACCEPTED: ['ACCEPTED'],
  READY: ['READY'],
  SOLD: ['SOLD'],
  CLOSED: ['DENIED', 'CANCEL'],
};

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'En attente',
  ACCEPTED: 'Acceptée',
  READY: 'Prête',
  SOLD: 'Livrée',
  DENIED: 'Refusée',
  CANCEL: 'Annulée',
};

interface DraftLine {
  articleId: number;
  name: string;
  quantity: number;
}

/**
 * Commandes clients dans le module Ventes : En attente → Acceptée → Prête → Livrée.
 * La livraison crée la vente (distribution) ; le commercial peut demander son stock depuis la commande.
 */
@Component({
  selector: 'app-sales-orders',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent,
    ElyPaginatorComponent, ElySegmentedComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="VENTES" title="Commandes" subtitle="Commandes des clients et des commerciaux, jusqu’à la livraison qui crée la vente." icon="shopping_cart">
        <button elyHeaderActions type="button" class="sale-btn sale-btn--primary" (click)="creating.set(!creating())">
          {{ creating() ? 'Fermer' : 'Nouvelle commande' }}
        </button>
      </ely-page-header>

      @if (creating()) {
        <section class="sale-card">
          <h2>Nouvelle commande</h2>
          <label class="sale-field">Client
            <input class="sale-input" [ngModel]="clientQuery()" (ngModelChange)="onClientQuery($event)" placeholder="Nom, code ou téléphone" />
          </label>
          @for (option of clientResults(); track option.id) {
            <div class="sale-row">
              <span>{{ clientLabel(option) }} · commercial {{ option.collector || 'non affecté' }}</span>
              <button type="button" class="sale-btn" (click)="pickClient(option)">Choisir</button>
            </div>
          }
          @if (draftClient(); as c) {
            <p><strong>{{ clientLabel(c) }}</strong></p>
            <label class="sale-field">Article
              <input class="sale-input" [ngModel]="articleQuery()" (ngModelChange)="onArticleQuery($event)" placeholder="Nom commercial" />
            </label>
            @for (article of articleResults(); track article.id) {
              <div class="sale-row">
                <span>{{ article.name }} · {{ article.creditSalePrice | number: '1.0-0' }} F</span>
                <button type="button" class="sale-btn" (click)="addArticle(article)">Ajouter</button>
              </div>
            }
            @for (line of draft(); track line.articleId) {
              <div class="sale-row">
                <span>{{ line.name }}</span>
                <span class="sale-actions">
                  <input class="sale-input" type="number" min="1" [ngModel]="line.quantity" (ngModelChange)="setQty(line, $event)" />
                  <button type="button" class="sale-btn" (click)="removeLine(line)">Retirer</button>
                </span>
              </div>
            }
            <div class="sale-actions">
              <button type="button" class="sale-btn sale-btn--primary" [disabled]="draft().length === 0 || busy()" (click)="createOrder()">Enregistrer la commande</button>
            </div>
          }
        </section>
      }

      <ely-segmented ariaLabel="Origine" [options]="sources" [value]="source()" (valueChange)="onSource($event)" />
      <ely-segmented ariaLabel="Statut" [options]="tabs" [value]="tab()" (valueChange)="onTab($event)" />
      <section class="sale-card">
        <label class="sale-field">Recherche
          <input class="sale-input" [ngModel]="search()" (ngModelChange)="search.set($event)" (change)="reload(0)" placeholder="Client ou référence" />
        </label>
      </section>

      <ely-data-table title="Commandes" [subtitle]="page().page.totalElements + ' commande(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="shopping_cart" title="Aucune commande" subtitle="Changez l’onglet ou la recherche." />
        } @else {
          <table class="ely-table">
            <thead><tr><th>N°</th><th>Date</th><th>Client</th><th>Commercial</th><th>Articles</th><th>Statut</th><th class="sale-num">Montant</th><th></th></tr></thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>CMD-{{ row.id }}</td>
                  <td>{{ row.orderDate | date: 'dd/MM/yyyy' }}</td>
                  <td>{{ row.clientName }}</td>
                  <td>{{ row.commercial || '—' }}</td>
                  <td>{{ itemsLabel(row) }}</td>
                  <td>{{ statusLabel(row.status) }}</td>
                  <td class="sale-num">{{ row.totalAmount | number: '1.0-0' }}</td>
                  <td>
                    <span class="sale-actions">
                      <button type="button" class="sale-btn" (click)="pdf(row)">PDF</button>
                      @if (row.status === 'PENDING') {
                        <button type="button" class="sale-btn" (click)="setStatus(row, 'ACCEPTED')">Accepter</button>
                        <button type="button" class="sale-btn" (click)="setStatus(row, 'DENIED')">Refuser</button>
                      }
                      @if (row.status === 'ACCEPTED') {
                        @if (!row.hasStockRequest) {
                          <button type="button" class="sale-btn" (click)="requestStock(row)">Demander le stock</button>
                        }
                        <button type="button" class="sale-btn" (click)="setStatus(row, 'READY')">Marquer prête</button>
                      }
                      @if (row.status === 'ACCEPTED' || row.status === 'READY') {
                        <button type="button" class="sale-btn sale-btn--primary" (click)="deliver(row)">Livrer</button>
                        <button type="button" class="sale-btn" (click)="setStatus(row, 'CANCEL')">Annuler</button>
                      }
                    </span>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="page().page.number" [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements" [totalPages]="page().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesOrdersComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  private readonly alerts = inject(AlertService);
  readonly tabs: ElySegmentedOption<OrderTab>[] = [
    { value: 'PENDING', label: 'En attente' },
    { value: 'ACCEPTED', label: 'Acceptées' },
    { value: 'READY', label: 'Prêtes' },
    { value: 'SOLD', label: 'Livrées' },
    { value: 'CLOSED', label: 'Refusées / annulées' },
  ];
  readonly sources: ElySegmentedOption[] = [
    { value: '', label: 'Toutes' },
    { value: 'STAFF', label: 'Agence' },
    { value: 'CUSTOMER_SPACE', label: 'En ligne' },
  ];
  private readonly route = inject(ActivatedRoute);
  readonly source = signal('');
  readonly tab = signal<OrderTab>('PENDING');
  readonly search = signal('');
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly page = signal<ElyPage<OrderRow>>(emptyElyPage());

  readonly creating = signal(false);
  readonly clientQuery = signal('');
  readonly clientResults = signal<ClientOption[]>([]);
  readonly draftClient = signal<ClientOption | null>(null);
  readonly articleQuery = signal('');
  readonly articleResults = signal<ArticleOption[]>([]);
  readonly draft = signal<DraftLine[]>([]);

  ngOnInit(): void {
    this.source.set(this.route.snapshot.queryParamMap.get('source') ?? '');
    this.reload(0);
  }

  onSource(value: string): void {
    this.source.set(value);
    this.reload(0);
  }

  pdf(row: OrderRow): void {
    this.ops.orderPdf(row.id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `commande-${row.id}.pdf`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.alerts.showError('Le PDF n’a pas pu être généré.'),
    });
  }

  statusLabel(status: string): string {
    return STATUS_LABELS[status] ?? status;
  }

  itemsLabel(row: OrderRow): string {
    return row.items.map((item) => `${item.quantity} × ${item.name}`).join(', ');
  }

  clientLabel(option: ClientOption): string {
    return option.fullName || `${option.firstname ?? ''} ${option.lastname ?? ''}`.trim() || option.code || `Client ${option.id}`;
  }

  onTab(value: string): void {
    this.tab.set(value as OrderTab);
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  setStatus(row: OrderRow, status: string): void {
    this.ops.setOrderStatus([row.id], status).subscribe({
      next: () => {
        this.alerts.showSuccess(`Commande CMD-${row.id} : ${this.statusLabel(status).toLowerCase()}.`);
        this.reload(this.page().page.number);
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'Le statut n’a pas pu être modifié.'),
    });
  }

  deliver(row: OrderRow): void {
    this.ops.deliverOrder(row.id).subscribe({
      next: () => {
        this.alerts.showSuccess(`Commande CMD-${row.id} livrée : la vente est créée.`);
        this.reload(this.page().page.number);
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La livraison a été refusée.'),
    });
  }

  requestStock(row: OrderRow): void {
    this.ops.requestStockForOrders([row.id]).subscribe({
      next: () => {
        this.alerts.showSuccess('Demande de stock créée pour le commercial.');
        this.reload(this.page().page.number);
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La demande de stock n’a pas pu être créée.'),
    });
  }

  onClientQuery(value: string): void {
    this.clientQuery.set(value);
    if (!value || value.trim().length < 2) {
      this.clientResults.set([]);
      return;
    }
    this.ops.searchClients(value.trim()).subscribe({ next: (rows) => this.clientResults.set(rows) });
  }

  pickClient(option: ClientOption): void {
    this.draftClient.set(option);
    this.clientResults.set([]);
  }

  onArticleQuery(value: string): void {
    this.articleQuery.set(value);
    if (!value || value.trim().length < 2) {
      this.articleResults.set([]);
      return;
    }
    this.ops.searchArticles(value.trim()).subscribe({ next: (rows) => this.articleResults.set(rows) });
  }

  addArticle(article: ArticleOption): void {
    const existing = this.draft().find((line) => line.articleId === article.id);
    if (existing) {
      this.setQty(existing, existing.quantity + 1);
      return;
    }
    this.draft.set([...this.draft(), { articleId: article.id, name: article.name, quantity: 1 }]);
  }

  setQty(line: DraftLine, quantity: number): void {
    const qty = Math.max(1, Number(quantity) || 1);
    this.draft.set(this.draft().map((row) => (row.articleId === line.articleId ? { ...row, quantity: qty } : row)));
  }

  removeLine(line: DraftLine): void {
    this.draft.set(this.draft().filter((row) => row.articleId !== line.articleId));
  }

  createOrder(): void {
    const client = this.draftClient();
    if (!client) {
      return;
    }
    this.busy.set(true);
    this.ops.createOrder(client.id, this.draft().map((line) => ({ articleId: line.articleId, quantity: line.quantity }))).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Commande enregistrée.');
        this.creating.set(false);
        this.draft.set([]);
        this.draftClient.set(null);
        this.clientQuery.set('');
        this.tab.set('PENDING');
        this.reload(0);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(err?.error?.message || 'La commande n’a pas pu être enregistrée.');
      },
    });
  }

  reload(page: number, size = this.page().page.size || 20): void {
    this.loading.set(true);
    this.ops.orders(TAB_STATUSES[this.tab()], page, size, this.search().trim() || undefined, this.source() || undefined).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
