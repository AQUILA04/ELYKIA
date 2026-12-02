import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ElyEmptyStateComponent,
  ElyPageHeaderComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  AgencyClosureSheet,
  DENOMINATIONS,
  FinanceDeskService,
  apiMessage,
  fcfa,
} from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-day-close',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Arrêté de caisse"
        subtitle="Chaque caisse s'arrête au comptage. La clôture de l'agence arrête celles qui restent et fige la journée."
        icon="event_available" />
      <section class="finance-card">
        <label class="finance-field">Date
          <input class="finance-input" type="date" [ngModel]="date()" (ngModelChange)="changeDate($event)" />
        </label>
        @if (loading()) {
          <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
        } @else if (sheet(); as day) {
          <p>Journée {{ day.status === 'CLOSED' ? 'close' : 'ouverte' }}. Total arrêté {{ fcfa(day.total) }}.</p>
          @for (check of day.checks; track check.code) {
            <p class="finance-muted">{{ check.ok ? 'OK' : (check.blocking ? 'Bloquant' : 'À voir') }} — {{ check.label }} — {{ check.detail }}</p>
          }
        }
      </section>
      @if (sheet(); as day) {
        @for (account of day.accounts; track account.accountId) {
          <section class="finance-card">
            <strong>{{ account.label }}</strong>
            <p class="finance-muted">Solde calculé {{ fcfa(account.calculatedAmount) }}</p>
            @if (account.closed) {
              <p>Arrêtée à {{ fcfa(account.countedAmount) }}. {{ account.note }}</p>
            } @else {
              @if (account.kind === 'GUICHET' || account.kind === 'COFFRE') {
                @for (note of notes; track note.kind + note.faceValue) {
                  <div class="finance-denom">
                    <img [src]="note.image" [alt]="note.label" />
                    <span>{{ note.label }}</span>
                    <input class="finance-input" inputmode="numeric" [ngModel]="quantity(account.accountId, note)" (ngModelChange)="setQuantity(account.accountId, note, $event)" />
                  </div>
                }
              } @else {
                <label class="finance-field">Montant du relevé
                  <input class="finance-input" inputmode="decimal" [ngModel]="amounts()[account.accountId]" (ngModelChange)="setAmount(account.accountId, $event)" />
                </label>
              }
              <label class="finance-field">Motif si écart
                <input class="finance-input" [ngModel]="notesByAccount()[account.accountId]" (ngModelChange)="setNote(account.accountId, $event)" />
              </label>
              <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="closeAccount(account.accountId, account.kind)">Arrêter cette caisse</button>
            }
          </section>
        }
        <section class="finance-card">
          <label class="finance-field">Motif si un point bloque
            <input class="finance-input" [ngModel]="waiver()" (ngModelChange)="waiver.set($event)" />
          </label>
          <div class="finance-actions">
            <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy() || day.status === 'CLOSED'" (click)="closeAgency()">Clôturer l'agence</button>
            <button type="button" class="finance-btn" (click)="download()">Télécharger l'arrêté</button>
          </div>
        </section>
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceDayCloseComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly notes = DENOMINATIONS;
  readonly fcfa = fcfa;
  readonly date = signal(today());
  readonly sheet = signal<AgencyClosureSheet | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly waiver = signal('');
  readonly amounts = signal<Record<number, string>>({});
  readonly notesByAccount = signal<Record<number, string>>({});
  private readonly quantities = signal<Record<string, number>>({});

  ngOnInit(): void {
    this.load();
  }

  changeDate(value: string): void {
    this.date.set(value);
    this.load();
  }

  quantity(accountId: number, note: (typeof DENOMINATIONS)[number]): number {
    return this.quantities()[`${accountId}-${note.kind}-${note.faceValue}`] ?? 0;
  }

  setQuantity(accountId: number, note: (typeof DENOMINATIONS)[number], value: string | number): void {
    const parsed = Math.max(0, Math.floor(Number(value) || 0));
    this.quantities.update((current) => ({ ...current, [`${accountId}-${note.kind}-${note.faceValue}`]: parsed }));
  }

  setAmount(accountId: number, value: string): void {
    this.amounts.update((current) => ({ ...current, [accountId]: value }));
  }

  setNote(accountId: number, value: string): void {
    this.notesByAccount.update((current) => ({ ...current, [accountId]: value }));
  }

  closeAccount(accountId: number, kind: string): void {
    const cash = kind === 'GUICHET' || kind === 'COFFRE';
    const lines = cash
      ? this.notes
          .filter((note) => this.quantity(accountId, note) > 0)
          .map((note) => ({ faceValue: note.faceValue, kind: note.kind, quantity: this.quantity(accountId, note) }))
      : null;
    const countedAmount = cash ? null : numberOf(this.amounts()[accountId]);
    this.busy.set(true);
    this.desk.closeCashAccount({
      accountId,
      businessDate: this.date(),
      countedAmount,
      lines,
      note: this.notesByAccount()[accountId] ?? '',
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Caisse arrêtée.');
        this.load();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La caisse n’a pas pu être arrêtée.'));
      },
    });
  }

  closeAgency(): void {
    this.busy.set(true);
    this.desk.closeAgencyDay(this.date(), this.waiver()).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Journée de l’agence close. Les caisses restantes sont arrêtées.');
        this.load();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La journée n’a pas pu être close.'));
      },
    });
  }

  download(): void {
    this.desk.agencyPdf(this.date()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'arrete-caisse.pdf';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.alerts.showError('L’arrêté n’a pas pu être téléchargé.'),
    });
  }

  private load(): void {
    this.loading.set(true);
    this.desk.agencySheet(this.date()).subscribe({
      next: (sheet) => {
        this.sheet.set(sheet);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'L’arrêté n’a pas pu être chargé.'));
      },
    });
  }
}

function numberOf(value: string | undefined): number | null {
  if (value == null || value.trim() === '') {
    return null;
  }
  const parsed = Number(value.replace(',', '.'));
  return Number.isFinite(parsed) ? parsed : null;
}

function today(): string {
  const date = new Date();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}
