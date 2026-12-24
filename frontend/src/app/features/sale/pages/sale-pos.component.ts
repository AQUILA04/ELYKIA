import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { NgxPermissionsService } from 'ngx-permissions';
import { ElyDataTableComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  PAYMENT_MODE_LABELS,
  PaymentMode,
  PosArticle,
  PosSaleResult,
  SaleSettings,
  SalesService,
} from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';
import { ArticleSubstitutePickerComponent } from '@shared/components/article-substitute-picker/article-substitute-picker.component';
import { ArticleSubstituteOption } from '@shared/service/article-substitute.service';

interface CartLine {
  articleId: number;
  name: string;
  unitPrice: number;
  quantity: number;
  available: number;
  substitutedFromArticleId?: number | null;
}

interface PaymentLine {
  mode: PaymentMode;
  amount: number;
  reference: string;
}

const CASH_SALE_DISCOUNT = 'ROLE_CASH_SALE_DISCOUNT';

@Component({
  selector: 'app-sales-pos',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ArticleSubstitutePickerComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="CAISSE"
        title="Point de vente"
        subtitle="Vente comptant au magasin : client de la fiche ou client de passage, espèces, Flooz et Mixx by Yas."
        icon="point_of_sale"
      >
        <a elyHeaderActions class="sale-btn" routerLink="/sales/pos/sessions">Sessions</a>
      </ely-page-header>

      <section class="sale-card">
        <div class="sale-form">
          <label>
            N° de fiche client
            <input class="sale-input" type="number" min="1" [(ngModel)]="clientId" placeholder="Laisser vide pour un client de passage" />
          </label>
          <label>
            Client de passage
            <input class="sale-input" [(ngModel)]="customerName" placeholder="Nom affiché sur le ticket" />
          </label>
          <label>
            Téléphone
            <input class="sale-input" [(ngModel)]="customerPhone" inputmode="tel" />
          </label>
        </div>
        <label class="sale-field">
          Article
          <input class="sale-input" [ngModel]="query()" (ngModelChange)="onQuery($event)" placeholder="Nom commercial" />
        </label>
        @for (article of results(); track article.id) {
          <div class="sale-row">
            <span>{{ article.name }} · {{ article.unitPrice | number: '1.0-0' }} F · dispo {{ article.availableQuantity }}</span>
            <button type="button" class="sale-btn" (click)="add(article)">Ajouter</button>
          </div>
          @if (article.availableQuantity < 1) {
            <app-article-substitute-picker
              [articleId]="article.id"
              channel="WAREHOUSE"
              [requestedQuantity]="1"
              priceMode="CASH"
              (selectSubstitute)="addSubstitute(article, $event)">
            </app-article-substitute-picker>
          }
        }
      </section>

      <ely-data-table title="Panier" [subtitle]="net() + ' F à encaisser'">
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
                  <input class="sale-input" type="number" min="1" [ngModel]="line.quantity" (ngModelChange)="setQty(line, $event)" />
                </td>
                <td class="sale-num">{{ line.unitPrice * line.quantity | number: '1.0-0' }}</td>
                <td><button type="button" class="sale-btn" (click)="remove(line)">Retirer</button></td>
              </tr>
            }
          </tbody>
        </table>
      </ely-data-table>

      @if (canDiscount()) {
        <section class="sale-card">
          <h2>Remise caisse</h2>
          <div class="sale-form">
            <label>
              Remise (F)
              <input class="sale-input" type="number" min="0" [(ngModel)]="discount" />
            </label>
            <label>
              Motif (obligatoire)
              <input class="sale-input" [(ngModel)]="discountReason" placeholder="Client fidèle, article exposé…" />
            </label>
          </div>
          <p class="sale-muted">
            Plafond {{ settings()?.discountMaxPercent ?? 10 }} % par ligne, répartie au prorata des lignes ; le prix net reste
            au moins égal au coût d'achat. Le chiffre d'affaires est enregistré net de remise.
          </p>
        </section>
      }

      <section class="sale-card">
        <h2>Paiement</h2>
        @for (payment of payments(); track $index) {
          <div class="sale-form">
            <label>
              Mode
              <select class="sale-input" [ngModel]="payment.mode" (ngModelChange)="setPayment($index, { mode: $event })">
                @for (mode of modes(); track mode) {
                  <option [value]="mode">{{ label(mode) }}</option>
                }
              </select>
            </label>
            <label>
              Montant (F)
              <input class="sale-input" type="number" min="0" [ngModel]="payment.amount" (ngModelChange)="setPayment($index, { amount: $event })" />
            </label>
            @if (payment.mode !== 'CASH') {
              <label>
                Référence de transaction
                <input class="sale-input" [ngModel]="payment.reference" (ngModelChange)="setPayment($index, { reference: $event })" />
              </label>
            }
          </div>
        }
        <div class="sale-actions">
          @if (settings()?.mixedPaymentAllowed !== false) {
            <button type="button" class="sale-btn" (click)="addPayment()">Ajouter un mode</button>
          }
          <button type="button" class="sale-btn sale-btn--primary" [disabled]="saving()" (click)="sell()">
            {{ saving() ? 'Enregistrement…' : 'Encaisser' }}
          </button>
        </div>
      </section>

      @if (ticket(); as sale) {
        <section class="sale-card">
          <strong>Ticket {{ sale.reference }}</strong>
          <p>{{ sale.clientName }} · {{ sale.totalAmount | number: '1.0-0' }} F</p>
          <p class="sale-muted">Remise magasin en attente : le magasinier la remet depuis « Remises magasin ».</p>
          <p class="sale-code">vérif. reçu Elykia {{ sale.authenticityCode }}</p>
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesPosComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  private readonly permissions = inject(NgxPermissionsService);

  clientId: number | null = null;
  customerName = '';
  customerPhone = '';
  discount = 0;
  discountReason = '';

  readonly query = signal('');
  readonly results = signal<PosArticle[]>([]);
  readonly cart = signal<CartLine[]>([]);
  readonly payments = signal<PaymentLine[]>([{ mode: 'CASH', amount: 0, reference: '' }]);
  readonly modes = signal<PaymentMode[]>(['CASH', 'FLOOZ', 'MIXX_BY_YAS']);
  readonly settings = signal<SaleSettings | null>(null);
  readonly canDiscount = signal(false);
  readonly saving = signal(false);
  readonly ticket = signal<PosSaleResult | null>(null);

  ngOnInit(): void {
    this.permissions.hasPermission(CASH_SALE_DISCOUNT).then((allowed) => this.canDiscount.set(allowed));
    this.sales.settings().subscribe({
      next: (settings) => {
        this.settings.set(settings);
        if (settings.paymentModes?.length) {
          this.modes.set(settings.paymentModes);
        }
      },
    });
  }

  label(mode: PaymentMode): string {
    return PAYMENT_MODE_LABELS[mode] ?? mode;
  }

  gross(): number {
    return this.cart().reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
  }

  net(): number {
    const discount = this.canDiscount() ? Number(this.discount) || 0 : 0;
    return Math.max(0, this.gross() - discount);
  }

  onQuery(value: string): void {
    this.query.set(value);
    if (!value || value.trim().length < 2) {
      this.results.set([]);
      return;
    }
    this.sales.searchArticles(value.trim()).subscribe({ next: (rows) => this.results.set(rows) });
  }

  add(article: PosArticle): void {
    const existing = this.cart().find((line) => line.articleId === article.id);
    if (existing) {
      this.cart.set(this.cart().map((line) => line.articleId === article.id ? { ...line, quantity: line.quantity + 1 } : line));
      return;
    }
    this.cart.set([...this.cart(), { articleId: article.id, name: article.name, unitPrice: article.unitPrice, quantity: 1, available: article.availableQuantity }]);
  }

  addSubstitute(original: PosArticle, substitute: ArticleSubstituteOption): void {
    const existing = this.cart().find((line) => line.articleId === substitute.articleId);
    if (existing) {
      this.cart.set(this.cart().map((line) => line.articleId === substitute.articleId ? { ...line, quantity: line.quantity + 1 } : line));
      return;
    }
    this.cart.set([...this.cart(), {
      articleId: substitute.articleId,
      name: substitute.commercialName || substitute.name,
      unitPrice: substitute.sellingPrice ?? original.unitPrice,
      quantity: 1,
      available: substitute.availableQuantity,
      substitutedFromArticleId: original.id,
    }]);
  }

  setQty(line: CartLine, quantity: number): void {
    const qty = Math.max(1, Number(quantity) || 1);
    this.cart.set(this.cart().map((row) => row.articleId === line.articleId ? { ...row, quantity: qty } : row));
  }

  remove(line: CartLine): void {
    this.cart.set(this.cart().filter((row) => row.articleId !== line.articleId));
  }

  addPayment(): void {
    const used = new Set(this.payments().map((payment) => payment.mode));
    const next = this.modes().find((mode) => !used.has(mode)) ?? this.modes()[0];
    this.payments.set([...this.payments(), { mode: next, amount: 0, reference: '' }]);
  }

  setPayment(index: number, patch: Partial<PaymentLine>): void {
    this.payments.set(this.payments().map((payment, i) => i === index
      ? { ...payment, ...patch, amount: patch.amount !== undefined ? Number(patch.amount) || 0 : payment.amount }
      : payment));
  }

  sell(): void {
    const payments = this.payments()
      .filter((payment) => payment.amount > 0)
      .map((payment) => ({
        mode: payment.mode,
        amount: payment.amount,
        externalReference: payment.mode === 'CASH' ? undefined : payment.reference,
      }));
    if (payments.length === 1 && this.payments().length === 1 && payments[0].amount === 0) {
      payments[0].amount = this.net();
    }
    if (payments.length === 0 && this.payments().length === 1) {
      const only = this.payments()[0];
      payments.push({ mode: only.mode, amount: this.net(), externalReference: only.mode === 'CASH' ? undefined : only.reference });
    }
    const discount = this.canDiscount() ? Number(this.discount) || 0 : 0;
    this.saving.set(true);
    this.sales.sell({
      clientId: this.clientId ? Number(this.clientId) : null,
      counterCustomerName: this.customerName,
      counterCustomerPhone: this.customerPhone,
      discountAmount: discount,
      discountReason: discount > 0 ? this.discountReason : undefined,
      lines: this.cart().map((line) => ({ articleId: line.articleId, quantity: line.quantity, substitutedFromArticleId: line.substitutedFromArticleId ?? null })),
      payments,
    }).subscribe({
      next: (sale) => {
        this.ticket.set(sale);
        this.cart.set([]);
        this.discount = 0;
        this.discountReason = '';
        this.payments.set([{ mode: 'CASH', amount: 0, reference: '' }]);
        this.saving.set(false);
        this.alerts.showSuccess(`Vente ${sale.reference} enregistrée.`);
      },
      error: (err) => {
        this.saving.set(false);
        const message = err?.error?.message || err?.error?.error || 'La vente n’a pas pu être enregistrée.';
        this.alerts.showError(message);
      },
    });
  }
}
