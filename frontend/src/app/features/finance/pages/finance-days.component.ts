import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { CommercialDayRow, CommercialDaySummary, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-days',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Journées des commerciaux"
        subtitle="À verser, versé et écart de chaque commercial pour la date choisie."
        icon="calendar_today">
        <a elyHeaderActions class="finance-btn finance-btn--primary" routerLink="/finance/counter">Recevoir un versement</a>
      </ely-page-header>
      <div class="finance-kpis">
        <ely-kpi-card label="À verser" [value]="fcfa(summary()?.amountDue)" tone="primary" />
        <ely-kpi-card label="Versé" [value]="fcfa(summary()?.amountDeposited)" tone="ok" />
        <ely-kpi-card label="Écart" [value]="fcfa(summary()?.gapAmount)" tone="warn" />
        <ely-kpi-card label="Journées ouvertes" [value]="'' + (summary()?.unsettledDays ?? 0)" tone="late" />
      </div>
      <section class="finance-card">
        <label class="finance-field">Date
          <input class="finance-input" type="date" [ngModel]="date()" (ngModelChange)="changeDate($event)" />
        </label>
      </section>
      <ely-data-table title="Journées">
        @if (loading()) {
          <ely-empty-state title="Chargement" icon="hourglass_empty" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state title="Aucune journée" subtitle="Aucun encaissement terrain n'est enregistré pour cette date." icon="inbox" />
        } @else {
          <table class="finance-table">
            <thead>
              <tr>
                <th>Commercial</th><th>État</th>
                <th class="finance-num">À verser</th><th class="finance-num">Versé</th><th class="finance-num">Écart</th><th></th>
              </tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.commercialUsername) {
                <tr>
                  <td>{{ row.commercialUsername }}</td>
                  <td>{{ stateLabel(row.state) }}</td>
                  <td class="finance-num">{{ fcfa(row.amountDue) }}</td>
                  <td class="finance-num">{{ fcfa(row.amountDeposited) }}</td>
                  <td class="finance-num">{{ fcfa(row.gapAmount) }}</td>
                  <td><a [routerLink]="['/finance/days', row.commercialUsername, row.businessDate]">Voir</a></td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter
          [pageIndex]="page().page.number"
          [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements"
          [totalPages]="page().page.totalPages"
          (pageChange)="changePage($event.page, $event.size)" />
      </ely-data-table>
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceDaysComponent implements OnInit {
  private readonly api = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);
  readonly fcfa = fcfa;
  readonly date = signal(new Date().toISOString().slice(0, 10));
  readonly page = signal<ElyPage<CommercialDayRow>>(emptyElyPage());
  readonly summary = signal<CommercialDaySummary | null>(null);
  readonly loading = signal(false);

  ngOnInit(): void {
    this.load(0, 20);
  }

  changeDate(value: string): void {
    this.date.set(value);
    this.load(0, this.page().page.size);
  }

  changePage(page: number, size: number): void {
    this.load(page, size);
  }

  stateLabel(state: string): string {
    switch (state) {
      case 'OPEN': return 'Ouverte';
      case 'DEPOSITED': return 'Versée';
      case 'GAP_PENDING': return 'Écart à décider';
      case 'DEFERRED': return 'Reporté';
      case 'SETTLED': return 'Soldée';
      default: return state;
    }
  }

  private load(page: number, size: number): void {
    this.loading.set(true);
    this.api.daySummary(this.date()).subscribe({
      next: (summary) => this.summary.set(summary),
      error: () => this.summary.set(null),
    });
    this.api.listDays(this.date(), page, size).subscribe({
      next: (rows) => {
        this.page.set(rows);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Les journées n’ont pas pu être chargées.'));
      },
    });
  }
}
