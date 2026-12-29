import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  ClientAdhesionView,
  ClientOption,
  CommercialStockLine,
  SaleOperationsService,
} from '../sale-operations.service';
import { SaleSettings, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';
import { ArticleSubstitutePickerComponent } from '@shared/components/article-substitute-picker/article-substitute-picker.component';
import { ArticleSubstituteOption } from '@shared/service/article-substitute.service';
import { ItemService } from '@features/article/service/item.service';
import { ClientService } from '@features/client/service/client.service';
import { AuthService } from '@features/auth/service/auth.service';
import { forkJoin } from 'rxjs';

interface CartLine {
  articleId: number;
  name: string;
  unitPrice: number;
  quantity: number;
  available: number;
  substitutedFromArticleId?: number | null;
}

const PURPOSE_LABELS: Record<string, string> = { PERSONAL: 'Personnel', BUSINESS: 'Business', EVENT: 'Événement' };
const MAX_DAYS = 30;

/**
 * Vente à crédit sur le web : le commercial du client vend depuis son stock (stock continu),
 * au prix du stock, mise au moins égale au reste ÷ 30 jours. Même service que le mobile.
 */
@Component({
  selector: 'app-sales-new',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ArticleSubstitutePickerComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="Nouvelle vente à crédit"
        subtitle="Vente depuis le stock du commercial du client. Le prix vient du stock ; la mise couvre le reste en 30 jours au plus."
        icon="add_shopping_cart"
      />

      @if (settings()?.distributionOrderOnly) {
        <section class="sale-card">
          <strong>La distribution directe est désactivée.</strong>
          <p>Créez une commande pour le client, puis livrez-la depuis les commandes.</p>
          <a class="sale-btn sale-btn--primary" routerLink="/sales/orders">Ouvrir les commandes</a>
        </section>
      } @else {
        <section class="sale-card">
          <label class="sale-field">
            Client (actifs uniquement)
            <input class="sale-input" [ngModel]="clientQuery()" (ngModelChange)="onClientQuery($event)" placeholder="Nom, code ou téléphone" />
          </label>
          <p class="sale-muted">
            Client dormant absent ? <a routerLink="/client/list">Ouvrir la liste Clients</a> pour le renouveler avant la vente.
          </p>
          @for (option of clientResults(); track option.id) {
            <div class="sale-row">
              <span>{{ label(option) }} · {{ option.phone || '—' }} · commercial {{ option.collector || 'non affecté' }}</span>
              <button type="button" class="sale-btn" (click)="pickClient(option)">Choisir</button>
            </div>
          }
          @if (client(); as c) {
            <p><strong>{{ label(c) }}</strong> · commercial <strong>{{ c.collector || 'non affecté' }}</strong></p>
            <div class="sale-form">
              <label>
                Objet du crédit
                <select class="sale-input" [ngModel]="purpose()" (ngModelChange)="purpose.set($event)">
                  @for (adhesion of adhesions(); track adhesion.adhesionType) {
                    <option [value]="adhesion.adhesionType">
                      {{ purposeLabel(adhesion.adhesionType) }} · plafond {{ adhesion.creditCeiling | number: '1.0-0' }} F
                    </option>
                  }
                  @if (adhesions().length === 0) {
                    <option value="PERSONAL">Personnel</option>
                  }
                </select>
              </label>
            </div>
          }
        </section>

        @if (client()) {
          <ely-data-table title="Stock du commercial" [subtitle]="stock().length + ' article(s) vendable(s)'">
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Article</th>
                  <th class="sale-num">Prix</th>
                  <th class="sale-num">Disponible</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                @for (line of stock(); track line.articleId) {
                  <tr>
                    <td>{{ line.commercialName || line.articleName }}</td>
                    <td class="sale-num">{{ line.creditSalePrice | number: '1.0-0' }}</td>
                    <td class="sale-num">{{ line.quantityRemaining }}</td>
                    <td><button type="button" class="sale-btn" (click)="add(line)">Ajouter</button></td>
                  </tr>
                  @if (line.quantityRemaining < 1) {
                    <tr>
                      <td colspan="4">
                        <app-article-substitute-picker
                          [articleId]="line.articleId"
                          channel="CREDIT"
                          [commercial]="client()?.collector"
                          [requestedQuantity]="1"
                          priceMode="CREDIT"
                          (selectSubstitute)="addSubstitute(line, $event)">
                        </app-article-substitute-picker>
                      </td>
                    </tr>
                  }
                }
              </tbody>
            </table>
          </ely-data-table>

          <ely-data-table title="Panier" [subtitle]="(total() | number: '1.0-0') + ' F'">
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Article</th>
                  <th class="sale-num">Qté</th>
                  <th class="sale-num">Montant</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                @for (line of cart(); track line.articleId) {
                  <tr>
                    <td>{{ line.name }}</td>
                    <td class="sale-num">
                      <input class="sale-input" type="number" min="1" [max]="line.available" [ngModel]="line.quantity" (ngModelChange)="setQty(line, $event)" />
                    </td>
                    <td class="sale-num">{{ line.unitPrice * line.quantity | number: '1.0-0' }}</td>
                    <td><button type="button" class="sale-btn" (click)="remove(line)">Retirer</button></td>
                  </tr>
                }
              </tbody>
            </table>
          </ely-data-table>

          <section class="sale-card">
            <div class="sale-form">
              <label>
                Acompte (F)
                <input class="sale-input" type="number" min="0" [ngModel]="advance()" (ngModelChange)="advance.set(+$event || 0)" />
              </label>
            </div>
            <p class="sale-muted">
              Reste {{ remaining() | number: '1.0-0' }} F · mise journalière d’au moins {{ stakeEstimate() | number: '1.0-0' }} F
              (reste ÷ 30, arrondi aux 25 F, 200 F minimum), calculée par le serveur. Une mise plus forte se règle ensuite sur la fiche.
            </p>
            <div class="sale-actions">
              <button type="button" class="sale-btn sale-btn--primary" [disabled]="saving() || cart().length === 0" (click)="submit()">
                {{ saving() ? 'Enregistrement…' : 'Enregistrer la vente' }}
              </button>
            </div>
          </section>
        }
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesNewComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  private readonly router = inject(Router);
  private readonly articles = inject(ItemService);
  private readonly clients = inject(ClientService);
  private readonly auth = inject(AuthService);

  readonly settings = signal<SaleSettings | null>(null);
  readonly clientQuery = signal('');
  readonly clientResults = signal<ClientOption[]>([]);
  readonly client = signal<ClientOption | null>(null);
  readonly adhesions = signal<ClientAdhesionView[]>([]);
  readonly purpose = signal<'PERSONAL' | 'BUSINESS' | 'EVENT'>('PERSONAL');
  readonly stock = signal<CommercialStockLine[]>([]);
  readonly cart = signal<CartLine[]>([]);
  readonly advance = signal(0);
  readonly saving = signal(false);

  readonly total = computed(() => this.cart().reduce((sum, line) => sum + line.unitPrice * line.quantity, 0));
  readonly remaining = computed(() => Math.max(0, this.total() - this.advance()));
  readonly stakeEstimate = computed(() => {
    const raw = this.remaining() / MAX_DAYS;
    return raw <= 0 ? 0 : raw < 200 ? 200 : Math.ceil(raw / 25) * 25;
  });

  ngOnInit(): void {
    this.sales.settings().subscribe({ next: (value) => this.settings.set(value) });
  }

  label(option: ClientOption): string {
    return option.fullName || `${option.firstname ?? ''} ${option.lastname ?? ''}`.trim() || option.code || `Client ${option.id}`;
  }

  purposeLabel(value: string): string {
    return PURPOSE_LABELS[value] ?? value;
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
    this.client.set(option);
    this.clientResults.set([]);
    this.cart.set([]);
    this.ops.clientAdhesions(option.id).subscribe({
      next: (rows) => {
        const active = rows.filter((row) => row.status === 'ACTIVE');
        this.adhesions.set(active);
        this.purpose.set(active[0]?.adhesionType ?? 'PERSONAL');
      },
      error: () => this.adhesions.set([]),
    });
    if (!option.collector) {
      this.stock.set([]);
      this.alerts.showError('Ce client n’a pas de commercial : affectez-le avant de vendre.');
      return;
    }
    const username = this.auth.getUsername();
    this.clients.getClientCommercialAssignments(option.id).subscribe({
      next: (rows) => {
        const mine = rows.find((row) =>
          row.activityType === 'CREDIT' && username && row.commercialUsername.toLowerCase() === username.toLowerCase());
        if (mine?.status === 'INACTIVE') {
          this.client.set(null);
          this.stock.set([]);
          this.alerts.showError('Ce dossier est en consultation seule. Aucune nouvelle vente n’est possible.');
        }
      },
    });
    forkJoin({
      rows: this.ops.commercialStock(option.collector),
      catalog: this.articles.getEnabledArticlesPage(0, 500),
    }).subscribe({
      next: ({ rows, catalog }) => {
        const names = new Map<number, string>();
        for (const article of catalog?.data?.content ?? []) {
          names.set(article.id, article.commercialName || article.name);
        }
        this.stock.set(rows.map((row) => ({
          ...row,
          articleName: names.get(row.articleId) || row.articleName,
          commercialName: names.get(row.articleId) || row.commercialName,
        })));
      },
      error: () => this.stock.set([]),
    });
  }

  add(line: CommercialStockLine): void {
    const existing = this.cart().find((row) => row.articleId === line.articleId);
    if (existing) {
      this.setQty(existing, existing.quantity + 1);
      return;
    }
    this.cart.set([...this.cart(), {
      articleId: line.articleId,
      name: line.commercialName || line.articleName,
      unitPrice: line.creditSalePrice,
      quantity: 1,
      available: line.quantityRemaining,
    }]);
  }

  addSubstitute(original: CommercialStockLine, substitute: ArticleSubstituteOption): void {
    const existing = this.cart().find((row) => row.articleId === substitute.articleId);
    if (existing) {
      this.setQty(existing, existing.quantity + 1);
      return;
    }
    this.cart.set([...this.cart(), {
      articleId: substitute.articleId,
      name: substitute.commercialName || substitute.name,
      unitPrice: substitute.creditSalePrice ?? substitute.sellingPrice ?? original.creditSalePrice,
      quantity: 1,
      available: substitute.availableQuantity,
      substitutedFromArticleId: original.articleId,
    }]);
  }

  setQty(line: CartLine, quantity: number): void {
    const qty = Math.min(line.available, Math.max(1, Number(quantity) || 1));
    this.cart.set(this.cart().map((row) => (row.articleId === line.articleId ? { ...row, quantity: qty } : row)));
  }

  remove(line: CartLine): void {
    this.cart.set(this.cart().filter((row) => row.articleId !== line.articleId));
  }

  submit(): void {
    const client = this.client();
    if (!client) {
      return;
    }
    this.saving.set(true);
    this.ops.distribute({
      clientId: client.id,
      advance: this.advance(),
      creditPurpose: this.purpose(),
      reference: `WEB-${client.id}-${Date.now()}`,
      articles: { articleEntries: this.cart().map((line) => ({ articleId: line.articleId, quantity: line.quantity, substitutedFromArticleId: line.substitutedFromArticleId ?? null })) },
    }).subscribe({
      next: (sale) => {
        this.saving.set(false);
        this.alerts.showSuccess(`Vente ${sale.reference} enregistrée.`);
        this.router.navigate(['/sales', sale.id]);
      },
      error: (err) => {
        this.saving.set(false);
        this.alerts.showError(err?.error?.message || 'La vente n’a pas pu être enregistrée.');
      },
    });
  }
}
