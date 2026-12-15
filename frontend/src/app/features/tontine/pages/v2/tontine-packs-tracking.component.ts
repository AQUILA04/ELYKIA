import { CommonModule, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineMemberProgressRow,
  TontinePackProgressStatus,
  TontinePackV2Service,
} from '../../services/tontine-pack-v2.service';

/**
 * Suivi de collecte & membres en retard sur les packs (`/tontine/packs/tracking`) — Lot 3.3.
 */
@Component({
  selector: 'app-tontine-packs-tracking',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, DecimalPipe, FormsModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent, ElyPillComponent],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-tracking">
      <ely-page-header
        surtitle="TONTINE · PACKS"
        title="Suivi de collecte des packs"
        subtitle="Les membres en retard de collecte apparaissent en priorité pour orienter les tournées."
        icon="trending_up"
      >
        <div header-actions class="tp-actions">
          <a class="tp-btn" routerLink="/tontine/packs">Catalogue packs</a>
          <a class="tp-btn" routerLink="/tontine/packs/needs">Besoins articles</a>
        </div>
      </ely-page-header>

      <section class="tontine-kpis">
        <ely-kpi-card label="Membres pack" [value]="'' + rows().length" icon="groups" />
        <ely-kpi-card label="En retard" [value]="'' + countBy('BEHIND')" icon="warning" />
        <ely-kpi-card label="Dans les temps" [value]="'' + countBy('ON_TRACK')" icon="schedule" />
        <ely-kpi-card label="Pack atteint" [value]="'' + countBy('PACK_REACHED')" icon="check_circle" />
      </section>

      <section class="tontine-card">
        <div class="tp-toolbar">
          <label class="tp-field">
            <span>Commercial</span>
            <input class="tp-input" type="text" placeholder="Nom d'utilisateur…" [(ngModel)]="commercialFilter" />
          </label>
          <button type="button" class="tp-btn tp-btn--primary" (click)="load()" [disabled]="loading()">
            {{ loading() ? 'Chargement…' : 'Filtrer' }}
          </button>
        </div>

        <ely-data-table>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Client</th>
                <th>Commercial</th>
                <th>Pack</th>
                <th>Prix pack</th>
                <th>Disponible</th>
                <th>Projection fin</th>
                <th>Manque prévu</th>
                <th>Avancement</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              @for (r of rows(); track r.memberId) {
                <tr>
                  <td>
                    <a [routerLink]="['/tontine/members', r.memberId]"><strong>{{ r.clientName }}</strong></a>
                    @if (r.clientPhone) {
                      <div class="tp-muted tp-mono">{{ r.clientPhone }}</div>
                    }
                  </td>
                  <td>{{ r.commercialUsername || '—' }}</td>
                  <td><strong>{{ r.packName }}</strong> <span class="tp-muted tp-mono">{{ r.packCode }}</span></td>
                  <td class="tp-mono">{{ r.packPrice | number:'1.0-0' }} F</td>
                  <td class="tp-mono">{{ r.availableContribution | number:'1.0-0' }} F</td>
                  <td class="tp-mono">{{ r.projectedBalance | number:'1.0-0' }} F</td>
                  <td class="tp-mono">{{ r.shortfall | number:'1.0-0' }} F</td>
                  <td class="tp-mono"><strong>{{ r.progressPercent }} %</strong></td>
                  <td><ely-pill [tone]="tone(r.status)">{{ label(r.status) }}</ely-pill></td>
                </tr>
              } @empty {
                <tr><td colspan="9" class="tp-muted">Aucun membre inscrit en formule Pack pour cette session.</td></tr>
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
      .tp-actions, .tp-toolbar { display: flex; gap: 10px; flex-wrap: wrap; align-items: flex-end; }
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
      .tp-mono { font-family: var(--ely-font-mono); }
      .tp-muted { font-size: 12px; color: var(--ely-text-muted); }
    `,
  ],
})
export class TontinePacksTrackingComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly rows = signal<TontineMemberProgressRow[]>([]);
  readonly loading = signal(false);
  commercialFilter = '';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.service.listTracking(null, this.commercialFilter.trim() || null, null).subscribe({
      next: (list) => {
        this.rows.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alerts.showError('Impossible de charger le suivi de collecte des packs.');
      },
    });
  }

  countBy(status: TontinePackProgressStatus): number {
    return this.rows().filter((r) => r.status === status).length;
  }

  label(status: TontinePackProgressStatus): string {
    switch (status) {
      case 'BEHIND': return 'En retard';
      case 'ON_TRACK': return 'Dans les temps';
      case 'PACK_REACHED': return 'Pack atteint';
    }
  }

  tone(status: TontinePackProgressStatus): 'late' | 'accent' | 'ok' {
    switch (status) {
      case 'BEHIND': return 'late';
      case 'ON_TRACK': return 'accent';
      case 'PACK_REACHED': return 'ok';
    }
  }
}
