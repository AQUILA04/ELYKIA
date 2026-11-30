import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { SaleSheet, SalesService } from '../sales.service';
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
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesSheetComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly route = inject(ActivatedRoute);
  readonly loading = signal(true);
  readonly sheet = signal<SaleSheet | null>(null);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.sales.sheet(id).subscribe({
      next: (sale) => {
        this.sheet.set(sale);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
