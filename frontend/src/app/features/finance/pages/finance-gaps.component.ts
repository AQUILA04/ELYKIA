import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElyPaginatorComponent } from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { CashGap, CreditBalance, FinanceDeskService, apiMessage, fcfa } from '../finance-desk.service';
import { FINANCE_PAGE_STYLES } from '../finance-page.styles';

@Component({
  selector: 'app-finance-gaps',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent, ElyPaginatorComponent],
  template: `
    <div class="finance-page">
      <ely-page-header
        surtitle="Finance et caisse"
        title="Écarts et avoirs"
        subtitle="Un manquant se reporte, devient une dette ou s'accorde. Un surplus reste un avoir et couvre le prochain manquant ; il ne se restitue qu'à la fin du contrat du commercial."
        icon="balance" />
      @if (loading()) {
        <ely-empty-state title="Chargement" [loading]="true" icon="hourglass_empty" />
      } @else if (page().content.length === 0) {
        <section class="finance-card">
          <ely-empty-state title="Aucun écart à décider" icon="check_circle" />
        </section>
      } @else {
        @for (gap of page().content; track gap.id) {
          <section class="finance-card">
            <strong>{{ gap.commercialUsername }}</strong>
            <p class="finance-muted">{{ gap.businessDate }} — {{ label(gap) }} — reste {{ fcfa(gap.remaining) }}</p>
            @if (gap.note) {
              <p>{{ gap.note }}</p>
            }
            @if (gap.status !== 'DECIDED') {
              <label class="finance-field">Date limite du report
                <input class="finance-input" type="date" [ngModel]="drafts()[gap.id]?.until" (ngModelChange)="setUntil(gap.id, $event)" />
              </label>
              <label class="finance-field">Motif
                <input class="finance-input" [ngModel]="drafts()[gap.id]?.note" (ngModelChange)="setNote(gap.id, $event)" />
              </label>
              <div class="finance-actions">
                <button type="button" class="finance-btn" [disabled]="busy()" (click)="decide(gap.id, 'DEFER')">Reporter</button>
                <button type="button" class="finance-btn" [disabled]="busy()" (click)="decide(gap.id, 'APPLY_CREDIT')">Imputer l'avoir</button>
                <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="decide(gap.id, 'DEBT')">Mettre en dette</button>
                <button type="button" class="finance-btn" [disabled]="busy()" (click)="decide(gap.id, 'WRITE_OFF')">Accorder</button>
              </div>
            }
          </section>
        }
        <ely-paginator
          [pageIndex]="page().page.number"
          [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements"
          [totalPages]="page().page.totalPages"
          (pageChange)="changePage($event.page, $event.size)" />
      }
      <section class="finance-card">
        <h2>Avoirs</h2>
        @if (balances().length === 0) {
          <p class="finance-muted">Aucun avoir en cours.</p>
        } @else {
          @for (row of balances(); track row.commercialUsername) {
            <p>{{ row.commercialUsername }} — {{ fcfa(row.balance) }}</p>
          }
        }
        <label class="finance-field">Commercial
          <input class="finance-input" [ngModel]="refundUser()" (ngModelChange)="refundUser.set($event)" />
        </label>
        <label class="finance-field">Montant
          <input class="finance-input" inputmode="decimal" [ngModel]="refundAmount()" (ngModelChange)="refundAmount.set($event)" />
        </label>
        <label class="finance-field">Motif
          <select class="finance-input" [ngModel]="refundReason()" (ngModelChange)="refundReason.set($event)">
            <option value="DEPARTURE">Fin du contrat du commercial</option>
          </select>
        </label>
        <label class="finance-field">Précision
          <input class="finance-input" [ngModel]="refundNote()" (ngModelChange)="refundNote.set($event)" />
        </label>
        <button type="button" class="finance-btn finance-btn--primary" [disabled]="busy()" (click)="refund()">Restituer en espèces</button>
      </section>
    </div>
  `,
  styles: [FINANCE_PAGE_STYLES],
})
export class FinanceGapsComponent implements OnInit {
  private readonly desk = inject(FinanceDeskService);
  private readonly alerts = inject(AlertService);

  readonly fcfa = fcfa;
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly page = signal<ElyPage<CashGap>>(emptyElyPage());
  readonly balances = signal<CreditBalance[]>([]);
  readonly drafts = signal<Record<number, { until: string; note: string }>>({});
  readonly refundUser = signal('');
  readonly refundAmount = signal('');
  readonly refundReason = signal('DEPARTURE');
  readonly refundNote = signal('');

  ngOnInit(): void {
    this.load(0, 20);
  }

  changePage(page: number, size: number): void {
    this.load(page, size);
  }

  label(gap: CashGap): string {
    if (gap.overdue) {
      return 'Report dépassé';
    }
    switch (gap.status) {
      case 'OPEN': return 'À décider';
      case 'DEFERRED': return 'Reporté';
      case 'DECIDED': return gap.decision === 'DEBT' ? 'Dette ' + (gap.debtReference ?? '') : 'Décidé';
      default: return gap.status;
    }
  }

  setUntil(id: number, until: string): void {
    this.drafts.update((current) => ({ ...current, [id]: { until, note: current[id]?.note ?? '' } }));
  }

  setNote(id: number, note: string): void {
    this.drafts.update((current) => ({ ...current, [id]: { until: current[id]?.until ?? '', note } }));
  }

  decide(id: number, decision: string): void {
    const draft = this.drafts()[id] ?? { until: '', note: '' };
    this.busy.set(true);
    this.desk.decideGap(id, decision, draft.until, draft.note).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Décision enregistrée.');
        this.load(this.page().page.number, this.page().page.size);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'La décision n’a pas pu être enregistrée.'));
      },
    });
  }

  refund(): void {
    const amount = Number(this.refundAmount().replace(',', '.'));
    if (!this.refundUser().trim() || !Number.isFinite(amount) || amount <= 0) {
      this.alerts.showError('Indiquez le commercial et le montant à restituer.');
      return;
    }
    this.busy.set(true);
    this.desk.refundCredit({
      commercialUsername: this.refundUser().trim(),
      amount,
      reason: this.refundReason(),
      note: this.refundNote(),
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.refundAmount.set('');
        this.refundNote.set('');
        this.alerts.showSuccess('Avoir restitué.');
        this.load(this.page().page.number, this.page().page.size);
      },
      error: (error) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(error, 'L’avoir n’a pas pu être restitué.'));
      },
    });
  }

  private load(page: number, size: number): void {
    this.loading.set(true);
    this.desk.gaps(page, size).subscribe({
      next: (value) => {
        this.page.set(value);
        this.loading.set(false);
      },
      error: (error) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(error, 'Les écarts n’ont pas pu être chargés.'));
      },
    });
    this.desk.creditBalances().subscribe({
      next: (rows) => this.balances.set(rows),
      error: () => this.balances.set([]),
    });
  }
}
