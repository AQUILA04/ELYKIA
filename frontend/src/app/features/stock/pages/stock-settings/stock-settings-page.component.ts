import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ElyDataTableComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { StockReasonCode, StockSettings, StockV2Service, Supplier } from '../../services/stock-v2.service';

@Component({
  selector: 'app-stock-settings-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · RÉGLAGES"
        title="Paramètres du stock"
        subtitle="Tolérances d'inventaire, plafonds d'approbation, motifs d'ajustement et référentiel fournisseurs."
        icon="settings"
      />

      <div class="stock-v2-tabs">
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="tab() === 'controls'" (click)="tab.set('controls')">
          Contrôles & tolérances
        </button>
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="tab() === 'reasons'" (click)="tab.set('reasons')">
          Motifs ({{ reasons().length }})
        </button>
        <button type="button" class="stock-v2-tab" [class.stock-v2-tab--active]="tab() === 'suppliers'" (click)="loadSuppliers(0)">
          Fournisseurs ({{ suppliersPage().page.totalElements }})
        </button>
      </div>

      @if (tab() === 'controls' && settings()) {
        <section class="stock-v2-card">
          <div class="stock-v2-grid">
            <label class="stock-v2-field">
              <span>Tolérance écart (quantité)</span>
              <input type="number" [(ngModel)]="settings()!.toleranceQty" />
            </label>
            <label class="stock-v2-field">
              <span>Tolérance écart (%)</span>
              <input type="number" step="0.5" [(ngModel)]="settings()!.tolerancePercent" />
            </label>
            <label class="stock-v2-field">
              <span>Tolérance écart (F CFA)</span>
              <input type="number" [(ngModel)]="settings()!.toleranceAmount" />
            </label>
            <label class="stock-v2-field">
              <span>Seuil approbation gestionnaire (F CFA)</span>
              <input type="number" [(ngModel)]="settings()!.managerApprovalThreshold" />
            </label>
            <label class="stock-v2-field">
              <span>Délai fournisseur par défaut (jours)</span>
              <input type="number" [(ngModel)]="settings()!.defaultLeadTimeDays" />
            </label>
            <label class="stock-v2-field">
              <span>Tolérance de prix à la réception (%)</span>
              <input type="number" min="0" [(ngModel)]="settings()!.priceTolerancePercent" />
            </label>
            <label class="stock-v2-field">
              <span>Expiration réservation (jours)</span>
              <input type="number" [(ngModel)]="settings()!.reservationExpiryDays" />
            </label>
            <label class="stock-v2-check">
              <input type="checkbox" [(ngModel)]="settings()!.blindCountDefault" />
              <span>Comptage à l'aveugle par défaut</span>
            </label>
            <label class="stock-v2-check">
              <input type="checkbox" [(ngModel)]="settings()!.secondCountEnabled" />
              <span>Second comptage automatique hors tolérance</span>
            </label>
            <label class="stock-v2-check">
              <input type="checkbox" [(ngModel)]="settings()!.freezeOnCountDefault" />
              <span>Gel ciblé des articles comptés par défaut</span>
            </label>
          </div>
          <div class="stock-v2-footer">
            <button type="button" class="ely-btn ely-btn--primary" (click)="saveSettings()">
              Enregistrer les paramètres
            </button>
          </div>
        </section>
      }

      @if (tab() === 'reasons') {
        <ely-data-table title="Référentiel des motifs d'ajustement">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Libellé</th>
                <th>Sens</th>
                <th>Imputable</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              @for (r of reasons(); track r.code) {
                <tr>
                  <td><code>{{ r.code }}</code></td>
                  <td>{{ r.label }}</td>
                  <td>{{ r.direction }}</td>
                  <td>{{ r.imputable ? 'Oui' : 'Non' }}</td>
                  <td><ely-pill [tone]="r.active ? 'ok' : 'info'" >{{ r.active ? 'Actif' : 'Inactif' }}</ely-pill></td>
                </tr>
              }
            </tbody>
          </table>
        </ely-data-table>
      }

      @if (tab() === 'suppliers') {
        <ely-data-table title="Référentiel fournisseurs">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Nom</th>
                <th>Contact</th>
                <th>Téléphone</th>
                <th class="ely-num">Délai (j)</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              @for (s of suppliersPage().content; track s.id) {
                <tr>
                  <td><code>{{ s.code }}</code></td>
                  <td><strong>{{ s.name }}</strong></td>
                  <td>{{ s.contactName || '—' }}</td>
                  <td>{{ s.phone || '—' }}</td>
                  <td class="ely-num">{{ s.defaultLeadTimeDays ?? 7 }}</td>
                  <td><ely-pill [tone]="s.active ? 'ok' : 'info'" >{{ s.active ? 'Actif' : 'Inactif' }}</ely-pill></td>
                </tr>
              }
            </tbody>
          </table>
          <ely-paginator
            elyTableFooter
            [pageIndex]="suppliersPage().page.number"
            [pageSize]="suppliersPage().page.size"
            [totalElements]="suppliersPage().page.totalElements"
            [totalPages]="suppliersPage().page.totalPages"
            (pageChange)="onSuppliersPage($event)"
          />
        </ely-data-table>
      }
    </div>
  `,
  styles: [
    `
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-tabs { display: flex; gap: 8px; }
      .stock-v2-tab {
        padding: 7px 14px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card); color: var(--ely-text-muted); font-size: 12px; font-weight: 600; cursor: pointer;
      }
      .stock-v2-tab--active {
        background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      .stock-v2-card {
        padding: 18px; background: var(--ely-surface-card); border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md); display: flex; flex-direction: column; gap: 16px;
      }
      .stock-v2-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-field { display: flex; flex-direction: column; gap: 6px; font-size: 12px; color: var(--ely-text-muted); }
      .stock-v2-field input {
        padding: 7px 10px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
        font-family: var(--ely-font-mono); color: var(--ely-text); background: var(--ely-surface-card);
      }
      .stock-v2-check { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--ely-text); }
      .stock-v2-footer { display: flex; justify-content: flex-end; }
      .ely-btn--primary {
        padding: 8px 16px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
        border: 1px solid var(--ely-color-primary); background: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      @media (max-width: 900px) { .stock-v2-grid { grid-template-columns: 1fr; } }
    `,
  ],
})
export class StockSettingsPageComponent implements OnInit {
  private readonly service = inject(StockV2Service);
  private readonly alert = inject(AlertService);

  readonly tab = signal<'controls' | 'reasons' | 'suppliers'>('controls');
  readonly settings = signal<StockSettings | null>(null);
  readonly reasons = signal<StockReasonCode[]>([]);
  readonly suppliersPage = signal<ElyPage<Supplier>>(emptyElyPage(20));

  ngOnInit(): void {
    this.service.getSettings().subscribe((s) => this.settings.set(s));
    this.service.getReasonCodes().subscribe((r) => this.reasons.set(r));
    this.loadSuppliers(0);
  }

  saveSettings(): void {
    const s = this.settings();
    if (!s) return;
    this.service.saveSettings(s).subscribe({
      next: (saved) => {
        this.settings.set(saved);
        this.alert.showSuccess('Paramètres du stock enregistrés.');
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur lors de la sauvegarde.'),
    });
  }

  loadSuppliers(page = 0, size = 20): void {
    if (page >= 0) {
      this.service.getSuppliers('', page, size).subscribe((p) => this.suppliersPage.set(p));
    }
  }

  onSuppliersPage(ev: ElyPageChangeEvent): void {
    this.loadSuppliers(ev.page, ev.size);
  }
}
