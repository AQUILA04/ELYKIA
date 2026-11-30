import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryPromise, SaleSheet, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

@Component({
  selector: 'app-sales-sheet',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        [title]="sheet()?.reference || 'Fiche vente'"
        [subtitle]="(sheet()?.clientName || '') + (sheet()?.date ? ' · ' + sheet()?.date : '')"
        icon="description"
      >
        <a elyHeaderActions class="sale-btn" routerLink="/sales/list">Retour au registre</a>
      </ely-page-header>

      @if (loading()) {
        <ely-empty-state icon="hourglass_empty" title="Chargement de la fiche…" [loading]="true" />
      } @else if (sheet(); as sale) {
        <section class="sale-card">
          <div class="sale-row">
            <span>Type {{ sale.type }} · {{ sale.channel || '—' }} · {{ sale.status }}</span>
            <strong class="sale-num">{{ sale.totalAmount | number: '1.0-0' }} F</strong>
          </div>
          <p class="sale-muted">
            Payé {{ sale.paid | number: '1.0-0' }} F · Reste {{ sale.remaining | number: '1.0-0' }} F
            @if (sale.discount > 0) {
              · Remise {{ sale.discount | number: '1.0-0' }} F
            }
            @if (sale.pendingWarehouseDelivery) {
              · En attente de remise magasin
            }
          </p>
          @if (sale.authenticityCode) {
            <p class="sale-code">vérif. reçu Elykia {{ sale.authenticityCode }}</p>
          }
        </section>

        <ely-data-table title="Articles">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th>
                <th class="sale-num">Qté</th>
                <th class="sale-num">Prix</th>
                <th class="sale-num">Montant</th>
              </tr>
            </thead>
            <tbody>
              @for (line of sale.lines; track $index) {
                <tr>
                  <td>{{ line.article }}</td>
                  <td class="sale-num">{{ line.quantity }}</td>
                  <td class="sale-num">{{ line.unitPrice | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ line.amount | number: '1.0-0' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </ely-data-table>

        @if (sale.payments.length) {
          <ely-data-table title="Paiements">
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Mode</th>
                  <th>Référence</th>
                  <th class="sale-num">Montant</th>
                </tr>
              </thead>
              <tbody>
                @for (payment of sale.payments; track $index) {
                  <tr>
                    <td>{{ payment.mode === 'CASH' ? 'Espèces' : 'Mobile Money' }}</td>
                    <td>{{ payment.reference || '—' }}</td>
                    <td class="sale-num">{{ payment.amount | number: '1.0-0' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </ely-data-table>
        }

        <section class="sale-card">
          <h2>Demandes</h2>
          <div class="sale-form">
            <label>Remise (F)
              <input class="sale-input" inputmode="numeric" [value]="discountAmount()" (input)="discountAmount.set($any($event.target).value)" />
            </label>
            <label>Motif
              <input class="sale-input" [value]="reason()" (input)="reason.set($any($event.target).value)" />
            </label>
          </div>
          <div class="sale-actions">
            <button type="button" class="sale-btn" (click)="askDiscount(sale.id)">Demander une remise</button>
            <button type="button" class="sale-btn" (click)="askCancellation(sale.id)">Demander une annulation</button>
          </div>
          @if (sale.lines.length) {
            <div class="sale-form">
              <label>Article retourné
                <select class="sale-input" [value]="returnArticleId()" (change)="returnArticleId.set($any($event.target).value)">
                  @for (line of sale.lines; track line.articleId) {
                    <option [value]="line.articleId">{{ line.article }}</option>
                  }
                </select>
              </label>
              <label>Quantité
                <input class="sale-input" inputmode="numeric" [value]="returnQuantity()" (input)="returnQuantity.set($any($event.target).value)" />
              </label>
              <label>Suite
                <select class="sale-input" [value]="refundMode()" (change)="refundMode.set($any($event.target).value)">
                  <option value="CREDIT_NOTE">Avoir sur le reste dû</option>
                  <option value="CASH_REFUND">Remboursement caisse</option>
                </select>
              </label>
            </div>
            <button type="button" class="sale-btn" (click)="askReturn(sale.id)">Demander un retour</button>
          }
        </section>

        <section class="sale-card">
          <h2>Promesses de paiement</h2>
          <div class="sale-form">
            <label>Montant
              <input class="sale-input" inputmode="numeric" [value]="promiseAmount()" (input)="promiseAmount.set($any($event.target).value)" />
            </label>
            <label>Date
              <input class="sale-input" type="date" [value]="promiseDate()" (input)="promiseDate.set($any($event.target).value)" />
            </label>
            <label>Canal
              <select class="sale-input" [value]="promiseChannel()" (change)="promiseChannel.set($any($event.target).value)">
                <option value="CALL">Appel</option>
                <option value="VISIT">Visite</option>
              </select>
            </label>
          </div>
          <button type="button" class="sale-btn sale-btn--primary" (click)="addPromise(sale.id)">Enregistrer la promesse</button>
          @for (promise of promises(); track promise.id) {
            <div class="sale-row">
              <span>{{ promise.promisedOn }} · {{ promise.channel === 'VISIT' ? 'Visite' : 'Appel' }} · {{ promise.amount | number: '1.0-0' }} F · {{ promiseLabel(promise.status) }}</span>
              @if (promise.status === 'OPEN') {
                <span class="sale-actions">
                  <button type="button" class="sale-btn" (click)="closePromise(sale.id, promise.id, 'KEPT')">Tenue</button>
                  <button type="button" class="sale-btn" (click)="closePromise(sale.id, promise.id, 'BROKEN')">Non tenue</button>
                </span>
              }
            </div>
          }
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesSheetComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  readonly loading = signal(true);
  readonly sheet = signal<SaleSheet | null>(null);
  readonly promises = signal<RecoveryPromise[]>([]);
  readonly discountAmount = signal('');
  readonly reason = signal('');
  readonly returnArticleId = signal('');
  readonly returnQuantity = signal('1');
  readonly refundMode = signal('CREDIT_NOTE');
  readonly promiseAmount = signal('');
  readonly promiseDate = signal('');
  readonly promiseChannel = signal('CALL');

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.sales.sheet(id).subscribe({
      next: (sale) => {
        this.sheet.set(sale);
        const first = sale.lines.find((line) => line.articleId != null);
        if (first?.articleId != null) {
          this.returnArticleId.set(String(first.articleId));
        }
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
    this.loadPromises(id);
  }

  askDiscount(saleId: number): void {
    this.sales.askDiscount(saleId, Number(this.discountAmount()), this.reason()).subscribe({
      next: () => this.alerts.showSuccess('Demande de remise envoyée.'),
      error: (err) => this.alerts.showError(err?.error?.message || 'La demande n’a pas pu être envoyée.'),
    });
  }

  askCancellation(saleId: number): void {
    this.sales.askCancellation(saleId, this.reason()).subscribe({
      next: () => this.alerts.showSuccess('Demande d’annulation envoyée.'),
      error: (err) => this.alerts.showError(err?.error?.message || 'La demande n’a pas pu être envoyée.'),
    });
  }

  askReturn(saleId: number): void {
    this.sales.askReturn(saleId, {
      reason: this.reason(),
      refundMode: this.refundMode(),
      lines: [{ articleId: Number(this.returnArticleId()), quantity: Number(this.returnQuantity()) }],
    }).subscribe({
      next: () => this.alerts.showSuccess('Demande de retour envoyée.'),
      error: (err) => this.alerts.showError(err?.error?.message || 'La demande n’a pas pu être envoyée.'),
    });
  }

  addPromise(saleId: number): void {
    this.sales.addPromise(saleId, {
      amount: Number(this.promiseAmount()),
      promisedOn: this.promiseDate(),
      channel: this.promiseChannel(),
      note: this.reason(),
    }).subscribe({
      next: () => {
        this.alerts.showSuccess('Promesse enregistrée.');
        this.loadPromises(saleId);
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La promesse n’a pas pu être enregistrée.'),
    });
  }

  closePromise(saleId: number, promiseId: number, decision: string): void {
    this.sales.closePromise(saleId, promiseId, decision).subscribe({
      next: () => this.loadPromises(saleId),
      error: (err) => this.alerts.showError(err?.error?.message || 'La promesse n’a pas pu être mise à jour.'),
    });
  }

  promiseLabel(status: string): string {
    if (status === 'KEPT') return 'Tenue';
    if (status === 'BROKEN') return 'Non tenue';
    return 'Ouverte';
  }

  private loadPromises(id: number): void {
    this.sales.promises(id).subscribe({
      next: (rows) => this.promises.set(rows),
      error: () => this.promises.set([]),
    });
  }
}
