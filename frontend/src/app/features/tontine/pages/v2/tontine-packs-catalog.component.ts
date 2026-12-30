import { CommonModule, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Dialog } from '@angular/cdk/dialog';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontinePackOfferDialogComponent } from './tontine-pack-offer-dialog.component';
import { TontineSessionService } from '../../services/tontine-session.service';
import { TontineSession, TontineSessionStatus } from '../../types/tontine.types';
import { TontinePackStatus, TontinePackV2Service, TontinePackView } from '../../services/tontine-pack-v2.service';
import { printPackSheet } from '../../services/tontine-pack-sheet';

/**
 * Packs de l'édition (`/tontine/packs`) : offres construites sur les packs de Stock > Packs.
 * Ajout et modification d'un brouillon (modale), publication, fermeture avec motif, archivage et reprise d'édition.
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
        title="Packs de l'édition"
        subtitle="Ajoutez des packs du catalogue, fixez prix, mise, agences, dates et quota, puis publiez."
        icon="inventory_2"
      >
        <div header-actions class="tp-actions">
          <button
            *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']"
            type="button"
            class="tp-btn tp-btn--primary"
            (click)="openOfferDialog()"
            data-testid="e2e-tp-new-btn"
          >
            Ajouter depuis le catalogue
          </button>
          <button
            *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']"
            type="button"
            class="tp-btn"
            (click)="carryOverOpen.set(!carryOverOpen())"
            data-testid="e2e-tp-carry-btn"
          >
            Reprendre une édition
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

      @if (carryOverOpen()) {
        <section class="tontine-card" aria-label="Reprise d'édition">
          <div class="tp-toolbar">
            <label class="tp-field">
              <span>Depuis l'édition</span>
              <select class="tp-input" [ngModel]="carrySource()" (ngModelChange)="carrySource.set($event)">
                <option [ngValue]="null" disabled>Choisir…</option>
                @for (s of sessions(); track s.id) {
                  <option [ngValue]="s.id">{{ sessionLabel(s) }}</option>
                }
              </select>
            </label>
            <label class="tp-field">
              <span>Vers l'édition ouverte</span>
              <select class="tp-input" [ngModel]="carryTarget()" (ngModelChange)="carryTarget.set($event)">
                <option [ngValue]="null" disabled>Choisir…</option>
                @for (s of openSessions(); track s.id) {
                  <option [ngValue]="s.id">{{ sessionLabel(s) }}</option>
                }
              </select>
            </label>
            <button
              type="button"
              class="tp-btn tp-btn--primary"
              [disabled]="!carrySource() || !carryTarget() || carrySource() === carryTarget()"
              (click)="carryOver()"
            >
              Créer les brouillons
            </button>
          </div>
          <p class="tp-muted">
            Les offres sont reprises en brouillon, aux prix tontine du moment. L'édition d'origine ne change pas.
          </p>
        </section>
      }

      <section class="tontine-card">
        <div class="tp-toolbar">
          <label class="tp-field">
            <span>Édition</span>
            <select class="tp-input" [ngModel]="sessionFilter()" (ngModelChange)="onSessionChange($event)">
              <option [ngValue]="null">Toutes les éditions</option>
              @for (s of sessions(); track s.id) {
                <option [ngValue]="s.id">{{ sessionLabel(s) }}</option>
              }
            </select>
          </label>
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
                <th>Adhésion</th>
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
                  <td>{{ p.items.length }} article(s) <button type="button" class="tp-btn" (click)="printSheet(p)">Fiche PDF</button></td>
                  <td class="tp-mono">{{ p.retailValue | number:'1.0-0' }} F</td>
                  <td class="tp-mono"><strong>{{ p.packPrice | number:'1.0-0' }} F</strong></td>
                  <td class="tp-mono">{{ p.discountAmount | number:'1.0-0' }} F ({{ p.discountPercent | number:'1.0-1' }} %)</td>
                  <td class="tp-mono">{{ p.associatedDailyStake | number:'1.0-0' }} F</td>
                  <td class="tp-mono">{{ p.enrolledCount }} / {{ p.quota ?? '∞' }}</td>
                  <td>{{ windowLabel(p) }}</td>
                  <td><ely-pill [tone]="pillTone(p.status)">{{ statusLabel(p.status) }}</ely-pill></td>
                  <td *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']" class="tp-mono">
                    {{ p.estimatedMargin != null ? (p.estimatedMargin | number:'1.0-0') + ' F' : '—' }}
                  </td>
                  <td *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']">
                    <div class="tp-row-actions">
                      @if (p.status === 'DRAFT') {
                        <button type="button" class="tp-btn tp-btn--primary" (click)="publish(p)">Publier</button>
                        <button type="button" class="tp-btn" (click)="openOfferDialog(p)">Modifier</button>
                      }
                      @if (p.status === 'PUBLISHED') {
                        <button type="button" class="tp-btn" (click)="close(p)">Fermer</button>
                      }
                      @if (p.enrolledCount === 0 && p.status !== 'ARCHIVED') {
                        <button type="button" class="tp-btn tp-btn--warn" (click)="archive(p)">Archiver</button>
                      }
                    </div>
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="12" class="tp-muted">Aucun pack trouvé pour ce filtre.</td>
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
  private readonly sessionService = inject(TontineSessionService);

  readonly packs = signal<TontinePackView[]>([]);
  readonly statusFilter = signal<TontinePackStatus | null>(null);
  readonly loading = signal(false);
  readonly sessions = signal<TontineSession[]>([]);
  readonly sessionFilter = signal<number | null>(null);
  readonly carryOverOpen = signal(false);
  readonly carrySource = signal<number | null>(null);
  readonly carryTarget = signal<number | null>(null);

  ngOnInit(): void {
    this.load();
    this.sessionService.getAllSessions().subscribe({
      next: (res) => this.sessions.set(res.data ?? []),
      error: () => this.alerts.showError('Impossible de charger les éditions de tontine.'),
    });
  }

  openSessions(): TontineSession[] {
    return this.sessions().filter((s) => s.status === TontineSessionStatus.ACTIVE);
  }

  sessionLabel(s: TontineSession): string {
    return s.name || s.code || `Tontine ${s.year}`;
  }

  windowLabel(pack: TontinePackView): string {
    const format = (iso: string) => iso.split('-').reverse().join('/');
    const { enrollmentStartDate: start, enrollmentEndDate: end } = pack;
    if (start && end) return `${format(start)} au ${format(end)}`;
    if (start) return `à partir du ${format(start)}`;
    if (end) return `jusqu'au ${format(end)}`;
    return "Toute l'édition";
  }

  onSessionChange(sessionId: number | null): void {
    this.sessionFilter.set(sessionId);
    this.load();
  }

  carryOver(): void {
    const source = this.carrySource();
    const target = this.carryTarget();
    if (!source || !target) return;
    this.service.carryOverOffers(source, target).subscribe({
      next: (result) => {
        if (result.created.length) {
          this.alerts.showSuccess(`${result.created.length} offre(s) reprise(s) en brouillon.`);
        }
        if (result.skipped.length) {
          this.alerts.showWarning(
            `Non reprises : ${result.skipped.map((s) => `${s.code} (${s.reason})`).join(' ; ')}`,
          );
        } else if (!result.created.length) {
          this.alerts.showWarning("Cette édition n'a aucune offre à reprendre.");
        }
        this.carryOverOpen.set(false);
        this.load();
      },
      error: (err) => this.alerts.showError(err?.error?.message || "La reprise de l'édition a échoué."),
    });
  }

  publishedCount(): number {
    return this.packs().filter((p) => p.status === 'PUBLISHED').length;
  }

  totalEnrolled(): number {
    return this.packs().reduce((acc, p) => acc + (p.enrolledCount || 0), 0);
  }

  printSheet(pack: TontinePackView): void {
    if (!printPackSheet(pack)) {
      this.alerts.showError('Le navigateur a bloqué la fenêtre d\'impression.');
    }
  }

  openOfferDialog(offer?: TontinePackView): void {
    const ref = this.dialog.open<TontinePackView | undefined>(TontinePackOfferDialogComponent, {
      backdropClass: 'elykia-alert-dialog-backdrop',
      panelClass: 'elykia-alert-dialog-panel',
      restoreFocus: true,
      data: offer ?? null,
    });
    ref.closed.subscribe((saved) => {
      if (saved) {
        this.alerts.showSuccess(`Offre « ${saved.name} » enregistrée en brouillon.`);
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
    this.service.listPacks(this.sessionFilter(), this.statusFilter(), 0, 50).subscribe({
      next: (page) => {
        this.packs.set(page?.content ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(err?.error?.message || "Impossible de charger les packs de l'édition.");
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
