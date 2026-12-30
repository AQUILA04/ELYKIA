import { CommonModule, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { saveAs } from 'file-saver';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontinePackDashboardView, TontinePackV2Service } from '../../services/tontine-pack-v2.service';

/**
 * Tableau de bord & bilan analytique des Packs Tontine (`/tontine/packs/dashboard`) — Lot 3.3, RG-44 à RG-46.
 */
@Component({
  selector: 'app-tontine-packs-dashboard',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, DecimalPipe, RouterLink, NgxPermissionsModule, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-dashboard">
      <ely-page-header
        surtitle="TONTINE · PACKS"
        title="Bilan & performance des packs"
        subtitle="Comparaison formule Packs vs formule libre, remises accordées et marge prévisionnelle."
        icon="analytics"
      >
        <div header-actions class="tp-actions">
          <a class="tp-btn" routerLink="/tontine/packs">Catalogue</a>
          <a class="tp-btn" routerLink="/tontine/packs/tracking">Suivi collecte</a>
          <a class="tp-btn" routerLink="/tontine/packs/needs">Besoins</a>
          <button type="button" class="tp-btn" data-testid="e2e-dashboard-excel" (click)="exportCsv()">Excel (CSV)</button>
          <button type="button" class="tp-btn" data-testid="e2e-dashboard-pdf" (click)="print()">PDF (imprimer)</button>
        </div>
      </ely-page-header>

      @if (dashboard(); as d) {
        <section class="tontine-kpis">
          <ely-kpi-card label="Membres formule Pack" [value]="'' + d.packEnrolledMembers" icon="inventory_2" />
          <ely-kpi-card label="Membres formule Libre" [value]="'' + d.freeFormulaMembers" icon="groups" />
          <ely-kpi-card label="Chiffre engagé packs" [value]="(d.totalPackCommittedRevenue | number:'1.0-0') + ' F'" icon="payments" />
          <ely-kpi-card label="Remises accordées" [value]="(d.totalDiscountGranted | number:'1.0-0') + ' F'" icon="local_offer" />
          @if (d.estimatedTotalMargin != null) {
            <ely-kpi-card label="Marge prévisionnelle" [value]="(d.estimatedTotalMargin | number:'1.0-0') + ' F'" icon="trending_up" />
          }
        </section>

        <section class="tontine-card">
          <ely-data-table>
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Pack</th>
                  <th>Inscrits / Quota</th>
                  <th>Prix pack</th>
                  <th>Engagé</th>
                  <th>Remise totale</th>
                  <th *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']">Marge prévue</th>
                </tr>
              </thead>
              <tbody>
                @for (p of d.packs; track p.packId) {
                  <tr>
                    <td class="tp-mono"><strong>{{ p.code }}</strong></td>
                    <td>{{ p.name }}</td>
                    <td class="tp-mono">{{ p.enrolledCount }} / {{ p.quota ?? '∞' }}</td>
                    <td class="tp-mono">{{ p.packPrice | number:'1.0-0' }} F</td>
                    <td class="tp-mono"><strong>{{ p.totalCommittedRevenue | number:'1.0-0' }} F</strong></td>
                    <td class="tp-mono">{{ p.totalDiscountGranted | number:'1.0-0' }} F</td>
                    <td *ngxPermissionsOnly="['ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN']" class="tp-mono">
                      {{ p.estimatedTotalMargin != null ? (p.estimatedTotalMargin | number:'1.0-0') + ' F' : '—' }}
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="7" class="tp-muted">Aucun pack configuré pour la session active.</td></tr>
                }
              </tbody>
            </table>
          </ely-data-table>
        </section>
      }
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .tp-actions { display: flex; gap: 10px; }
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
      .tp-mono { font-family: var(--ely-font-mono); }
      .tp-muted { font-size: 12px; color: var(--ely-text-muted); }
    `,
  ],
})
export class TontinePacksDashboardComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly dashboard = signal<TontinePackDashboardView | null>(null);

  /** La marge n'est exportée que si le serveur l'a fournie, donc au seul gestionnaire. */
  exportCsv(): void {
    const d = this.dashboard();
    if (!d) return;
    const margin = d.estimatedTotalMargin != null;
    const cell = (v: unknown) => {
      let text = v == null ? '' : String(v);
      if (/^[=+\-@]/.test(text)) text = `'${text}`;
      return `"${text.replace(/"/g, '""')}"`;
    };
    const header = ['Code', 'Pack', 'Inscrits', 'Quota', 'Prix', 'Engagé', 'Remise', ...(margin ? ['Marge'] : [])];
    const lines = d.packs.map((p) => [p.code, p.name, p.enrolledCount, p.quota, p.packPrice, p.totalCommittedRevenue,
      p.totalDiscountGranted, ...(margin ? [p.estimatedTotalMargin] : [])]);
    const csv = '\uFEFF' + [header, ...lines].map((l) => l.map(cell).join(';')).join('\r\n');
    saveAs(new Blob([csv], { type: 'text/csv;charset=utf-8' }), 'bilan-packs.csv');
  }

  print(): void {
    window.print();
  }

  ngOnInit(): void {
    this.service.getDashboard().subscribe({
      next: (d) => this.dashboard.set(d),
      error: () => this.alerts.showError('Impossible de charger le bilan des packs.'),
    });
  }
}
