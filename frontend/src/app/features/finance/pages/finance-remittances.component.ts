import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsModule } from 'ngx-permissions';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import {
  FinanceDeskService,
  ManagerRemittance,
  RemittanceExpenseLine,
  SessionRemittance,
  apiMessage,
  fcfa,
  openBlob,
} from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-remittances',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    NgxPermissionsModule,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Remises"
        subtitle="La caisse rejoint le guichet, puis le guichet rejoint le coffre."
        icon="swap_horiz" />

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_SESSION_REMITTANCE_RECEIVE']">
        <h2>Caisses à réceptionner</h2>
        @if (sessions().length === 0) {
          <p class="finance-muted">Aucune caisse en attente.</p>
        }
        @for (session of sessions(); track session.id) {
          <div class="finance-card">
            <strong>{{ session.cashierUsername }} · {{ session.businessDate }}</strong>
            <p class="finance-muted">
              Attendu {{ fcfa(session.expectedCash) }} espèces,
              {{ fcfa(session.expectedFlooz) }} Flooz,
              {{ fcfa(session.expectedMixx) }} Mixx by Yas.
            </p>
            <div class="finance-form">
              <label class="finance-field">Espèces recomptées
                <input class="finance-input" inputmode="decimal" [ngModel]="sessionCash()[session.id]" (ngModelChange)="setSession(session.id, 'cash', $event)" />
              </label>
              <label class="finance-field">Flooz recompté
                <input class="finance-input" inputmode="decimal" [ngModel]="sessionFlooz()[session.id]" (ngModelChange)="setSession(session.id, 'flooz', $event)" />
              </label>
              <label class="finance-field">Mixx recompté
                <input class="finance-input" inputmode="decimal" [ngModel]="sessionMixx()[session.id]" (ngModelChange)="setSession(session.id, 'mixx', $event)" />
              </label>
              <label class="finance-field">Motif si écart
                <input class="finance-input" [ngModel]="sessionNote()[session.id]" (ngModelChange)="setSession(session.id, 'note', $event)" />
              </label>
            </div>
            <div class="finance-actions">
              <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="receiveSession(session)">Réceptionner</button>
            </div>
          </div>
        }
      </section>

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_REMITTANCE_SUBMIT']">
        <h2>Remise au gestionnaire</h2>
        <div class="finance-actions">
          <button type="button" class="finance-btn" (click)="useWeek()">Cette semaine</button>
          <button type="button" class="finance-btn" (click)="useMonth()">Ce mois</button>
        </div>
        <div class="finance-form">
          <label class="finance-field">Du
            <input class="finance-input" type="date" [ngModel]="start()" (ngModelChange)="start.set($event)" />
          </label>
          <label class="finance-field">Au
            <input class="finance-input" type="date" [ngModel]="end()" (ngModelChange)="end.set($event)" />
          </label>
          <label class="finance-field">Montant compté
            <input class="finance-input" inputmode="decimal" [ngModel]="counted()" (ngModelChange)="counted.set($event)" />
          </label>
          <label class="finance-field">Motif si écart
            <input class="finance-input" [ngModel]="note()" (ngModelChange)="note.set($event)" />
          </label>
        </div>
        @if (due() != null) {
          <p>Montant à remettre : <strong class="finance-num">{{ fcfa(due()) }}</strong></p>
          <p class="finance-muted">Dépenses du guichet déjà déduites : {{ fcfa(expenses()) }}</p>
          @for (row of charges(); track row.expenseId) {
            <p>
              {{ row.typeName }} — {{ row.beneficiary }} — <span class="finance-num">{{ fcfa(row.amount) }}</span>
              @if (row.receiptStored) {
                <button type="button" class="finance-btn" (click)="openReceipt(row.expenseId)">Voir le reçu</button>
              }
            </p>
          }
        }
        <div class="finance-actions">
          <button type="button" class="finance-btn" (click)="preview()">Calculer</button>
          <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="submit()">Remettre</button>
        </div>
      </section>

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_REMITTANCE_RECEIVE']">
        <h2>Déclarer une remise reçue</h2>
        <div class="finance-form">
          <label class="finance-field">Secrétaire
            <input class="finance-input" [ngModel]="remitter()" (ngModelChange)="remitter.set($event)" />
          </label>
          <label class="finance-field">Du
            <input class="finance-input" type="date" [ngModel]="declareStart()" (ngModelChange)="declareStart.set($event)" />
          </label>
          <label class="finance-field">Au
            <input class="finance-input" type="date" [ngModel]="declareEnd()" (ngModelChange)="declareEnd.set($event)" />
          </label>
          <label class="finance-field">Montant
            <input class="finance-input" inputmode="decimal" [ngModel]="declareAmount()" (ngModelChange)="declareAmount.set($event)" />
          </label>
          <label class="finance-field">Motif si écart
            <input class="finance-input" [ngModel]="declareNote()" (ngModelChange)="declareNote.set($event)" />
          </label>
        </div>
        <div class="finance-actions">
          <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="declare()">Déclarer et réceptionner</button>
        </div>
      </section>

      <ely-data-table title="Remises au coffre">
        @if (loading()) {
          <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
        } @else if (page().content.length === 0) {
          <ely-empty-state title="Aucune remise" subtitle="Les remises de l'agence apparaîtront ici." icon="inbox" />
        } @else {
          <table class="finance-table">
            <thead>
              <tr>
                <th>Période</th><th>État</th><th class="finance-num">À remettre</th>
                <th class="finance-num">Compté</th><th>Par</th><th></th>
              </tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>
                    {{ row.periodStart }} → {{ row.periodEnd }}
                    @if (row.documentNumber) {
                      <div class="finance-code">{{ row.documentNumber }}</div>
                    }
                  </td>
                  <td>{{ row.status === 'RECEIVED' ? (row.declaredByManager ? 'Déclarée reçue' : 'Reçue') : 'En attente' }}</td>
                  <td class="finance-num">{{ fcfa(row.calculatedAmount) }}</td>
                  <td class="finance-num">{{ fcfa(row.countedAmount) }}</td>
                  <td>{{ row.submittedBy }}</td>
                  <td>
                    @if (row.status === 'PENDING') {
                      <div class="finance-actions" *ngxPermissionsOnly="['ROLE_FINANCE_REMITTANCE_RECEIVE']">
                        <input class="finance-input" inputmode="decimal" placeholder="Recompté" [ngModel]="receiveAmount()[row.id]" (ngModelChange)="setReceive(row.id, $event)" />
                        <input class="finance-input" placeholder="Motif si écart" [ngModel]="receiveNote()[row.id]" (ngModelChange)="setReceiveNote(row.id, $event)" />
                        <button type="button" class="finance-btn" (click)="receive(row)">Réceptionner</button>
                      </div>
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
export class FinanceRemittancesComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly fcfa = fcfa;
  readonly sessions = signal<SessionRemittance[]>([]);
  readonly page = signal<ElyPage<ManagerRemittance>>(emptyElyPage());
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly start = signal(week().start);
  readonly end = signal(week().end);
  readonly counted = signal('');
  readonly note = signal('');
  readonly due = signal<number | null>(null);
  readonly expenses = signal(0);
  readonly charges = signal<RemittanceExpenseLine[]>([]);
  readonly remitter = signal('');
  readonly declareStart = signal(week().start);
  readonly declareEnd = signal(week().end);
  readonly declareAmount = signal('');
  readonly declareNote = signal('');
  readonly sessionCash = signal<Record<number, string>>({});
  readonly sessionFlooz = signal<Record<number, string>>({});
  readonly sessionMixx = signal<Record<number, string>>({});
  readonly sessionNote = signal<Record<number, string>>({});
  readonly receiveAmount = signal<Record<number, string>>({});
  readonly receiveNote = signal<Record<number, string>>({});

  ngOnInit(): void {
    this.reload();
  }

  useWeek(): void {
    const period = week();
    this.start.set(period.start);
    this.end.set(period.end);
  }

  useMonth(): void {
    const period = month();
    this.start.set(period.start);
    this.end.set(period.end);
  }

  setSession(id: number, field: 'cash' | 'flooz' | 'mixx' | 'note', value: string): void {
    const update = (current: Record<number, string>) => ({ ...current, [id]: value });
    if (field === 'cash') this.sessionCash.update(update);
    if (field === 'flooz') this.sessionFlooz.update(update);
    if (field === 'mixx') this.sessionMixx.update(update);
    if (field === 'note') this.sessionNote.update(update);
  }

  setReceive(id: number, value: string): void {
    this.receiveAmount.update((current) => ({ ...current, [id]: value }));
  }

  setReceiveNote(id: number, value: string): void {
    this.receiveNote.update((current) => ({ ...current, [id]: value }));
  }

  openReceipt(id: number): void {
    this.desk.openDocument(this.desk.expenseReceiptUrl(id)).subscribe({
      next: (blob) => openBlob(blob),
      error: () => this.alerts.showError('Le reçu n’a pas pu être ouvert.'),
    });
  }

  preview(): void {
    this.desk.previewRemittance(this.start(), this.end()).subscribe({
      next: (preview) => {
        this.due.set(preview.calculatedAmount);
        this.expenses.set(preview.expenseAmount ?? 0);
        this.charges.set(preview.expenses ?? []);
      },
      error: (error) => this.alerts.showError(apiMessage(error, 'Le montant à remettre n’a pas pu être calculé.')),
    });
  }

  submit(): void {
    const countedAmount = numberOf(this.counted());
    if (countedAmount == null) {
      this.alerts.showError('Indiquez le montant compté.');
      return;
    }
    this.busy.set(true);
    this.desk.submitRemittance({
      periodStart: this.start(),
      periodEnd: this.end(),
      countedAmount,
      note: this.note(),
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Remise enregistrée. Elle attend la réception.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La remise n’a pas pu être enregistrée.'));
      },
    });
  }

  receive(row: ManagerRemittance): void {
    const recountedAmount = numberOf(this.receiveAmount()[row.id] ?? String(row.countedAmount));
    if (recountedAmount == null) {
      this.alerts.showError('Indiquez le montant recompté.');
      return;
    }
    this.busy.set(true);
    this.desk.receiveRemittance(row.id, recountedAmount, this.receiveNote()[row.id] ?? '').subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Remise réceptionnée. Les espèces sont au coffre.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La remise n’a pas pu être réceptionnée.'));
      },
    });
  }

  declare(): void {
    const countedAmount = numberOf(this.declareAmount());
    if (countedAmount == null) {
      this.alerts.showError('Indiquez le montant compté.');
      return;
    }
    this.busy.set(true);
    this.desk.declareRemittance({
      periodStart: this.declareStart(),
      periodEnd: this.declareEnd(),
      countedAmount,
      note: this.declareNote(),
      remitterUsername: this.remitter(),
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Remise déclarée et réceptionnée.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La remise n’a pas pu être déclarée.'));
      },
    });
  }

  receiveSession(session: SessionRemittance): void {
    this.busy.set(true);
    this.desk.receiveSession(session.id, {
      recountedCash: numberOf(this.sessionCash()[session.id]) ?? session.expectedCash,
      recountedFlooz: numberOf(this.sessionFlooz()[session.id]) ?? session.expectedFlooz,
      recountedMixx: numberOf(this.sessionMixx()[session.id]) ?? session.expectedMixx,
      note: this.sessionNote()[session.id] ?? '',
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Caisse réceptionnée.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La caisse n’a pas pu être réceptionnée.'));
      },
    });
  }

  load(page: number, size: number): void {
    this.loading.set(true);
    this.desk.remittances(page, size).subscribe({
      next: (rows) => {
        this.page.set(rows);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Les remises n’ont pas pu être chargées.'));
      },
    });
  }

  private reload(): void {
    this.desk.pendingSessions().subscribe({
      next: (rows) => this.sessions.set(rows),
      error: (error) => this.alerts.showError(apiMessage(error, 'Les caisses en attente n’ont pas pu être chargées.')),
    });
    this.load(0, 20);
  }
}

function numberOf(value: string | undefined): number | null {
  if (value == null || value.trim() === '') {
    return null;
  }
  const parsed = Number(value.replace(',', '.'));
  return Number.isFinite(parsed) ? parsed : null;
}

function iso(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

function week(): { start: string; end: string } {
  const now = new Date();
  const day = now.getDay();
  const monday = new Date(now);
  monday.setDate(now.getDate() + (day === 0 ? -6 : 1 - day));
  const sunday = new Date(monday);
  sunday.setDate(monday.getDate() + 6);
  return { start: iso(monday), end: iso(sunday) };
}

function month(): { start: string; end: string } {
  const now = new Date();
  return {
    start: iso(new Date(now.getFullYear(), now.getMonth(), 1)),
    end: iso(new Date(now.getFullYear(), now.getMonth() + 1, 0)),
  };
}
