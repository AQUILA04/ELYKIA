import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { CATEGORY_LABEL, FinanceDepositDetail, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-receipt',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, ElyPageHeaderComponent],
  template: `
    <div class="finance-page">
      <ely-page-header surtitle="Finance et caisse" title="Reçu de versement" icon="description">
        <a elyHeaderActions class="finance-btn" routerLink="/finance/deposits">Versements</a>
        <button elyHeaderActions type="button" class="finance-btn finance-btn--primary" (click)="download()">Télécharger le PDF</button>
      </ely-page-header>
      @if (detail(); as sheet) {
        <article class="finance-card" id="receipt">
          <p>{{ sheet.deposit.receiptNumber }} · {{ sheet.deposit.businessDate }} · reçu par {{ sheet.deposit.receivedBy }}</p>
          <p>Commercial <b>{{ sheet.deposit.commercialUsername }}</b> · {{ sheet.deposit.status === 'CANCELLED' ? 'Annulé' : 'Reçu' }}</p>
          <table class="finance-table">
            <thead><tr><th>Jour</th><th>Catégorie</th><th class="finance-num">Montant</th></tr></thead>
            <tbody>
              @for (line of sheet.allocations; track line.businessDate + line.category) {
                <tr>
                  <td>{{ line.businessDate }}</td>
                  <td>{{ category(line.category) }}</td>
                  <td class="finance-num">{{ fcfa(line.amount) }}</td>
                </tr>
              }
            </tbody>
          </table>
          <p>Surplus {{ fcfa(sheet.deposit.surplusAmount) }}</p>
          <p><b>Total versé {{ fcfa(sheet.deposit.amount) }}</b></p>
          @if (sheet.deposit.cancellationReason) {
            <p>Motif d'annulation : {{ sheet.deposit.cancellationReason }}</p>
          }
          <p class="finance-code">vérif. reçu Elykia {{ sheet.deposit.authenticityCode }}</p>
        </article>
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceReceiptComponent implements OnInit {
  private readonly api = inject(FinanceDeskService);
  private readonly route = inject(ActivatedRoute);
  private readonly alerts = inject(AlertService);
  readonly fcfa = fcfa;
  readonly detail = signal<FinanceDepositDetail | null>(null);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.api.deposit(id).subscribe({
      next: (detail) => this.detail.set(detail),
      error: (error) => this.alerts.showError(apiMessage(error, 'Ce reçu est introuvable.')),
    });
  }

  category(code: string): string {
    return CATEGORY_LABEL[code] ?? code;
  }

  download(): void {
    const id = this.detail()?.deposit.id;
    if (!id) {
      return;
    }
    this.api.receiptPdf(id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'recu-versement.pdf';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.alerts.showError('Le PDF n\'a pas pu être téléchargé.'),
    });
  }
}
