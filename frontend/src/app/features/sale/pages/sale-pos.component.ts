import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { PosArticle, PosSaleResult, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

interface CartLine {
  articleId: number;
  name: string;
  unitPrice: number;
  quantity: number;
}

@Component({
  selector: 'app-sales-pos',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="CAISSE"
        title="Point de vente"
        subtitle="Vente comptant au magasin : client de la fiche ou client de passage, espèces et Mobile Money."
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
          <label>
            Remise (F)
            <input class="sale-input" type="number" min="0" [(ngModel)]="discount" />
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

      <section class="sale-card">
        <div class="sale-form">
          <label>
            Espèces (F)
            <input class="sale-input" type="number" min="0" [(ngModel)]="cashAmount" />
          </label>
          <label>
            Mobile Money (F)
            <input class="sale-input" type="number" min="0" [(ngModel)]="mobileAmount" />
          </label>
          <label>
            Référence Mobile Money
            <input class="sale-input" [(ngModel)]="mobileReference" />
          </label>
        </div>
        <div class="sale-actions">
          <button type="button" class="sale-btn sale-btn--primary" [disabled]="saving()" (click)="sell()">
            {{ saving() ? 'Enregistrement…' : 'Encaisser' }}
          </button>
        </div>
      </section>

      @if (ticket(); as sale) {
        <section class="sale-card">
          <strong>Ticket {{ sale.reference }}</strong>
          <p>{{ sale.clientName }} · {{ sale.totalAmount | number: '1.0-0' }} F</p>
          <p class="sale-muted">Remise magasin en attente. Le magasinier livre depuis les ventes comptant validées.</p>
          <p class="sale-code">vérif. reçu Elykia {{ sale.authenticityCode }}</p>
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesPosComponent {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);

  clientId: number | null = null;
  customerName = '';
  customerPhone = '';
  discount = 0;
  cashAmount = 0;
  mobileAmount = 0;
  mobileReference = '';

  readonly query = signal('');
  readonly results = signal<PosArticle[]>([]);
  readonly cart = signal<CartLine[]>([]);
  readonly saving = signal(false);
  readonly ticket = signal<PosSaleResult | null>(null);

  net(): number {
    const gross = this.cart().reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
    return Math.max(0, gross - (Number(this.discount) || 0));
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
    this.cart.set([...this.cart(), { articleId: article.id, name: article.name, unitPrice: article.unitPrice, quantity: 1 }]);
  }

  setQty(line: CartLine, quantity: number): void {
    const qty = Math.max(1, Number(quantity) || 1);
    this.cart.set(this.cart().map((row) => row.articleId === line.articleId ? { ...row, quantity: qty } : row));
  }

  remove(line: CartLine): void {
    this.cart.set(this.cart().filter((row) => row.articleId !== line.articleId));
  }

  sell(): void {
    const payments = [];
    if (Number(this.cashAmount) > 0) {
      payments.push({ mode: 'CASH', amount: Number(this.cashAmount) });
    }
    if (Number(this.mobileAmount) > 0) {
      payments.push({
        mode: 'MOBILE_MONEY',
        amount: Number(this.mobileAmount),
        externalReference: this.mobileReference,
      });
    }
    this.saving.set(true);
    this.sales.sell({
      clientId: this.clientId ? Number(this.clientId) : null,
      counterCustomerName: this.customerName,
      counterCustomerPhone: this.customerPhone,
      discountAmount: Number(this.discount) || 0,
      lines: this.cart().map((line) => ({ articleId: line.articleId, quantity: line.quantity })),
      payments,
    }).subscribe({
      next: (sale) => {
        this.ticket.set(sale);
        this.cart.set([]);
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
