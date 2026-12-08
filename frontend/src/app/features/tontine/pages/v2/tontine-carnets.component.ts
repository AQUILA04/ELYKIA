import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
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
import { TontineMemberRow, TontineV2Service, apiMessage, downloadBlob, fcfa } from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-carnets',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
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
        surtitle="Cotisations · Contrôle physique"
        title="Contrôle de carnet"
        subtitle="Comparez le carnet papier au système, vérifiez les carnets en masse et éditez la fiche PDF de tournée."
        icon="fact_check"
      >
        <div header-actions class="tontine-actions">
          <button type="button" class="tontine-btn" (click)="exportPdf()">PDF de vérification</button>
          <button
            type="button"
            class="tontine-btn tontine-btn--primary"
            [disabled]="selectedIds().size === 0 || saving()"
            (click)="verifySelected()"
          >
            Vérifier la sélection ({{ selectedIds().size }})
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-kpis" aria-label="Synthèse carnets">
        <ely-kpi-card label="Membres affichés" [value]="String(pageData().page.totalElements)" tone="primary" />
        <ely-kpi-card label="Sélectionnés" [value]="String(selectedIds().size)" subtext="Prêts pour visa de carnet" tone="accent" />
      </section>

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <input class="tontine-input" [(ngModel)]="commercial" placeholder="Commercial (ex. COM003)" aria-label="Commercial" />
          <select class="tontine-input" [(ngModel)]="verifiedFilter" (ngModelChange)="applyFilters()" aria-label="État carnet">
            <option value="false">Non vérifiés uniquement</option>
            <option value="all">Tous les carnets</option>
            <option value="true">Déjà vérifiés</option>
          </select>
          <button type="button" class="tontine-btn" (click)="applyFilters()">Filtrer</button>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des carnets" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucun carnet à contrôler" icon="fact_check" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th></th>
                  <th>Membre</th>
                  <th>Commercial</th>
                  <th class="tontine-num">Cotisé</th>
                  <th class="tontine-num">Disponible</th>
                  <th>Carnet</th>
                </tr>
              </thead>
              <tbody>
                @for (m of pageData().content; track m.id) {
                  <tr>
                    <td>
                      <input
                        type="checkbox"
                        [disabled]="m.carnetVerified"
                        [checked]="selectedIds().has(m.id)"
                        (change)="toggle(m.id)"
                        [attr.aria-label]="'Sélectionner ' + m.clientName"
                      />
                    </td>
                    <td><a class="tontine-link" [routerLink]="['/tontine/members', m.id]">{{ m.clientName }}</a></td>
                    <td class="tontine-mono">{{ m.commercialUsername || '—' }}</td>
                    <td class="tontine-num">{{ money(m.totalContribution) }}</td>
                    <td class="tontine-num">{{ money(m.availableContribution) }}</td>
                    <td><ely-pill [tone]="m.carnetVerified ? 'ok' : 'warn'">{{ m.carnetVerified ? 'Vérifié' : 'À contrôler' }}</ely-pill></td>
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
export class TontineCarnetsComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly String = String;
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly selectedIds = signal<Set<number>>(new Set());
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineMemberRow>>(emptyElyPage());

  commercial = '';
  verifiedFilter: 'all' | 'true' | 'false' = 'false';

  ngOnInit(): void {
    this.load();
  }

  applyFilters(): void {
    this.page.set(0);
    this.selectedIds.set(new Set());
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    const carnetVerified = this.verifiedFilter === 'all' ? null : this.verifiedFilter === 'true';
    this.api
      .members({
        commercial: this.commercial.trim() || undefined,
        carnetVerified,
        page: this.page(),
        size: this.size(),
      })
      .subscribe({
        next: (data) => {
          this.pageData.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, 'Impossible de charger les carnets.'));
        },
      });
  }

  toggle(id: number): void {
    const next = new Set(this.selectedIds());
    if (next.has(id)) next.delete(id);
    else next.add(id);
    this.selectedIds.set(next);
  }

  verifySelected(): void {
    const ids = Array.from(this.selectedIds());
    if (ids.length === 0) return;
    this.saving.set(true);
    this.api.verifyCarnetsBatch(ids).subscribe({
      next: () => {
        this.saving.set(false);
        this.selectedIds.set(new Set());
        this.alerts.showSuccess(`${ids.length} carnet(s) vérifié(s).`);
        this.load();
      },
      error: (err) => {
        this.saving.set(false);
        this.alerts.showError(apiMessage(err, 'Vérification en masse refusée.'));
      },
    });
  }

  exportPdf(): void {
    this.api.carnetVerificationPdf(this.commercial.trim() || undefined).subscribe({
      next: (blob) => downloadBlob(blob, 'verification-carnets-tontine.pdf'),
      error: (err) => this.alerts.showError(apiMessage(err, 'Export PDF impossible.')),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
