import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { CATEGORY_LABEL, CommercialDayDetail, DaySheet, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-day',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        [title]="title()"
        subtitle="Encaissements qui composent l'à verser de cette journée."
        icon="receipt_long">
        <a elyHeaderActions class="finance-btn" routerLink="/finance/days">Journées</a>
        <a elyHeaderActions class="finance-btn finance-btn--primary" [routerLink]="['/finance/counter']" [queryParams]="{ commercial: username() }">Verser</a>
      </ely-page-header>
      @if (detail(); as row) {
        <section class="finance-card">
          <p>À verser {{ fcfa(row.day.amountDue) }} · Versé {{ fcfa(row.day.amountDeposited) }} · Écart {{ fcfa(row.day.gapAmount) }}</p>
        </section>
        @if (sheet()?.signed) {
          <section class="finance-card">
            <h2>Fin de journée signée</h2>
            <p>Crédit {{ fcfa(sheet()!.credit) }} · Tontine {{ fcfa(sheet()!.tontine) }} · Adhésions {{ fcfa(sheet()!.adhesion) }} · Droit d'entrée tontine {{ fcfa(sheet()!.tontineMembershipFee) }} · Contrôle terrain {{ fcfa(sheet()!.fieldControl) }}</p>
            @if (sheet()!.note) {
              <p>{{ sheet()!.note }}</p>
            }
          </section>
        }
        <ely-data-table title="Registre">
          @if (row.entries.length === 0) {
            <ely-empty-state title="Aucune ligne" icon="inbox" />
          } @else {
            <table class="finance-table">
              <thead><tr><th>Catégorie</th><th>Pièce</th><th class="finance-num">Montant</th></tr></thead>
              <tbody>
                @for (entry of row.entries; track entry.sourceId + entry.category) {
                  <tr>
                    <td>{{ category(entry.category) }}</td>
                    <td>{{ entry.sourceId }}</td>
                    <td class="finance-num">{{ fcfa(entry.amount) }}</td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </ely-data-table>
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceDayComponent implements OnInit {
  private readonly api = inject(FinanceDeskService);
  private readonly route = inject(ActivatedRoute);
  private readonly alerts = inject(AlertService);
  readonly fcfa = fcfa;
  readonly detail = signal<CommercialDayDetail | null>(null);
  readonly sheet = signal<DaySheet | null>(null);
  readonly username = signal('');
  readonly title = signal('Journée');

  ngOnInit(): void {
    const username = this.route.snapshot.paramMap.get('username') ?? '';
    const date = this.route.snapshot.paramMap.get('date') ?? '';
    this.username.set(username);
    this.title.set(`${username} · ${date}`);
    this.api.day(username, date).subscribe({
      next: (detail) => this.detail.set(detail),
      error: (error) => this.alerts.showError(apiMessage(error, 'La journée n’a pas pu être chargée.')),
    });
    this.api.daySheet(username, date).subscribe({
      next: (sheet) => this.sheet.set(sheet),
      error: () => this.sheet.set(null),
    });
  }

  category(code: string): string {
    return CATEGORY_LABEL[code] ?? code;
  }
}
