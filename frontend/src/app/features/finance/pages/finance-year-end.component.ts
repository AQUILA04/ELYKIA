import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { Observable } from 'rxjs';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPanelComponent,
  ElyPillComponent,
  ElyPillTone,
  ElySegmentedComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';
import {
  FiscalAgency,
  FiscalCheck,
  FiscalOverview,
  FiscalYearService,
  FiscalYearStatus,
  YearEndReadiness,
  frDate,
} from '../fiscal-year.service';

const STATUS: Record<FiscalYearStatus, { label: string; tone: ElyPillTone }> = {
  UPCOMING: { label: 'À venir', tone: 'neutral' },
  OPEN: { label: 'Ouvert', tone: 'info' },
  PREPARING: { label: 'En préparation', tone: 'warn' },
  CLOSING: { label: 'En clôture', tone: 'late' },
  CLOSED: { label: 'Clos', tone: 'ok' },
};

@Component({
  selector: 'app-finance-year-end',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    NgxPermissionsModule,
    ElyEmptyStateComponent,
    ElyKpiCardComponent,
    ElyPageHeaderComponent,
    ElyPanelComponent,
    ElyPillComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Exercice"
        title="Clôture de l'exercice"
        subtitle="Chaque agence clôt son année, puis l'entreprise. Un exercice clos refuse toute écriture de caisse de l'année."
        icon="event_available">
        <a elyHeaderActions class="finance-btn" routerLink="/finance/year-end/settings">Calendrier et paramètres</a>
      </ely-page-header>

      @if (yearOptions().length > 1) {
        <div>
          <ely-segmented
            ariaLabel="Exercice"
            [options]="yearOptions()"
            [value]="selected()"
            (valueChange)="select($event)" />
        </div>
      }

      @if (overview(); as sheet) {
        <div class="finance-kpis">
          <ely-kpi-card
            label="Exercice"
            [value]="'' + sheet.year"
            [subtext]="status().label"
            [tone]="sheet.status === 'CLOSED' ? 'ok' : 'primary'" />
          <ely-kpi-card label="Dernier jour ouvré" [value]="date(sheet.lastWorkingDay)" [subtext]="countdown()" />
          <ely-kpi-card
            label="Agences closes"
            [value]="sheet.closedAgencyCount + ' / ' + sheet.agencyCount"
            [tone]="sheet.closedAgencyCount === sheet.agencyCount ? 'ok' : 'warn'" />
          <ely-kpi-card
            label="Période complémentaire"
            [value]="date(sheet.complementaryEnd)"
            [subtext]="'Du ' + date(sheet.complementaryStart) + ' à cette date'" />
        </div>

        @if (readiness(); as figures) {
          <ely-panel
            title="Soldes à traiter avant la clôture"
            [subtitle]="figures.agencyId ? 'Situation du jour de votre agence.' : 'Situation du jour, toutes agences.'">
            <div class="finance-kpis">
              <ely-kpi-card label="Dettes du personnel ouvertes" [value]="money(figures.openStaffDebts)" />
              @if (figures.payrollTotalOutstanding !== null) {
                <ely-kpi-card
                  label="Avances et prêts en cours"
                  [value]="money(figures.payrollTotalOutstanding)"
                  [subtext]="
                    'Avances ' + money(figures.payrollAdvancesOutstanding) + ' · Prêts ' + money(figures.payrollLoansOutstanding)
                  " />
              }
              <ely-kpi-card label="Avoirs des commerciaux" [value]="money(figures.commercialCreditBalances)" />
              <ely-kpi-card label="Soldes des comptes clients" [value]="money(figures.clientAccountsBalance)" />
              <ely-kpi-card
                label="Clients archivés"
                [value]="'' + figures.archivedClientsCount"
                [subtext]="figures.activeClientsCount + ' actifs · ' + figures.dormantClientsCount + ' dormants'" />
            </div>
          </ely-panel>
        } @else if (readinessFailed()) {
          <ely-panel title="Soldes à traiter avant la clôture">
            <div class="finance-actions">
              <span class="finance-muted">Les soldes n’ont pas pu être chargés.</span>
              <button type="button" class="finance-btn" (click)="loadReadiness()">Réessayer</button>
            </div>
          </ely-panel>
        }

        @for (agency of sheet.agencies; track agency.agencyId) {
          <ely-panel [title]="agency.name" [subtitle]="agencySubtitle(agency)">
            <ely-pill elyPanelAction [tone]="agency.closed ? 'ok' : 'warn'">
              {{ agency.closed ? 'Close' : 'Ouverte' }}
            </ely-pill>

            <table class="finance-table">
              <thead>
                <tr><th>Point à vérifier</th><th>Importance</th><th>État</th><th></th></tr>
              </thead>
              <tbody>
                @for (check of agency.checks; track check.code) {
                  <tr>
                    <td>
                      {{ check.label }}
                      @if (check.confirmedBy) {
                        <div class="finance-muted">Attesté par {{ check.confirmedBy }} le {{ date(check.confirmedAt) }}</div>
                      }
                    </td>
                    <td>{{ check.blocking ? 'Bloquant' : 'Conseillé' }}</td>
                    <td>
                      <ely-pill [tone]="check.passed ? 'ok' : check.blocking ? 'late' : 'warn'">
                        {{ check.passed ? 'Fait' : 'À traiter' }}
                      </ely-pill>
                    </td>
                    <td>
                      <div class="finance-actions">
                        @if (check.route) {
                          <a class="finance-btn" [routerLink]="check.route">Ouvrir</a>
                        }
                        @if (check.manual && !agency.closed && canConfirm()) {
                          <ng-container *ngxPermissionsOnly="['ROLE_YEAR_CLOSE_AGENCY', 'ROLE_YEAR_CLOSE']">
                            <button type="button" class="finance-btn" [disabled]="busy()" (click)="confirm(agency, check)">
                              {{ check.passed ? 'Annuler' : 'Confirmer' }}
                            </button>
                          </ng-container>
                        }
                      </div>
                    </td>
                  </tr>
                }
              </tbody>
            </table>

            <div class="finance-actions">
              @if (agency.closed) {
                <ng-container *ngxPermissionsOnly="'ROLE_YEAR_REOPEN'">
                  @if (sheet.status !== 'CLOSED') {
                    <button type="button" class="finance-btn" [disabled]="busy()" (click)="reopenAgency(agency)">
                      Rouvrir l'agence
                    </button>
                  }
                </ng-container>
              } @else {
                <ng-container *ngxPermissionsOnly="['ROLE_YEAR_CLOSE_AGENCY', 'ROLE_YEAR_CLOSE']">
                  <button
                    type="button"
                    class="finance-btn finance-btn--primary"
                    [disabled]="busy() || blockers(agency) > 0"
                    (click)="closeAgency(agency)">
                    Clôturer l'agence
                  </button>
                  @if (blockers(agency) > 0) {
                    <span class="finance-muted">{{ blockers(agency) }} point(s) bloquant(s) à traiter</span>
                  }
                </ng-container>
              }
            </div>
          </ely-panel>
        } @empty {
          <ely-empty-state title="Aucune agence active" icon="store" />
        }

        <ely-panel title="Clôture de l'entreprise" [subtitle]="companySubtitle()">
          <div class="finance-actions">
            @if (sheet.status === 'CLOSED') {
              <ng-container *ngxPermissionsOnly="'ROLE_YEAR_REOPEN'">
                <button type="button" class="finance-btn" [disabled]="busy()" (click)="reopenCompany()">
                  Rouvrir l'exercice
                </button>
              </ng-container>
            } @else {
              <ng-container *ngxPermissionsOnly="'ROLE_YEAR_CLOSE'">
                <button
                  type="button"
                  class="finance-btn finance-btn--primary"
                  [disabled]="busy() || !companyReady()"
                  (click)="closeCompany()">
                  Clôturer l'exercice {{ sheet.year }}
                </button>
              </ng-container>
            }
          </div>
        </ely-panel>
      } @else {
        <ely-empty-state
          [title]="failed() ? 'La clôture n’a pas pu être chargée' : 'Chargement de l’exercice'"
          [loading]="!failed()"
          icon="error" />
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceYearEndComponent implements OnInit {
  private readonly service = inject(FiscalYearService);
  private readonly alerts = inject(AlertService);

  readonly years = signal<number[]>([]);
  readonly selected = signal('');
  readonly overview = signal<FiscalOverview | null>(null);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly readiness = signal<YearEndReadiness | null>(null);
  readonly readinessFailed = signal(false);

  readonly yearOptions = computed(() => this.years().map((year) => ({ value: String(year), label: String(year) })));
  readonly status = computed(() => STATUS[this.overview()?.status ?? 'OPEN']);
  /** Les attestations s'ouvrent au 1er décembre de l'exercice. */
  readonly canConfirm = computed(() => ['PREPARING', 'CLOSING'].includes(this.overview()?.status ?? ''));
  readonly companyReady = computed(() => {
    const sheet = this.overview();
    return !!sheet && sheet.status === 'CLOSING' && sheet.closedAgencyCount === sheet.agencyCount;
  });
  readonly countdown = computed(() => {
    const days = this.overview()?.daysToLastWorkingDay ?? 0;
    return days > 0 ? `Dans ${days} jour(s)` : 'Passé ou aujourd’hui';
  });
  readonly companySubtitle = computed(() => {
    const sheet = this.overview();
    if (!sheet) {
      return null;
    }
    if (sheet.status === 'CLOSED') {
      return `Exercice clos par ${sheet.closedBy} le ${frDate(sheet.closedAt)}`;
    }
    return this.companyReady()
      ? 'Toutes les agences sont closes : l’exercice peut être clos.'
      : 'Possible une fois l’année terminée et toutes les agences closes.';
  });

  loadReadiness(): void {
    this.readinessFailed.set(false);
    this.service.readiness().subscribe({
      next: (figures) => this.readiness.set(figures),
      error: () => this.readinessFailed.set(true),
    });
  }

  ngOnInit(): void {
    this.loadReadiness();
    this.service.years().subscribe({
      next: (result) => {
        this.years.set(result.years);
        this.select(String(result.current));
      },
      error: (error) => this.fail(error),
    });
  }

  select(year: string): void {
    this.selected.set(year);
    this.overview.set(null);
    this.failed.set(false);
    this.service.overview(Number(year)).subscribe({
      next: (sheet) => this.overview.set(sheet),
      error: (error) => this.fail(error),
    });
  }

  money(value: number | null): string {
    return fcfa(value ?? 0);
  }

  date(value: string | null): string {
    return frDate(value);
  }

  blockers(agency: FiscalAgency): number {
    return agency.checks.filter((check) => check.blocking && !check.passed).length;
  }

  agencySubtitle(agency: FiscalAgency): string | null {
    if (agency.closed) {
      return `Close par ${agency.closedBy} le ${frDate(agency.closedAt)}`;
    }
    return agency.reopenReason ? `Rouverte : ${agency.reopenReason}` : null;
  }

  confirm(agency: FiscalAgency, check: FiscalCheck): void {
    this.run(this.service.confirm(this.year(), agency.agencyId, check.code, !check.passed), 'Point mis à jour.');
  }

  async closeAgency(agency: FiscalAgency): Promise<void> {
    const confirmed = await this.alerts.showConfirmation(
      'Clôturer l’agence',
      `L’agence ${agency.name} ne pourra plus saisir d’écriture de caisse en ${this.year()}.`,
      'Clôturer',
    );
    if (confirmed) {
      this.run(this.service.closeAgency(this.year(), agency.agencyId), 'L’agence est close.');
    }
  }

  async closeCompany(): Promise<void> {
    const confirmed = await this.alerts.showConfirmation(
      'Clôturer l’exercice',
      `L’exercice ${this.year()} sera clos pour toute l’entreprise.`,
      'Clôturer',
    );
    if (confirmed) {
      this.run(this.service.closeCompany(this.year()), 'L’exercice est clos.');
    }
  }

  async reopenAgency(agency: FiscalAgency): Promise<void> {
    const reason = await this.askReason(`Rouvrir l’agence ${agency.name}`);
    if (reason) {
      this.run(this.service.reopenAgency(this.year(), agency.agencyId, reason), 'L’agence est rouverte.');
    }
  }

  async reopenCompany(): Promise<void> {
    const reason = await this.askReason(`Rouvrir l’exercice ${this.year()}`);
    if (reason) {
      this.run(this.service.reopenCompany(this.year(), reason), 'L’exercice est rouvert.');
    }
  }

  private year(): number {
    return Number(this.selected());
  }

  private askReason(title: string): Promise<string | null> {
    return this.alerts.showPrompt({ title, message: 'Le motif est conservé avec l’exercice.', inputLabel: 'Motif', minLength: 3 });
  }

  private run(request: Observable<FiscalOverview>, success: string): void {
    this.busy.set(true);
    request.subscribe({
      next: (sheet) => {
        this.overview.set(sheet);
        this.busy.set(false);
        this.alerts.showSuccess(success);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'L’action n’a pas pu être faite.'));
      },
    });
  }

  private fail(error: unknown): void {
    this.failed.set(true);
    this.alerts.showError(apiMessage(error, 'La clôture n’a pas pu être chargée.'));
  }
}
