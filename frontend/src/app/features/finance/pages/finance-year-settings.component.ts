import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElyPanelComponent, ElySegmentedComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { apiMessage } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';
import { FiscalOverview, FiscalYearService, Holiday, frDate } from '../fiscal-year.service';

@Component({
  selector: 'app-finance-year-settings',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    NgxPermissionsModule,
    ElyEmptyStateComponent,
    ElyPageHeaderComponent,
    ElyPanelComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Exercice"
        title="Calendrier et paramètres"
        subtitle="Les jours fériés fixent le dernier jour ouvré de l'année ; la période complémentaire suit le 31 décembre."
        icon="edit_calendar">
        <a elyHeaderActions class="finance-btn" routerLink="/finance/year-end">Suivi de la clôture</a>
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
        <ely-panel
          title="Période complémentaire"
          [subtitle]="'Dernier jour ouvré ' + sheet.year + ' : ' + date(sheet.lastWorkingDay)">
          <div class="finance-actions">
            <label class="finance-field">Fin de la période complémentaire
              <input
                class="finance-input"
                type="date"
                name="complementaryEnd"
                [min]="sheet.complementaryStart"
                [max]="(sheet.year + 1) + '-01-31'"
                [ngModel]="complementaryEnd()"
                (ngModelChange)="complementaryEnd.set($event)" />
            </label>
            <ng-container *ngxPermissionsOnly="'ROLE_YEAR_CLOSE'">
              <button
                type="button"
                class="finance-btn finance-btn--primary"
                [disabled]="busy() || sheet.status === 'CLOSED' || !complementaryEnd()"
                (click)="saveComplementaryEnd()">
                Enregistrer
              </button>
            </ng-container>
          </div>
        </ely-panel>

        <ely-panel title="Jours fériés" subtitle="Les dimanches sont déjà non ouvrés.">
          <ng-container *ngxPermissionsOnly="'ROLE_YEAR_CLOSE'">
            <div class="finance-form">
              <label class="finance-field">Date
                <input class="finance-input" type="date" name="holidayDate" [ngModel]="date_()" (ngModelChange)="date_.set($event)" />
              </label>
              <label class="finance-field">Nom
                <input class="finance-input" name="holidayLabel" [ngModel]="label()" (ngModelChange)="label.set($event)" />
              </label>
              <button type="button" class="finance-btn" [disabled]="busy() || !date_() || !label().trim()" (click)="add()">
                Ajouter
              </button>
            </div>
          </ng-container>

          @if (holidays().length) {
            <table class="finance-table">
              <thead><tr><th>Date</th><th>Nom</th><th></th></tr></thead>
              <tbody>
                @for (holiday of holidays(); track holiday.id) {
                  <tr>
                    <td>{{ date(holiday.date) }}</td>
                    <td>{{ holiday.label }}</td>
                    <td>
                      <ng-container *ngxPermissionsOnly="'ROLE_YEAR_CLOSE'">
                        <button type="button" class="finance-btn" [disabled]="busy()" (click)="remove(holiday)">Retirer</button>
                      </ng-container>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <ely-empty-state title="Aucun jour férié saisi" icon="event" />
          }
        </ely-panel>
      } @else {
        <ely-empty-state
          [title]="failed() ? 'Les paramètres n’ont pas pu être chargés' : 'Chargement des paramètres'"
          [loading]="!failed()"
          icon="error" />
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceYearSettingsComponent implements OnInit {
  private readonly service = inject(FiscalYearService);
  private readonly alerts = inject(AlertService);

  readonly years = signal<number[]>([]);
  readonly selected = signal('');
  readonly overview = signal<FiscalOverview | null>(null);
  readonly holidays = signal<Holiday[]>([]);
  readonly complementaryEnd = signal('');
  readonly date_ = signal('');
  readonly label = signal('');
  readonly busy = signal(false);
  readonly failed = signal(false);

  readonly yearOptions = computed(() => this.years().map((year) => ({ value: String(year), label: String(year) })));

  ngOnInit(): void {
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
    this.failed.set(false);
    this.loadOverview();
    this.service.holidays(Number(year)).subscribe({
      next: (days) => this.holidays.set(days),
      error: (error) => this.fail(error),
    });
  }

  date(value: string): string {
    return frDate(value);
  }

  saveComplementaryEnd(): void {
    this.busy.set(true);
    this.service.updateSettings(Number(this.selected()), this.complementaryEnd()).subscribe({
      next: (sheet) => {
        this.apply(sheet);
        this.busy.set(false);
        this.alerts.showSuccess('La période complémentaire est enregistrée.');
      },
      error: (error) => this.refuse(error),
    });
  }

  add(): void {
    this.busy.set(true);
    this.service.addHoliday(this.date_(), this.label().trim()).subscribe({
      next: () => {
        this.date_.set('');
        this.label.set('');
        this.busy.set(false);
        this.select(this.selected());
      },
      error: (error) => this.refuse(error),
    });
  }

  async remove(holiday: Holiday): Promise<void> {
    if (!(await this.alerts.showDeleteConfirmation(`Retirer « ${holiday.label} » du calendrier ?`))) {
      return;
    }
    this.busy.set(true);
    this.service.deleteHoliday(holiday.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.select(this.selected());
      },
      error: (error) => this.refuse(error),
    });
  }

  private loadOverview(): void {
    this.service.overview(Number(this.selected())).subscribe({
      next: (sheet) => this.apply(sheet),
      error: (error) => this.fail(error),
    });
  }

  private apply(sheet: FiscalOverview): void {
    this.overview.set(sheet);
    this.complementaryEnd.set(sheet.complementaryEnd);
  }

  private refuse(error: unknown): void {
    this.busy.set(false);
    this.alerts.showError(apiMessage(error, 'L’action n’a pas pu être faite.'));
  }

  private fail(error: unknown): void {
    this.failed.set(true);
    this.overview.set(null);
    this.alerts.showError(apiMessage(error, 'Les paramètres n’ont pas pu être chargés.'));
  }
}
