import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { DepositVerification, FinanceDeposit, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-deposits',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Versements"
        subtitle="Versements reçus au guichet. Un code inconnu n'est pas un reçu Elykia."
        icon="savings">
        <a elyHeaderActions class="finance-btn finance-btn--primary" routerLink="/finance/counter">Nouveau versement</a>
      </ely-page-header>
      <section class="finance-card">
        <div class="finance-form">
          <label class="finance-field">Date
            <input class="finance-input" type="date" [ngModel]="date()" (ngModelChange)="changeDate($event)" />
          </label>
          <label class="finance-field">Vérifier un reçu
            <input class="finance-input" placeholder="ELY-XXXX-XXXX" [ngModel]="code()" (ngModelChange)="code.set($event)" />
          </label>
        </div>
        <div class="finance-actions">
          <button type="button" class="finance-btn" (click)="verify()">Vérifier</button>
        </div>
        @if (verification(); as result) {
          <p>{{ result.message }}</p>
          @if (result.deposit) {
            <p>{{ result.deposit.deposit.receiptNumber }} · {{ result.deposit.deposit.commercialUsername }} · {{ fcfa(result.deposit.deposit.amount) }}</p>
          }
        }
      </section>
      <ely-data-table title="Registre">
        @if (loading()) {
          <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
        } @else if (page().content.length === 0) {
          <ely-empty-state title="Aucun versement" subtitle="Aucun versement n'est enregistré pour cette date." icon="inbox" />
        } @else {
          <table class="finance-table">
            <thead>
              <tr><th>Reçu</th><th>Commercial</th><th>État</th><th class="finance-num">Montant</th><th></th></tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>{{ row.receiptNumber }}</td>
                  <td>{{ row.commercialUsername }}</td>
                  <td>{{ row.status === 'CANCELLED' ? 'Annulé' : 'Reçu' }}</td>
                  <td class="finance-num">{{ fcfa(row.amount) }}</td>
                  <td class="finance-actions">
                    <a [routerLink]="['/finance/deposits', row.id]">Reçu</a>
                    @if (row.status === 'RECEIVED') {
                      <button type="button" class="finance-btn" (click)="cancel(row)">Annuler</button>
                    }
                  </td>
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
          (pageChange)="load($event.page, $event.size)" />
      </ely-data-table>
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceDepositsComponent implements OnInit {
  private readonly api = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);
  readonly fcfa = fcfa;
  readonly date = signal(new Date().toISOString().slice(0, 10));
  readonly code = signal('');
  readonly page = signal<ElyPage<FinanceDeposit>>(emptyElyPage());
  readonly verification = signal<DepositVerification | null>(null);
  readonly loading = signal(false);

  ngOnInit(): void {
    this.load(0, 20);
  }

  changeDate(value: string): void {
    this.date.set(value);
    this.load(0, this.page().page.size);
  }

  load(page: number, size: number): void {
    this.loading.set(true);
    this.api.listDeposits(this.date() || null, page, size).subscribe({
      next: (rows) => {
        this.page.set(rows);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Les versements n’ont pas pu être chargés.'));
      },
    });
  }

  verify(): void {
    this.api.verify(this.code().trim()).subscribe({
      next: (result) => this.verification.set(result),
      error: (error) => this.alerts.showError(apiMessage(error, 'La vérification a échoué.')),
    });
  }

  cancel(row: FinanceDeposit): void {
    void this.alerts.showPrompt({
      title: 'Annuler le versement',
      message: `Indiquez le motif pour ${row.receiptNumber}.`,
      inputLabel: 'Motif',
      confirmButtonText: 'Annuler le versement',
    }).then((reason) => {
      if (!reason || !reason.trim()) {
        return;
      }
      this.api.cancel(row.id, reason.trim()).subscribe({
        next: () => {
          this.alerts.showSuccess('Versement annulé.');
          this.load(this.page().page.number, this.page().page.size);
        },
        error: (error) => this.alerts.showError(apiMessage(error, 'L\'annulation a été refusée.')),
      });
    });
  }
}
