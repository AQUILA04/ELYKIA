import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { CommercialLimit, PAYMENT_MODE_LABELS, SaleSettings, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

const RESERVATION_LABELS: Record<string, string> = {
  NONE: 'Aucune : le commercial demande son stock après acceptation',
  WAREHOUSE: 'Magasin : l’acceptation réserve au magasin de l’agence',
  COMMERCIAL: 'Commercial : la commande passe « prête » si le commercial a le stock',
};

/** Paramètres des ventes (lecture) et plafond d'encours par commercial (édition). */
@Component({
  selector: 'app-sales-settings',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="RÉGLAGES"
        title="Paramètres des ventes"
        subtitle="Règles appliquées au web, au mobile et à la caisse. Les valeurs se modifient dans l’administration des paramètres."
        icon="tune"
      >
        <a elyHeaderActions class="sale-btn" routerLink="/parameters">Modifier les paramètres</a>
      </ely-page-header>

      @if (settings(); as s) {
        <section class="sale-card">
          <h2>Ventes des commerciaux</h2>
          <p>Distribution par commande uniquement : <strong>{{ s.distributionOrderOnly ? 'oui' : 'non' }}</strong>
            <span class="sale-muted">(SALE_DISTRIBUTION_ORDER_ONLY)</span></p>
          <p>Réservation des commandes : <strong>{{ reservationLabel(s.orderStockReservation) }}</strong>
            <span class="sale-muted">(ORDER_STOCK_RESERVATION)</span></p>
          <p>Recouvrement : mise journalière au moins égale au reste ÷ {{ s.maxRecoveryDays }} jours.
            Plafond client selon l’adhésion (personnel : montant fixe ; business et événement : solde × coefficient).</p>
        </section>
        <section class="sale-card">
          <h2>Caisse</h2>
          <p>Modes de paiement : <strong>{{ modes(s) }}</strong> · paiement mixte <strong>{{ s.mixedPaymentAllowed ? 'autorisé' : 'interdit' }}</strong></p>
          <p>Remise caisse : <strong>{{ s.discountMaxPercent }} %</strong> au plus par ligne, avec la permission de remise caisse ;
            vente sous le coût d’achat <strong>{{ s.allowBelowCost ? 'permise' : 'interdite' }}</strong>.</p>
          <p>Échange d’un article défectueux : <strong>{{ s.customerExchangeEnabled ? 'activé' : 'désactivé' }}</strong> (jamais de remboursement).</p>
          <p>Heure limite de clôture du jour : <strong>{{ s.dayCloseTime }}</strong></p>
        </section>
      }

      <ely-data-table title="Plafond d’encours par commercial" subtitle="Sans ligne, pas de plafond. Le stock du commercial n’a pas de seuil.">
        <div class="sale-form">
          <label>Commercial (identifiant)
            <input class="sale-input" [(ngModel)]="commercial" />
          </label>
          <label>Plafond (F)
            <input class="sale-input" type="number" min="1" [(ngModel)]="maxOutstanding" />
          </label>
          <label>Note
            <input class="sale-input" [(ngModel)]="note" />
          </label>
        </div>
        <div class="sale-actions">
          <button type="button" class="sale-btn sale-btn--primary" (click)="save()">Enregistrer le plafond</button>
        </div>
        @if (limits().length === 0) {
          <ely-empty-state icon="savings" title="Aucun plafond" subtitle="Ajoutez un plafond pour limiter l’encours d’un commercial." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Commercial</th>
                <th class="sale-num">Plafond</th>
                <th class="sale-num">Encours</th>
                <th>Note</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (row of limits(); track row.commercialUsername) {
                <tr>
                  <td>{{ row.commercialUsername }}</td>
                  <td class="sale-num">{{ row.maxOutstanding | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.outstanding | number: '1.0-0' }}</td>
                  <td>{{ row.note || '—' }}</td>
                  <td><button type="button" class="sale-btn" (click)="remove(row)">Retirer</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesSettingsComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  readonly settings = signal<SaleSettings | null>(null);
  readonly limits = signal<CommercialLimit[]>([]);
  commercial = '';
  maxOutstanding: number | null = null;
  note = '';

  ngOnInit(): void {
    this.sales.settings().subscribe({ next: (value) => this.settings.set(value) });
    this.loadLimits();
  }

  reservationLabel(value: string): string {
    return RESERVATION_LABELS[value] ?? value;
  }

  modes(settings: SaleSettings): string {
    return settings.paymentModes.map((mode) => PAYMENT_MODE_LABELS[mode] ?? mode).join(', ');
  }

  save(): void {
    if (!this.commercial.trim() || !this.maxOutstanding) {
      this.alerts.showError('Indiquez le commercial et le plafond.');
      return;
    }
    this.sales.saveCommercialLimit(this.commercial.trim(), Number(this.maxOutstanding), this.note).subscribe({
      next: () => {
        this.alerts.showSuccess('Plafond enregistré.');
        this.commercial = '';
        this.maxOutstanding = null;
        this.note = '';
        this.loadLimits();
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'Le plafond n’a pas pu être enregistré.'),
    });
  }

  remove(row: CommercialLimit): void {
    this.sales.removeCommercialLimit(row.commercialUsername).subscribe({
      next: () => this.loadLimits(),
      error: (err) => this.alerts.showError(err?.error?.message || 'Le plafond n’a pas pu être retiré.'),
    });
  }

  private loadLimits(): void {
    this.sales.commercialLimits().subscribe({ next: (rows) => this.limits.set(rows), error: () => this.limits.set([]) });
  }
}
