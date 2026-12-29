import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  CATEGORY_LABEL,
  DENOMINATIONS,
  DepositAllocation,
  DepositPreview,
  FinanceDeskService,
  OpenCommercial,
  ReceiveDepositPayload,
  apiMessage,
  fcfa,
} from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-counter',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, RouterLink, ElyPageHeaderComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Recevoir un versement"
        subtitle="Comptez les coupures, ajoutez Flooz ou Mixx by Yas, puis vérifiez la ventilation avant d'enregistrer."
        icon="payments">
        <a elyHeaderActions class="finance-btn" routerLink="/finance/days">Journées</a>
      </ely-page-header>

      <section class="finance-card">
        <label class="finance-field">Commercial ou chef de recouvrement
          <select class="finance-input" [ngModel]="commercial()" (ngModelChange)="choose($event)">
            <option value="">Choisir</option>
            @for (row of commercials(); track row.commercialUsername) {
              <option [value]="row.commercialUsername">{{ row.commercialUsername }} · reste {{ fcfa(row.gapAmount) }}</option>
            }
          </select>
        </label>
        @if (preview(); as sheet) {
          <table class="finance-table">
            <thead>
              <tr><th>Jour</th><th class="finance-num">Crédit</th><th class="finance-num">Tontine</th><th class="finance-num">Adhésions</th><th class="finance-num">Droit d'entrée</th><th class="finance-num">Contrôle</th><th class="finance-num">Reste</th></tr>
            </thead>
            <tbody>
              @for (day of sheet.days; track day.businessDate) {
                <tr>
                  <td>{{ day.businessDate }}</td>
                  <td class="finance-num">{{ fcfa(day.credit) }}</td>
                  <td class="finance-num">{{ fcfa(day.tontine) }}</td>
                  <td class="finance-num">{{ fcfa(day.adhesion) }}</td>
                  <td class="finance-num">{{ fcfa(day.tontineMembershipFee) }}</td>
                  <td class="finance-num">{{ fcfa(day.fieldControl) }}</td>
                  <td class="finance-num">{{ fcfa(day.remaining) }}</td>
                </tr>
              }
            </tbody>
          </table>
          <p class="finance-muted">Attendu {{ fcfa(sheet.expected) }}</p>
        }
      </section>

      <section class="finance-card">
        <h2>Billetage</h2>
        @for (note of notes; track note.kind + note.faceValue) {
          <div class="finance-denom">
            <img [src]="note.image" [alt]="(note.kind === 'BILL' ? 'Billet de ' : 'Pièce de ') + note.label + ' F CFA'" />
            <span>{{ note.label }} <span class="finance-muted">{{ note.kind === 'BILL' ? 'Billet' : 'Pièce' }}</span></span>
            <label class="finance-field">Nombre
              <input class="finance-input" inputmode="numeric" [attr.aria-label]="'Nombre de ' + note.label"
                [ngModel]="quantity(note)" (ngModelChange)="setQuantity(note, $event)" />
            </label>
            <span class="finance-num">{{ fcfa(note.faceValue * quantity(note)) }}</span>
          </div>
        }
        <p>Total espèces {{ fcfa(cashTotal()) }}</p>
        <div class="finance-form">
          <label class="finance-field">Flooz · référence
            <input class="finance-input" [ngModel]="floozRef()" (ngModelChange)="floozRef.set($event)" />
          </label>
          <label class="finance-field">Montant Flooz
            <input class="finance-input" inputmode="numeric" [ngModel]="floozAmount()" (ngModelChange)="floozAmount.set(+$event || 0)" />
          </label>
          <label class="finance-field">Mixx by Yas · référence
            <input class="finance-input" [ngModel]="mixxRef()" (ngModelChange)="mixxRef.set($event)" />
          </label>
          <label class="finance-field">Montant Mixx by Yas
            <input class="finance-input" inputmode="numeric" [ngModel]="mixxAmount()" (ngModelChange)="mixxAmount.set(+$event || 0)" />
          </label>
        </div>
        <div class="finance-actions">
          <button type="button" class="finance-btn" [disabled]="!commercial() || busy()" (click)="calculate()">Calculer la ventilation</button>
        </div>
      </section>

      @if (lines().length) {
        <section class="finance-card">
          <h2>Ventilation</h2>
          <p>Compté {{ fcfa(preview()?.counted) }} · surplus {{ fcfa(surplus()) }}</p>
          @for (line of lines(); track line.businessDate + line.category; let index = $index) {
            <label class="finance-field">{{ line.businessDate }} · {{ category(line.category) }}
              <input class="finance-input" inputmode="numeric" [ngModel]="line.amount" (ngModelChange)="editLine(index, $event)" />
            </label>
          }
          <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="save()">Enregistrer le versement</button>
        </section>
      }
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceCounterComponent implements OnInit {
  private readonly api = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly notes = DENOMINATIONS;
  readonly fcfa = fcfa;
  readonly commercials = signal<OpenCommercial[]>([]);
  readonly commercial = signal('');
  readonly preview = signal<DepositPreview | null>(null);
  readonly lines = signal<DepositAllocation[]>([]);
  readonly quantities = signal<Record<string, number>>({});
  readonly floozRef = signal('');
  readonly floozAmount = signal(0);
  readonly mixxRef = signal('');
  readonly mixxAmount = signal(0);
  readonly busy = signal(false);
  private idempotency = crypto.randomUUID();

  ngOnInit(): void {
    const preset = this.route.snapshot.queryParamMap.get('commercial');
    if (preset) {
      this.commercial.set(preset);
    }
    this.api.openCommercials().subscribe({
      next: (rows) => {
        this.commercials.set(rows);
        if (this.commercial()) {
          this.calculate();
        }
      },
      error: (error) => this.alerts.showError(apiMessage(error, 'Les journées ouvertes ne sont pas disponibles.')),
    });
  }

  choose(username: string): void {
    this.commercial.set(username);
    this.preview.set(null);
    this.lines.set([]);
    this.idempotency = crypto.randomUUID();
  }

  quantity(note: (typeof DENOMINATIONS)[number]): number {
    return this.quantities()[this.key(note)] ?? 0;
  }

  setQuantity(note: (typeof DENOMINATIONS)[number], value: string | number): void {
    const next = { ...this.quantities() };
    next[this.key(note)] = Math.max(0, Math.floor(Number(value) || 0));
    this.quantities.set(next);
  }

  cashTotal(): number {
    return this.notes.reduce((sum, note) => sum + note.faceValue * this.quantity(note), 0);
  }

  surplus(): number {
    const counted = this.cashTotal() + this.floozAmount() + this.mixxAmount();
    const allocated = this.lines().reduce((sum, line) => sum + Number(line.amount || 0), 0);
    return Math.max(0, counted - allocated);
  }

  category(code: string): string {
    return CATEGORY_LABEL[code] ?? code;
  }

  editLine(index: number, value: string | number): void {
    const next = this.lines().map((line, position) =>
      position === index ? { ...line, amount: Number(value) || 0 } : line);
    this.lines.set(next);
  }

  calculate(): void {
    if (!this.commercial()) {
      return;
    }
    this.busy.set(true);
    this.api.preview(this.payload(false)).subscribe({
      next: (sheet) => {
        this.preview.set(sheet);
        this.lines.set(sheet.proposed.map((line) => ({ ...line })));
        this.busy.set(false);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La ventilation n\'a pas pu être calculée.'));
      },
    });
  }

  save(): void {
    this.busy.set(true);
    this.api.receive(this.payload(true)).subscribe({
      next: (detail) => {
        this.alerts.showSuccess('Versement enregistré.');
        void this.router.navigate(['/finance/deposits', detail.deposit.id]);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'Le versement n\'a pas pu être enregistré.'));
      },
    });
  }

  private payload(withAllocations: boolean): ReceiveDepositPayload {
    return {
      commercialUsername: this.commercial(),
      idempotencyKey: this.idempotency,
      bills: this.notes
        .filter((note) => this.quantity(note) > 0)
        .map((note) => ({ faceValue: note.faceValue, kind: note.kind, quantity: this.quantity(note) })),
      mobilePayments: [
        ...(this.floozAmount() > 0 ? [{ mode: 'FLOOZ', amount: this.floozAmount(), reference: this.floozRef() }] : []),
        ...(this.mixxAmount() > 0 ? [{ mode: 'MIXX_BY_YAS', amount: this.mixxAmount(), reference: this.mixxRef() }] : []),
      ],
      allocations: withAllocations ? this.lines() : [],
    };
  }

  private key(note: (typeof DENOMINATIONS)[number]): string {
    return `${note.kind}-${note.faceValue}`;
  }
}
