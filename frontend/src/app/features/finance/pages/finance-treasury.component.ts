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
  ACCOUNT_LABEL,
  CashCountPayload,
  DENOMINATIONS,
  FinanceDeskService,
  MOVEMENT_LABEL,
  TreasuryAccount,
  TreasuryMovement,
  apiMessage,
  openBlob,
  fcfa,
} from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-treasury',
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
        title="Trésorerie"
        subtitle="Guichet, coffre, banque et mobile money de l'agence."
        icon="account_balance" />
      @if (attention()) {
        <p class="finance-card">{{ attention() }}</p>
      }
      <section class="finance-kpis">
        @for (account of accounts(); track account.id) {
          <article class="finance-card">
            <span class="finance-muted">{{ label(account.kind) }}</span>
            <strong>{{ account.label }}</strong>
            <span class="finance-num">{{ fcfa(account.balance) }}</span>
          </article>
        }
      </section>

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_TREASURY_MOVE']">
        <h2>Compte banque</h2>
        <div class="finance-form">
          <label class="finance-field">Nom
            <input class="finance-input" [ngModel]="bankLabel()" (ngModelChange)="bankLabel.set($event)" />
          </label>
          <label class="finance-field">Référence
            <input class="finance-input" [ngModel]="bankReference()" (ngModelChange)="bankReference.set($event)" />
          </label>
        </div>
        <div class="finance-actions">
          <button type="button" class="finance-btn finance-btn--primary" (click)="openBank()">Ajouter le compte</button>
        </div>
      </section>

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_TREASURY_MOVE']">
        <h2>Mouvement</h2>
        <div class="finance-form">
          <label class="finance-field">Nature
            <select class="finance-input" [ngModel]="nature()" (ngModelChange)="nature.set($event)">
              <option value="BANK_DEPOSIT">Versement banque</option>
              <option value="BANK_WITHDRAWAL">Retrait banque</option>
              <option value="TRANSFER">Virement</option>
            </select>
          </label>
          <label class="finance-field">Depuis
            <select class="finance-input" [ngModel]="fromId()" (ngModelChange)="fromId.set($event)">
              @for (account of accounts(); track account.id) {
                <option [ngValue]="account.id">{{ account.label }}</option>
              }
            </select>
          </label>
          <label class="finance-field">Vers
            <select class="finance-input" [ngModel]="toId()" (ngModelChange)="toId.set($event)">
              @for (account of accounts(); track account.id) {
                <option [ngValue]="account.id">{{ account.label }}</option>
              }
            </select>
          </label>
          <label class="finance-field">Montant
            <input class="finance-input" inputmode="decimal" [ngModel]="amount()" (ngModelChange)="amount.set($event)" />
          </label>
          <label class="finance-field">Référence
            <input class="finance-input" [ngModel]="reference()" (ngModelChange)="reference.set($event)" />
          </label>
          <label class="finance-field">Note
            <input class="finance-input" [ngModel]="note()" (ngModelChange)="note.set($event)" />
          </label>
          @if (nature() === 'BANK_DEPOSIT') {
            <label class="finance-field">Scan du bordereau
              <input class="finance-input" type="file" accept="image/jpeg,image/png,application/pdf" (change)="chooseSlip($event)" />
            </label>
          }
        </div>
        <div class="finance-actions">
          <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="transfer()">Enregistrer</button>
        </div>
      </section>

      <section class="finance-card" *ngxPermissionsOnly="['ROLE_FINANCE_CASH_COUNT']">
        <h2>Comptage</h2>
        <div class="finance-form">
          <label class="finance-field">Compte
            <select class="finance-input" [ngModel]="countAccountId()" (ngModelChange)="countAccountId.set($event)">
              @for (account of cashAccounts(); track account.id) {
                <option [ngValue]="account.id">{{ account.label }}</option>
              }
            </select>
          </label>
          <label class="finance-field">Motif si écart
            <input class="finance-input" [ngModel]="countNote()" (ngModelChange)="countNote.set($event)" />
          </label>
        </div>
        @for (note of notes; track note.kind + note.faceValue) {
          <div class="finance-denom">
            <img [src]="note.image" [alt]="note.label" />
            <span>{{ note.label }} {{ note.kind === 'BILL' ? 'billet' : 'pièce' }}</span>
            <input class="finance-input" inputmode="numeric" [ngModel]="quantity(note)" (ngModelChange)="setQuantity(note, $event)" />
            <span class="finance-num">{{ fcfa(quantity(note) * note.faceValue) }}</span>
          </div>
        }
        <div class="finance-actions">
          <strong class="finance-num">Compté {{ fcfa(countedTotal()) }}</strong>
          <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="count()">Valider le comptage</button>
        </div>
      </section>

      <ely-data-table title="Journal">
        @if (loading()) {
          <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
        } @else if (movements().content.length === 0) {
          <ely-empty-state title="Aucun mouvement" subtitle="Les versements, remises et virements apparaîtront ici." icon="inbox" />
        } @else {
          <table class="finance-table">
            <thead>
              <tr><th>Date</th><th>Nature</th><th>De</th><th>Vers</th><th class="finance-num">Montant</th><th>Référence</th></tr>
            </thead>
            <tbody>
              @for (row of movements().content; track row.id) {
                <tr>
                  <td>{{ row.businessDate }}</td>
                  <td>{{ movementLabel(row.nature) }}</td>
                  <td>{{ row.fromLabel || '—' }}</td>
                  <td>{{ row.toLabel || '—' }}</td>
                  <td class="finance-num">{{ fcfa(row.amount) }}</td>
                  <td>
                    {{ row.reference || row.note || '' }}
                    @if (row.slipStored) {
                      <button type="button" class="finance-btn" (click)="openSlip(row.id)">Voir le bordereau</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter
          [pageIndex]="movements().page.number"
          [pageSize]="movements().page.size"
          [totalElements]="movements().page.totalElements"
          [totalPages]="movements().page.totalPages"
          (pageChange)="loadMovements($event.page, $event.size)" />
      </ely-data-table>
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceTreasuryComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly notes = DENOMINATIONS;
  readonly fcfa = fcfa;
  readonly accounts = signal<TreasuryAccount[]>([]);
  readonly movements = signal<ElyPage<TreasuryMovement>>(emptyElyPage());
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly attention = signal('');
  readonly bankLabel = signal('');
  readonly bankReference = signal('');
  readonly nature = signal('BANK_DEPOSIT');
  readonly fromId = signal<number | null>(null);
  readonly toId = signal<number | null>(null);
  readonly amount = signal('');
  readonly reference = signal('');
  readonly note = signal('');
  private slipFile: File | null = null;
  readonly countAccountId = signal<number | null>(null);
  readonly countNote = signal('');
  private readonly quantities = signal<Record<string, number>>({});

  ngOnInit(): void {
    this.reload();
  }

  cashAccounts(): TreasuryAccount[] {
    return this.accounts().filter((account) => account.kind === 'GUICHET' || account.kind === 'COFFRE');
  }

  label(kind: string): string {
    return ACCOUNT_LABEL[kind] ?? kind;
  }

  movementLabel(nature: string): string {
    return MOVEMENT_LABEL[nature] ?? nature;
  }

  quantity(note: (typeof DENOMINATIONS)[number]): number {
    return this.quantities()[`${note.kind}-${note.faceValue}`] ?? 0;
  }

  setQuantity(note: (typeof DENOMINATIONS)[number], value: string | number): void {
    const parsed = Math.max(0, Math.floor(Number(value) || 0));
    this.quantities.update((current) => ({ ...current, [`${note.kind}-${note.faceValue}`]: parsed }));
  }

  countedTotal(): number {
    return this.notes.reduce((sum, note) => sum + this.quantity(note) * note.faceValue, 0);
  }

  openBank(): void {
    this.busy.set(true);
    this.desk.openBank(this.bankLabel(), this.bankReference()).subscribe({
      next: () => {
        this.busy.set(false);
        this.bankLabel.set('');
        this.bankReference.set('');
        this.alerts.showSuccess('Compte banque ajouté.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le compte banque n’a pas pu être ajouté.'));
      },
    });
  }

  chooseSlip(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.slipFile = input.files && input.files.length > 0 ? input.files[0] : null;
  }

  openSlip(id: number): void {
    this.desk.openDocument(this.desk.slipUrl(id)).subscribe({
      next: (blob) => openBlob(blob),
      error: () => this.alerts.showError('Le bordereau n’a pas pu être ouvert.'),
    });
  }

  transfer(): void {
    const fromAccountId = this.fromId();
    const toAccountId = this.toId();
    const value = Number(String(this.amount()).replace(',', '.'));
    if (fromAccountId == null || toAccountId == null || !Number.isFinite(value) || value <= 0) {
      this.alerts.showError('Indiquez les comptes et un montant.');
      return;
    }
    this.busy.set(true);
    this.desk.transfer({
      fromAccountId,
      toAccountId,
      amount: value,
      nature: this.nature(),
      reference: this.reference(),
      note: this.note(),
    }, this.nature() === 'BANK_DEPOSIT' ? this.slipFile : null).subscribe({
      next: () => {
        this.busy.set(false);
        this.amount.set('');
        this.reference.set('');
        this.note.set('');
        // Le bordereau déjà envoyé ne doit pas partir avec le mouvement suivant.
        this.slipFile = null;
        this.alerts.showSuccess('Mouvement enregistré.');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le mouvement n’a pas pu être enregistré.'));
      },
    });
  }

  count(): void {
    const accountId = this.countAccountId();
    if (accountId == null) {
      this.alerts.showError('Choisissez le compte à compter.');
      return;
    }
    const payload: CashCountPayload = {
      accountId,
      businessDate: today(),
      lines: this.notes
        .filter((note) => this.quantity(note) > 0)
        .map((note) => ({ faceValue: note.faceValue, kind: note.kind, quantity: this.quantity(note) })),
      countedAmount: null,
      note: this.countNote(),
    };
    this.busy.set(true);
    this.desk.countCash(payload).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.alerts.showSuccess(`Comptage enregistré. Écart ${fcfa(result.gapAmount)}.`);
        this.quantities.set({});
        this.countNote.set('');
        this.reload();
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le comptage n’a pas pu être enregistré.'));
      },
    });
  }

  loadMovements(page: number, size: number): void {
    this.loading.set(true);
    this.desk.movements(page, size).subscribe({
      next: (rows) => {
        this.movements.set(rows);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Le journal n’a pas pu être chargé.'));
      },
    });
  }

  private reload(): void {
    this.desk.accounts().subscribe({
      next: (rows) => {
        this.accounts.set(rows);
        this.attention.set(rows.find((row) => row.attention)?.attentionMessage ?? '');
        if (this.fromId() == null && rows.length > 1) {
          const coffre = rows.find((row) => row.kind === 'COFFRE');
          const bank = rows.find((row) => row.kind === 'BANQUE');
          this.fromId.set(coffre?.id ?? rows[0].id);
          this.toId.set(bank?.id ?? rows[1].id);
        }
        const cash = rows.find((row) => row.kind === 'GUICHET');
        if (this.countAccountId() == null && cash) {
          this.countAccountId.set(cash.id);
        }
      },
      error: (error) => this.alerts.showError(apiMessage(error, 'Les comptes n’ont pas pu être chargés.')),
    });
    this.loadMovements(0, 20);
  }
}

function today(): string {
  const date = new Date();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}
