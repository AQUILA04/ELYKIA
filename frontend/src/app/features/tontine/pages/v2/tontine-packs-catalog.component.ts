import { CommonModule, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Dialog } from '@angular/cdk/dialog';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontinePackCreateDialogComponent } from './tontine-pack-create-dialog.component';
import { TontinePackStatus, TontinePackV2Service, TontinePackView } from '../../services/tontine-pack-v2.service';

/**
 * Catalogue des Packs Tontine (`/tontine/packs`) — Lot 3.3.
 * Permet de créer un brouillon (modale), publier, fermer avec motif, dupliquer et archiver (0 hex, tokens `--ely-*`).
 */
@Component({
  selector: 'app-tontine-packs-catalog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    DecimalPipe,
    FormsModule,
    RouterLink,
    NgxPermissionsModule,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-catalog">
      <ely-page-header
        surtitle="TONTINE · PACKS"
        title="Catalogue des packs"
        subtitle="Créez, publiez, suivez le quota, dupliquez vers une nouvelle édition ou fermez les packs prédéfinis."
        icon="inventory_2"
      >
        <div header-actions class="tp-actions">
          <button
            *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']"
            type="button"
            class="tp-btn tp-btn--primary"
            (click)="openCreateDialog()"
            data-testid="e2e-tp-new-btn"
          >
            Nouveau pack
          </button>
          <a class="tp-btn" routerLink="/tontine/packs/tracking">Suivi collecte</a>
          <a class="tp-btn" routerLink="/tontine/packs/needs">Besoins articles</a>
          <a class="tp-btn" routerLink="/tontine/packs/dashboard">Bilan packs</a>
        </div>
      </ely-page-header>

      <section class="tontine-kpis">
        <ely-kpi-card label="Total packs" [value]="'' + packs().length" icon="inventory_2" />
        <ely-kpi-card label="Publiés" [value]="'' + publishedCount()" icon="check_circle" />
        <ely-kpi-card label="Membres inscrits" [value]="'' + totalEnrolled()" icon="groups" />
      </section>

      <section class="tontine-card">
        <div class="tp-toolbar">
          <label class="tp-field">
            <span>Statut</span>
            <select class="tp-input" [ngModel]="statusFilter()" (ngModelChange)="onStatusChange($event)">
              <option [ngValue]="null">Tous les statuts</option>
              <option value="DRAFT">Brouillon</option>
              <option value="PUBLISHED">Publié</option>
              <option value="CLOSED_TO_ENROLLMENT">Fermé aux adhésions</option>
              <option value="ARCHIVED">Archivé</option>
            </select>
          </label>
          <button type="button" class="tp-btn" (click)="load()" [disabled]="loading()">
            {{ loading() ? 'Actualisation…' : 'Actualiser' }}
          </button>
        </div>

        <ely-data-table>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Pack</th>
                <th>Articles</th>
                <th>Valeur détail</th>
                <th>Prix pack</th>
                <th>Remise</th>
                <th>Mise / j</th>
                <th>Inscrits / Quota</th>
                <th>Statut</th>
                <th *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']">Marge prévue</th>
                <th *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']">Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (p of packs(); track p.id) {
                <tr>
                  <td class="tp-mono"><strong>{{ p.code }}</strong></td>
                  <td>
                    <div><strong>{{ p.name }}</strong></div>
                    @if (p.description) {
                      <div class="tp-muted">{{ p.description }}</div>
                    }
                  </td>
                  <td>{{ p.items.length }} article(s)</td>
                  <td class="tp-mono">{{ p.retailValue | number:'1.0-0' }} F</td>
                  <td class="tp-mono"><strong>{{ p.packPrice | number:'1.0-0' }} F</strong></td>
                  <td class="tp-mono">{{ p.discountAmount | number:'1.0-0' }} F ({{ p.discountPercent | number:'1.0-1' }} %)</td>
                  <td class="tp-mono">{{ p.associatedDailyStake | number:'1.0-0' }} F</td>
                  <td class="tp-mono">{{ p.enrolledCount }} / {{ p.quota ?? '∞' }}</td>
                  <td><ely-pill [tone]="pillTone(p.status)">{{ statusLabel(p.status) }}</ely-pill></td>
                  <td *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']" class="tp-mono">
                    {{ p.estimatedMargin != null ? (p.estimatedMargin | number:'1.0-0') + ' F' : '—' }}
                  </td>
                  <td *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']">
                    <div class="tp-row-actions">
                      @if (p.status === 'DRAFT') {
                        <button type="button" class="tp-btn tp-btn--primary" (click)="publish(p)">Publier</button>
                      }
                      @if (p.status === 'PUBLISHED') {
                        <button type="button" class="tp-btn" (click)="close(p)">Fermer</button>
                      }
                      <button type="button" class="tp-btn" (click)="duplicate(p)">Dupliquer</button>
                      @if (p.enrolledCount === 0 && p.status !== 'ARCHIVED') {
                        <button type="button" class="tp-btn tp-btn--warn" (click)="archive(p)">Archiver</button>
                      }
                    </div>
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="11" class="tp-muted">Aucun pack trouvé pour ce filtre.</td>
                </tr>
              }
            </tbody>
          </table>
        </ely-data-table>
      </section>
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .tp-actions, .tp-toolbar, .tp-row-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: flex-end; }
      .tp-field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
      .tp-input {
        padding: 7px 10px;
        border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-size: 13px;
      }
      .tp-btn {
        padding: 7px 12px;
        border-radius: var(--ely-radius-sm);
        border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-weight: 600;
        font-size: 12px;
        text-decoration: none;
        cursor: pointer;
      }
      .tp-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .tp-btn--warn { background: var(--ely-status-warn-bg); border-color: var(--ely-status-warn); color: var(--ely-status-warn); }
      .tp-mono { font-family: var(--ely-font-mono); }
      .tp-muted { font-size: 12px; color: var(--ely-text-muted); }
    `,
  ],
})
export class TontinePacksCatalogComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);
  private readonly dialog = inject(Dialog);

  readonly packs = signal<TontinePackView[]>([]);
  readonly statusFilter = signal<TontinePackStatus | null>(null);
  readonly loading = signal(false);
  ngOnInit(): void {
    this.load();
  }

  publishedCount(): number {
    return this.packs().filter((p) => p.status === 'PUBLISHED').length;
  }

  totalEnrolled(): number {
    return this.packs().reduce((acc, p) => acc + (p.enrolledCount || 0), 0);
  }

  openCreateDialog(): void {
    const ref = this.dialog.open<TontinePackView | undefined>(TontinePackCreateDialogComponent, {
      backdropClass: 'elykia-alert-dialog-backdrop',
      panelClass: 'elykia-alert-dialog-panel',
      restoreFocus: true,
    });
    ref.closed.subscribe((created) => {
      if (created) {
        this.alerts.showSuccess(`Pack « ${created.name} » créé en brouillon.`);
        this.load();
      }
    });
  }

  onStatusChange(status: TontinePackStatus | null): void {
    this.statusFilter.set(status);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.service.listPacks(null, this.statusFilter(), 0, 50).subscribe({
      next: (page) => {
        this.packs.set(page?.content ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(err?.error?.message || 'Impossible de charger le catalogue des packs.');
      },
    });
  }

  async publish(pack: TontinePackView): Promise<void> {
    const ok = await this.alerts.showConfirmation(
      'Publier le pack',
      `Le pack « ${pack.name} » sera figé et ouvert aux adhésions. Confirmer ?`,
      'Publier',
      'Annuler',
      'primary',
    );
    if (!ok) return;
    this.service.publishPack(pack.id).subscribe({
      next: () => {
        this.alerts.showSuccess(`Pack « ${pack.name} » publié.`);
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La publication du pack a échoué.'),
    });
  }

  async close(pack: TontinePackView): Promise<void> {
    const reason = await this.alerts.showPrompt({
      title: 'Fermer aux adhésions',
      message: `Indiquez le motif de fermeture du pack « ${pack.name} » :`,
      confirmButtonText: 'Fermer',
      cancelButtonText: 'Annuler',
    });
    if (!reason?.trim()) return;
    this.service.closePack(pack.id, reason.trim()).subscribe({
      next: () => {
        this.alerts.showSuccess(`Pack « ${pack.name} » fermé.`);
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'Impossible de fermer ce pack.'),
    });
  }

  duplicate(pack: TontinePackView): void {
    this.service.duplicatePack(pack.id).subscribe({
      next: (copy) => {
        this.alerts.showSuccess(`Copie « ${copy.code} » créée en brouillon.`);
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'Impossible de dupliquer ce pack.'),
    });
  }

  async archive(pack: TontinePackView): Promise<void> {
    const ok = await this.alerts.showDeleteConfirmation(`Archiver le pack « ${pack.name} » (0 inscrit) ?`);
    if (!ok) return;
    this.service.deletePack(pack.id).subscribe({
      next: () => {
        this.alerts.showSuccess(`Pack « ${pack.name} » archivé.`);
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || "Impossible d'archiver ce pack."),
    });
  }

  statusLabel(status: TontinePackStatus): string {
    switch (status) {
      case 'DRAFT': return 'Brouillon';
      case 'PUBLISHED': return 'Publié';
      case 'CLOSED_TO_ENROLLMENT': return 'Fermé';
      case 'ARCHIVED': return 'Archivé';
    }
  }

  pillTone(status: TontinePackStatus): 'ok' | 'warn' | 'late' | 'accent' | 'neutral' {
    switch (status) {
      case 'PUBLISHED': return 'ok';
      case 'DRAFT': return 'accent';
      case 'CLOSED_TO_ENROLLMENT': return 'warn';
      case 'ARCHIVED': return 'neutral';
    }
  }
}
