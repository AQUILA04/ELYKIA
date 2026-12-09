import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineSessionRow, TontineV2Service, apiMessage, fcfa } from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-sessions',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Sessions & membres · Unicité par agence et par année"
        title="Sessions de tontine"
        subtitle="Une session s'ouvre, collecte, se clôture automatiquement à sa date de fin, puis se solde."
        icon="event_repeat"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/closure">Préparation clôture</a>
          <button type="button" class="tontine-btn tontine-btn--primary" (click)="showCreate.set(!showCreate())">
            {{ showCreate() ? 'Fermer le formulaire' : 'Session extraordinaire' }}
          </button>
        </div>
      </ely-page-header>

      @if (showCreate()) {
        <section class="tontine-card">
          <div class="tontine-sec-head">
            <h2>Créer une session extraordinaire</h2>
          </div>
          <div class="tontine-grid2">
            <label class="tontine-field">
              <span>Nom de la session</span>
              <input class="tontine-input" [(ngModel)]="formName" placeholder="Ex. Tabaski 2026" />
            </label>
            <label class="tontine-field">
              <span>Code (optionnel)</span>
              <input class="tontine-input tontine-mono" [(ngModel)]="formCode" placeholder="TABASKI-2026" />
            </label>
            <label class="tontine-field">
              <span>Début de collecte</span>
              <input class="tontine-input tontine-mono" type="date" [(ngModel)]="formStartDate" />
            </label>
            <label class="tontine-field">
              <span>Fin de collecte (clôture auto)</span>
              <input class="tontine-input tontine-mono" type="date" [(ngModel)]="formEndDate" />
            </label>
          </div>
          <div class="tontine-note">
            <span>La part société suit la règle unique V3 : une mise par mois entamé, puis une par bloc de 31 jours.</span>
          </div>
          <div class="tontine-actions">
            <button type="button" class="tontine-btn" (click)="showCreate.set(false)">Annuler</button>
            <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="saving()" (click)="createSession()">
              Créer la session
            </button>
          </div>
        </section>
      }

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <ely-segmented
            [options]="kindOptions"
            [value]="kindFilter()"
            ariaLabel="Type de session"
            (valueChange)="onKindChange($event)"
          />
          <select class="tontine-input" [ngModel]="statusFilter()" (ngModelChange)="onStatusChange($event)" aria-label="État">
            <option value="">Tous les états</option>
            <option value="ACTIVE">Ouverte</option>
            <option value="CLOSED">Collecte close</option>
            <option value="ENDED">Soldée</option>
          </select>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des sessions" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucune session trouvée" description="Modifiez vos filtres ou créez une session extraordinaire." icon="event_repeat" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th>Session</th>
                  <th>Code</th>
                  <th>Type</th>
                  <th>État</th>
                  <th>Début</th>
                  <th>Fin effective</th>
                  <th class="tontine-num">Revenu société</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (row of pageData().content; track row.id) {
                  <tr>
                    <td><strong>{{ row.name }}</strong></td>
                    <td class="tontine-mono">{{ row.code || '—' }}</td>
                    <td><ely-pill [tone]="row.kind === 'ANNUAL' ? 'primary' : 'info'">{{ row.kind === 'ANNUAL' ? 'Annuelle' : 'Extraordinaire' }}</ely-pill></td>
                    <td><ely-pill [tone]="row.status === 'ACTIVE' ? 'ok' : row.status === 'CLOSED' ? 'warn' : 'neutral'">{{ labelStatus(row.status) }}</ely-pill></td>
                    <td class="tontine-mono">{{ row.startDate }}</td>
                    <td class="tontine-mono">{{ row.effectiveEndDate }} @if (row.autoCloseEnabled) { <span class="tontine-muted">· auto</span> }</td>
                    <td class="tontine-num">{{ money(row.totalRevenue) }}</td>
                    <td>
                      <div class="tontine-actions">
                        <a class="tontine-link" routerLink="/tontine/members" [queryParams]="{ sessionId: row.id }">Membres</a>
                        <a class="tontine-link" routerLink="/tontine/closure" [queryParams]="{ sessionId: row.id }">Clôture</a>
                      </div>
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
export class TontineSessionsComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly showCreate = signal(false);
  readonly kindFilter = signal<'ALL' | 'ANNUAL' | 'EXTRA'>('ALL');
  readonly statusFilter = signal('');
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineSessionRow>>(emptyElyPage());

  formName = '';
  formCode = '';
  formStartDate = '';
  formEndDate = '';

  readonly kindOptions: readonly ElySegmentedOption<'ALL' | 'ANNUAL' | 'EXTRA'>[] = [
    { value: 'ALL', label: 'Toutes' },
    { value: 'ANNUAL', label: 'Annuelles' },
    { value: 'EXTRA', label: 'Extraordinaires' },
  ];

  ngOnInit(): void {
    this.load();
  }

  onKindChange(kind: 'ALL' | 'ANNUAL' | 'EXTRA'): void {
    this.kindFilter.set(kind);
    this.page.set(0);
    this.load();
  }

  onStatusChange(status: string): void {
    this.statusFilter.set(status);
    this.page.set(0);
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api
      .sessions({
        kind: this.kindFilter() === 'ALL' ? undefined : this.kindFilter(),
        status: this.statusFilter() || undefined,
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
          this.alerts.showError(apiMessage(err, 'Impossible de charger les sessions.'));
        },
      });
  }

  createSession(): void {
    if (!this.formName.trim() || !this.formStartDate || !this.formEndDate) {
      this.alerts.showWarning('Renseignez le nom et les dates de début et de fin.');
      return;
    }
    this.saving.set(true);
    this.api
      .createExtraSession({
        name: this.formName.trim(),
        code: this.formCode.trim() || undefined,
        startDate: this.formStartDate,
        endDate: this.formEndDate,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.showCreate.set(false);
          this.formName = '';
          this.formCode = '';
          this.alerts.showSuccess('Session extraordinaire créée.');
          this.load();
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, 'Création de session refusée.'));
        },
      });
  }

  money(v: number): string {
    return fcfa(v);
  }

  labelStatus(s: string): string {
    if (s === 'ACTIVE') return 'Ouverte';
    if (s === 'CLOSED') return 'Collecte close';
    if (s === 'ENDED') return 'Soldée';
    return s;
  }
}
