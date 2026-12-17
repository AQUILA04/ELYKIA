import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsService } from 'ngx-permissions';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElyPaginatorComponent } from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { ExpenseTypeRow, FinanceDeskService, PaidExpense, apiMessage, fcfa, openBlob } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-expenses',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent, ElyPaginatorComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Dépenses"
        subtitle="La dépense est enregistrée après le paiement. Celles du guichet sont déduites à la remise."
        icon="payments" />
      <section class="finance-card">
        <div class="finance-form">
          <label class="finance-field">Type
            <select class="finance-input" [ngModel]="typeId()" (ngModelChange)="pickType($event)">
              @for (type of types(); track type.id) {
                <option [ngValue]="type.id">{{ type.name }}</option>
              }
            </select>
          </label>
          <label class="finance-field">Montant
            <input class="finance-input" inputmode="decimal" [ngModel]="amount()" (ngModelChange)="amount.set($event)" />
          </label>
          <label class="finance-field">Date
            <input class="finance-input" type="date" [ngModel]="date()" (ngModelChange)="date.set($event)" />
          </label>
          <label class="finance-field">Bénéficiaire
            <input class="finance-input" [ngModel]="beneficiary()" (ngModelChange)="beneficiary.set($event)" />
          </label>
          <label class="finance-field">Motif
            <input class="finance-input" [ngModel]="description()" (ngModelChange)="description.set($event)" />
          </label>
          <label class="finance-field">Payé depuis
            <select class="finance-input" [ngModel]="accountKind()" (ngModelChange)="accountKind.set($event)">
              <option value="GUICHET">Guichet</option>
              <option value="COFFRE">Coffre</option>
              <option value="BANQUE">Banque</option>
            </select>
          </label>
          <label class="finance-field">Référence du reçu
            <input class="finance-input" [ngModel]="receipt()" (ngModelChange)="receipt.set($event)" />
          </label>
          <label class="finance-field">Photo du reçu
            <input class="finance-input" type="file" accept="image/jpeg,image/png,application/pdf" (change)="chooseReceipt($event)" />
          </label>
        </div>
        <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="pay()">Enregistrer la dépense</button>
        @if (warning()) {
          <p>{{ warning() }}</p>
        }
      </section>
      @if (canSetTypes()) {
      <section class="finance-card">
        <h2>Réglage du type</h2>
        <div class="finance-form">
          <label class="finance-field">Budget du mois
            <input class="finance-input" inputmode="decimal" [ngModel]="budget()" (ngModelChange)="budget.set($event)" />
          </label>
          <label class="finance-field">Reçu obligatoire au-delà de
            <input class="finance-input" inputmode="decimal" [ngModel]="threshold()" (ngModelChange)="threshold.set($event)" />
          </label>
          <label class="finance-field">
            <input type="checkbox" [ngModel]="counts()" (ngModelChange)="counts.set($event)" />
            Compte dans les charges de l'agence
          </label>
        </div>
        <button type="button" class="finance-btn" [disabled]="busy()" (click)="saveType()">Enregistrer le type</button>
      </section>
      }
      @if (loading()) {
        <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
      } @else if (page().content.length === 0) {
        <section class="finance-card">
          <ely-empty-state title="Aucune dépense" icon="receipt_long" />
        </section>
      } @else {
        @for (row of page().content; track row.id) {
          <section class="finance-card">
            <strong>{{ row.typeName }}</strong>
            @if (row.documentNumber) {
              <span class="finance-code">{{ row.documentNumber }}</span>
            }
            <p>{{ row.expenseDate }} — {{ row.beneficiary }} — {{ fcfa(row.amount) }} — {{ row.status === 'PAID' ? 'Payée' : 'Annulée' }}</p>
            <p class="finance-muted">{{ row.description }}</p>
            @if (row.receiptStored) {
              <button type="button" class="finance-btn" (click)="openReceipt(row.id)">Voir le reçu</button>
            }
            @if (row.status === 'PAID' && row.remittanceId == null) {
              <label class="finance-field">Motif d'annulation
                <input class="finance-input" [ngModel]="reasons()[row.id]" (ngModelChange)="setReason(row.id, $event)" />
              </label>
              <button type="button" class="finance-btn" [disabled]="busy()" (click)="cancel(row.id)">Annuler</button>
            }
          </section>
        }
        <ely-paginator
          [pageIndex]="page().page.number"
          [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements"
          [totalPages]="page().page.totalPages"
          (pageChange)="load($event.page, $event.size)" />
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceExpensesComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly fcfa = fcfa;
  readonly types = signal<ExpenseTypeRow[]>([]);
  readonly typeId = signal<number | null>(null);
  readonly amount = signal('');
  readonly date = signal(today());
  readonly beneficiary = signal('');
  readonly description = signal('');
  readonly accountKind = signal('GUICHET');
  readonly receipt = signal('');
  readonly budget = signal('');
  readonly threshold = signal('');
  readonly counts = signal(true);
  readonly warning = signal('');
  readonly busy = signal(false);
  readonly loading = signal(true);
  readonly page = signal<ElyPage<PaidExpense>>(emptyElyPage());
  readonly reasons = signal<Record<number, string>>({});
  readonly canSetTypes = signal(false);
  private readonly permissions = inject(NgxPermissionsService);
  private receiptFile: File | null = null;

  ngOnInit(): void {
    void this.permissions.hasPermission('ROLE_FINANCE_SETTINGS').then((allowed) => this.canSetTypes.set(allowed));
    this.desk.expenseTypes().subscribe({
      next: (rows) => {
        this.types.set(rows);
        if (rows.length > 0) {
          this.typeId.set(rows[0].id);
          this.fillType(rows[0]);
        }
      },
      error: (error) => this.alerts.showError(apiMessage(error, 'Les types de dépense n’ont pas pu être chargés.')),
    });
    this.load(0, 20);
  }

  setReason(id: number, value: string): void {
    this.reasons.update((current) => ({ ...current, [id]: value }));
  }

  pickType(id: number): void {
    this.typeId.set(id);
    const type = this.types().find((row) => row.id === id);
    if (type) {
      this.fillType(type);
    }
  }

  saveType(): void {
    const id = this.typeId();
    const current = this.types().find((type) => type.id === id);
    if (id == null || current == null) {
      this.alerts.showError('Choisissez un type de dépense.');
      return;
    }
    this.busy.set(true);
    this.desk.updateExpenseType(id, {
      category: current.category || 'FONCTIONNEMENT',
      monthlyBudget: this.optionalAmount(this.budget()),
      attachmentRequiredAbove: this.optionalAmount(this.threshold()),
      countsAsAgencyCharge: this.counts(),
    }).subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.types.update((rows) => rows.map((row) => (row.id === saved.id ? saved : row)));
        this.alerts.showSuccess('Type enregistré.');
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le type n’a pas pu être enregistré.'));
      },
    });
  }

  private fillType(type: ExpenseTypeRow): void {
    this.budget.set(type.monthlyBudget == null ? '' : String(type.monthlyBudget));
    this.threshold.set(type.attachmentRequiredAbove == null ? '' : String(type.attachmentRequiredAbove));
    this.counts.set(type.countsAsAgencyCharge);
  }

  private optionalAmount(value: string): number | null {
    const trimmed = value.trim();
    if (!trimmed) {
      return null;
    }
    return Number(trimmed.replace(',', '.'));
  }

  chooseReceipt(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.receiptFile = input.files && input.files.length > 0 ? input.files[0] : null;
  }

  openReceipt(id: number): void {
    this.desk.openDocument(this.desk.expenseReceiptUrl(id)).subscribe({
      next: (blob) => openBlob(blob),
      error: () => this.alerts.showError('Le reçu n’a pas pu être ouvert.'),
    });
  }

  pay(): void {
    const parsed = Number(this.amount().replace(',', '.'));
    if (this.typeId() == null) {
      this.alerts.showError('Choisissez un type de dépense.');
      return;
    }
    if (!Number.isFinite(parsed) || parsed <= 0) {
      this.alerts.showError('Indiquez le montant payé.');
      return;
    }
    this.busy.set(true);
    this.desk.payExpense({
      expenseTypeId: this.typeId()!,
      amount: parsed,
      expenseDate: this.date(),
      beneficiary: this.beneficiary().trim(),
      description: this.description().trim(),
      accountKind: this.accountKind(),
      receiptReference: this.receipt().trim(),
    }, this.receiptFile).subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.warning.set(saved.budgetWarning ?? '');
        // Le formulaire est vidé : un second clic n'enregistre pas la même dépense deux fois.
        this.amount.set('');
        this.beneficiary.set('');
        this.description.set('');
        this.receipt.set('');
        this.receiptFile = null;
        this.alerts.showSuccess('Dépense enregistrée.');
        this.load(0, this.page().page.size);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La dépense n’a pas pu être enregistrée.'));
      },
    });
  }

  cancel(id: number): void {
    this.busy.set(true);
    this.desk.cancelExpense(id, this.reasons()[id] ?? '').subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Dépense annulée.');
        this.load(this.page().page.number, this.page().page.size);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La dépense n’a pas pu être annulée.'));
      },
    });
  }

  load(page: number, size: number): void {
    this.loading.set(true);
    this.desk.expenses(page, size).subscribe({
      next: (value) => {
        this.page.set(value);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Les dépenses n’ont pas pu être chargées.'));
      },
    });
  }
}

function today(): string {
  const date = new Date();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}
