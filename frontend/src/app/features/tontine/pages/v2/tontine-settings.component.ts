import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineArticlePriceRow,
  TontineSettingsSnapshot,
  TontineV2Service,
  apiMessage,
  fcfa,
} from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-settings',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent, ElyPillComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Réglages · Tontine"
        title="Paramètres et grille tarifaire tontine"
        subtitle="Les paramètres s'appliquent aux prochaines opérations sans réécrire le passé. La grille tontine est distincte du crédit."
        icon="settings"
      >
        <div header-actions class="tontine-actions">
          <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="saving()" (click)="saveSettings()">
            Enregistrer les paramètres
          </button>
        </div>
      </ely-page-header>

      @if (loading()) {
        <ely-empty-state title="Chargement des paramètres" [loading]="true" icon="hourglass_empty" />
      } @else {
        <section class="tontine-split">
          <div class="tontine-card">
            <h2>Collecte, clôture et commandes</h2>
            <div class="tontine-grid2">
              <label class="tontine-field">
                <span>Ancienneté maximale d'un rattrapage (jours)</span>
                <input class="tontine-input tontine-mono" type="number" min="0" [(ngModel)]="catchupMaxDays" />
              </label>
              <label class="tontine-field">
                <span>Membre dormant après (jours sans cotisation)</span>
                <input class="tontine-input tontine-mono" type="number" min="1" [(ngModel)]="dormantDays" />
              </label>
              <label class="tontine-field">
                <span>Plafond d'une collecte (nombre de mises)</span>
                <input class="tontine-input tontine-mono" type="number" min="1" [(ngModel)]="collectionMaxFactor" />
              </label>
            </div>
            <label class="tontine-actions">
              <input type="checkbox" [(ngModel)]="autoCloseEnabled" />
              <span>Clôture automatique des sessions à leur date de fin de collecte</span>
            </label>
            <label class="tontine-actions">
              <input type="checkbox" [(ngModel)]="orderAutoValidation" />
              <span>Validation automatique des commandes à la saisie (désactivé par défaut)</span>
            </label>
          </div>

          <aside class="tontine-card">
            <h2>Règle de part société</h2>
            <ely-pill tone="primary">{{ societySharePolicy }} · fixe</ely-pill>
            <p class="tontine-muted">
              Une mise par mois entamé, puis une mise par bloc de 31 jours. Une seule règle pour toutes les sessions.
            </p>
          </aside>
        </section>

        <section class="tontine-card">
          <div class="tontine-sec-head">
            <h2>Grille de prix tontine (distincte du crédit)</h2>
          </div>
          <div class="tontine-grid3">
            <label class="tontine-field">
              <span>ID Article</span>
              <input class="tontine-input tontine-mono" type="number" [(ngModel)]="priceArticleId" placeholder="Ex. 12" />
            </label>
            <label class="tontine-field">
              <span>Prix unitaire tontine (F)</span>
              <input class="tontine-input tontine-mono" type="number" [(ngModel)]="priceUnit" placeholder="Ex. 18500" />
            </label>
            <label class="tontine-field">
              <span>Libellé lot / pack (optionnel)</span>
              <input class="tontine-input" [(ngModel)]="pricePackLabel" placeholder="Ex. Sac 25 kg" />
            </label>
          </div>
          <div class="tontine-actions">
            <button type="button" class="tontine-btn" [disabled]="saving()" (click)="addPrice()">Ajouter / mettre à jour le tarif</button>
          </div>

          @if (prices().length > 0) {
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Article #</th>
                    <th class="tontine-num">Prix unitaire</th>
                    <th>Conditionnement</th>
                    <th>Mis à jour par</th>
                  </tr>
                </thead>
                <tbody>
                  @for (p of prices(); track p.id) {
                    <tr>
                      <td class="tontine-mono">#{{ p.articleId }}</td>
                      <td class="tontine-num">{{ money(p.unitPrice) }}</td>
                      <td>{{ p.packLabel || 'Unitaire' }}</td>
                      <td class="tontine-mono">{{ p.updatedBy || '—' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      }
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineSettingsComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly prices = signal<TontineArticlePriceRow[]>([]);

  societySharePolicy = 'V3';
  orderAutoValidation = false;
  catchupMaxDays = 7;
  dormantDays = 15;
  collectionMaxFactor = 5;
  autoCloseEnabled = true;

  priceArticleId: number | null = null;
  priceUnit: number | null = null;
  pricePackLabel = '';

  ngOnInit(): void {
    this.api.settings().subscribe({
      next: (snap: TontineSettingsSnapshot) => {
        this.societySharePolicy = snap.societySharePolicy || 'V3';
        this.orderAutoValidation = snap.orderAutoValidation;
        this.catchupMaxDays = snap.catchupMaxDays;
        this.dormantDays = snap.dormantDays;
        this.collectionMaxFactor = snap.collectionMaxFactor;
        this.autoCloseEnabled = snap.autoCloseEnabled;
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger les paramètres Tontine.'));
      },
    });
    this.loadPrices();
  }

  loadPrices(): void {
    this.api.pricing().subscribe({
      next: (rows) => this.prices.set(rows),
    });
  }

  saveSettings(): void {
    this.saving.set(true);
    this.api
      .updateSettings({
        orderAutoValidation: this.orderAutoValidation,
        catchupMaxDays: this.catchupMaxDays,
        dormantDays: this.dormantDays,
        collectionMaxFactor: this.collectionMaxFactor,
        autoCloseEnabled: this.autoCloseEnabled,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.alerts.showSuccess('Paramètres Tontine enregistrés.');
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, 'Enregistrement refusé.'));
        },
      });
  }

  addPrice(): void {
    if (!this.priceArticleId || !this.priceUnit || this.priceUnit <= 0) {
      this.alerts.showWarning("Renseignez l'article et un prix tontine positif.");
      return;
    }
    this.saving.set(true);
    this.api
      .savePricing({
        articleId: this.priceArticleId,
        unitPrice: this.priceUnit,
        packLabel: this.pricePackLabel.trim() || undefined,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.priceArticleId = null;
          this.priceUnit = null;
          this.pricePackLabel = '';
          this.alerts.showSuccess('Tarif tontine enregistré.');
          this.loadPrices();
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, 'Impossible de sauvegarder le tarif.'));
        },
      });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
