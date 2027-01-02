import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineMemberRow, TontineV2Service, apiMessage, fcfa } from '../../tontine-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-society-share',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Cotisations · Règle unique V3"
        title="Part société"
        subtitle="Une mise par mois entamé, puis une mise par bloc de 31 jours. Validez individuellement ou en masse."
        icon="percent"
      >
        <div header-actions class="tontine-actions">
          <button
            type="button"
            class="tontine-btn tontine-btn--primary"
            [disabled]="selectedIds().size === 0 || busy()"
            (click)="validateBatch()"
          >
            Valider la sélection ({{ selectedIds().size }})
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-kpis" aria-label="Règle V3">
        <ely-kpi-card label="Politique active" value="V3" subtext="Règle unique pour toutes les sessions" tone="primary" />
        <ely-kpi-card label="Membres sélectionnés" [value]="String(selectedIds().size)" tone="accent" />
      </section>

      <section class="tontine-card">
        <div class="tontine-note">
          <span>
            La décision du chef de recouvrement sur un réajustement prime sur le commercial et résiste aux collectes ultérieures.
          </span>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des parts société" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucun membre trouvé" icon="percent" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th></th>
                  <th>Membre</th>
                  <th>Commercial</th>
                  <th class="tontine-num">Cotisé</th>
                  <th class="tontine-num">Part société</th>
                  <th class="tontine-num">Disponible</th>
                  <th>Statut</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                @for (m of pageData().content; track m.id) {
                  <tr>
                    <td>
                      <input
                        type="checkbox"
                        [checked]="selectedIds().has(m.id)"
                        (change)="toggle(m.id)"
                        [attr.aria-label]="'Sélectionner ' + m.clientName"
                      />
                    </td>
                    <td><a class="tontine-link" [routerLink]="['/tontine/members', m.id]">{{ m.clientName }}</a></td>
                    <td class="tontine-mono">{{ m.commercialUsername || '—' }}</td>
                    <td class="tontine-num">{{ money(m.totalContribution) }}</td>
                    <td class="tontine-num">{{ money(m.societyShare) }}</td>
                    <td class="tontine-num">{{ money(m.availableContribution) }}</td>
                    <td><ely-pill [tone]="m.societyShareStatus === 'AUTO' ? 'warn' : 'ok'">{{ m.societyShareStatus | statusFr }}</ely-pill></td>
                    <td>
                      <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="validateOne(m.id)">
                        Valider
                      </button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <ely-paginator
            [pageIndex]="pageData().page.number"
            [pageSize]="pageData().page.size"
            [totalElements]="pageData().page.totalElements"
            [totalPages]="pageData().page.totalPages"
            (pageChange)="onPageChange($event)"
          />
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineSocietyShareComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly String = String;
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly selectedIds = signal<Set<number>>(new Set());
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineMemberRow>>(emptyElyPage());

  ngOnInit(): void {
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.members({ page: this.page(), size: this.size() }).subscribe({
      next: (data) => {
        this.pageData.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger les parts société.'));
      },
    });
  }

  toggle(id: number): void {
    const next = new Set(this.selectedIds());
    if (next.has(id)) next.delete(id);
    else next.add(id);
    this.selectedIds.set(next);
  }

  validateOne(memberId: number): void {
    this.busy.set(true);
    this.api.validateSocietyShare(memberId).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Part société validée.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Validation refusée.'));
      },
    });
  }

  validateBatch(): void {
    const ids = Array.from(this.selectedIds());
    if (ids.length === 0) return;
    this.busy.set(true);
    this.api.validateSocietyShareBatch(ids).subscribe({
      next: (res) => {
        this.busy.set(false);
        this.selectedIds.set(new Set());
        this.alerts.showSuccess(`${res.validatedCount} part(s) société validée(s).`);
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Validation en masse refusée.'));
      },
    });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
