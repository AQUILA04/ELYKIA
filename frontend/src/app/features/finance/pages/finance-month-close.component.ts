import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { FinanceDeskService, MonthClosure, apiMessage, fcfa, openBlob } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-month-close',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Clôture du mois"
        subtitle="Un mois clos refuse toute saisie de ce mois, y compris une régularisation."
        icon="event_busy" />
      <section class="finance-card">
        <div class="finance-form">
          <label class="finance-field">Mois
            <input class="finance-input" type="month" [ngModel]="month()" (ngModelChange)="month.set($event); load()" />
          </label>
          <label class="finance-field">Solde du relevé bancaire
            <input class="finance-input" inputmode="decimal" [ngModel]="statement()" (ngModelChange)="statement.set($event)" />
          </label>
          <label class="finance-field">Motif si le relevé diffère
            <input class="finance-input" [ngModel]="note()" (ngModelChange)="note.set($event)" />
          </label>
        </div>
        @if (view(); as sheet) {
          <p>Statut : {{ sheet.status === 'CLOSED' ? 'Clos' : 'Ouvert' }}</p>
          <p>Solde banque calculé : {{ money(sheet.bankBalance) }}</p>
          @for (check of sheet.checks; track check.code) {
            <p>{{ check.passed ? 'OK' : 'À traiter' }} — {{ check.label }}</p>
          }
        }
        <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="close()">Clôturer le mois</button>
        <button type="button" class="finance-btn" [disabled]="busy()" (click)="download('pdf')">Télécharger le PDF</button>
        <button type="button" class="finance-btn" [disabled]="busy()" (click)="download('xlsx')">Télécharger Excel</button>
      </section>
      <section class="finance-card">
        <h2>Rouvrir le mois</h2>
        <label class="finance-field">Motif
          <input class="finance-input" [ngModel]="reason()" (ngModelChange)="reason.set($event)" />
        </label>
        <button type="button" class="finance-btn" [disabled]="busy()" (click)="reopen()">Rouvrir</button>
      </section>
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceMonthCloseComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  // Le mois en cours ne peut pas être clos : on propose le mois précédent.
  readonly month = signal(previousMonth());
  readonly statement = signal('');
  readonly note = signal('');
  readonly reason = signal('');
  readonly busy = signal(false);
  readonly view = signal<MonthClosure | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.desk.monthClosure(this.month()).subscribe({
      next: (view) => this.view.set(view),
      error: (error) => this.alerts.showError(apiMessage(error, 'Le mois n’a pas pu être chargé.')),
    });
  }

  close(): void {
    const raw = String(this.statement() ?? '').trim();
    const amount = Number(raw.replace(',', '.'));
    if (raw === '' || !Number.isFinite(amount)) {
      this.alerts.showError('Indiquez le solde du relevé bancaire.');
      return;
    }
    this.busy.set(true);
    this.desk.closeMonth(this.month(), amount, this.note()).subscribe({
      next: (view) => {
        this.view.set(view);
        this.busy.set(false);
        this.alerts.showSuccess('Le mois est clos.');
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le mois n’a pas pu être clos.'));
      },
    });
  }

  reopen(): void {
    this.busy.set(true);
    this.desk.reopenMonth(this.month(), this.reason()).subscribe({
      next: (view) => {
        this.view.set(view);
        this.busy.set(false);
        this.alerts.showSuccess('Le mois est rouvert.');
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le mois n’a pas pu être rouvert.'));
      },
    });
  }

  download(kind: 'pdf' | 'xlsx'): void {
    const url = kind === 'pdf' ? this.desk.monthPdfUrl(this.month()) : this.desk.monthExcelUrl(this.month());
    this.desk.openDocument(url).subscribe({
      next: (blob) => openBlob(blob),
      error: () => this.alerts.showError('Le rapport n’a pas pu être préparé.'),
    });
  }

  money(value: number | null): string {
    return fcfa(value);
  }
}

function previousMonth(): string {
  const now = new Date();
  const previous = new Date(now.getFullYear(), now.getMonth() - 1, 1);
  return `${previous.getFullYear()}-${String(previous.getMonth() + 1).padStart(2, '0')}`;
}
