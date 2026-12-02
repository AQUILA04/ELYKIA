import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { FinanceDashboard, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-overview',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ElyPageHeaderComponent, ElyEmptyStateComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Vue d'ensemble"
        subtitle="Les points à traiter aujourd'hui, du plus urgent au plus calme."
        icon="dashboard" />
      @if (loading()) {
        <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
      } @else if (board(); as view) {
        <section class="finance-card">
          <p>À verser aujourd'hui : {{ money(view.dueToday) }}</p>
          <p>Versé aujourd'hui : {{ money(view.depositedToday) }}</p>
          <p>Commerciaux encore ouverts : {{ view.unsettledCommercials }}</p>
          <p>Écarts sans décision : {{ view.openGaps }} · {{ money(view.openGapAmount) }}</p>
          <p>Remises de caisse en attente : {{ view.pendingSessions }}</p>
          <p>Remises au gestionnaire en attente : {{ view.pendingRemittances }}</p>
        </section>
        <section class="finance-card">
          <h2>Caisses</h2>
          @for (account of view.accounts; track account.label) {
            <p>{{ account.label }} : {{ money(account.balance) }}</p>
          }
        </section>
        <section class="finance-card">
          <h2>À traiter</h2>
          @if (view.attentions.length === 0) {
            <p>Rien à signaler pour cette agence.</p>
          }
          @for (item of view.attentions; track item.label) {
            <p><a [routerLink]="item.route">{{ item.label }}</a></p>
          }
        </section>
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceOverviewComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly board = signal<FinanceDashboard | null>(null);

  ngOnInit(): void {
    this.desk.dashboard().subscribe({
      next: (view) => {
        this.board.set(view);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, "La vue d'ensemble n'a pas pu être chargée."));
      },
    });
  }

  money(value: number | null): string {
    return fcfa(value);
  }
}
