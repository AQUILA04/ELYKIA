import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { PayrollActivityType, PayrollRateOverride } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';

const ACTIVITY_LABELS: Record<PayrollActivityType, string> = {
  CREDIT_SALE: 'Vente à crédit validée',
  CASH_SALE: 'Vente au comptant',
  CREDIT_RECOVERY: 'Recouvrement crédit',
  RM_LATE_RECOVERY: 'Recouvrement de crédit échu',
  TONTINE_COLLECTION: 'Collecte tontine',
  RM_SHARED_RECOVERY: 'Part sur encaissement du chef',
  TONTINE_ONLINE: 'Tontine payée en ligne',
  MEMBERSHIP_FEE: 'Carnet vendu (adhésion)',
  FIXED_BONUS: 'Prime fixe',
};

@Component({
  selector: 'app-rate-overrides',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="card" data-testid="e2e-rate-overrides">
      <h2>Dérogations par personne</h2>
      <p class="muted">Une dérogation remplace, pour un contrat, le taux ou le montant d'une activité du barème.</p>
      <label>Contrat
        <select [(ngModel)]="contractId" name="contractId" (ngModelChange)="load()">
          <option [ngValue]="null">Choisir un collaborateur</option>
          @for (c of contracts(); track c.id) {
            <option [ngValue]="c.id">{{ c.label }}</option>
          }
        </select>
      </label>

      @if (contractId) {
        @if (overrides().length === 0) {
          <p class="muted">Aucune dérogation sur ce contrat.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Activité</th><th>Valeur</th><th>Du</th><th>Au</th><th>Motif</th><th>Actions</th></tr>
            </thead>
            <tbody>
              @for (o of overrides(); track o.id) {
                <tr>
                  <td>{{ labels[o.activityType] }}</td>
                  <td>{{ o.overrideRate != null ? o.overrideRate + ' %' : o.overrideFlat + ' FCFA par opération' }}</td>
                  <td>{{ o.effectiveFrom }}</td>
                  <td>{{ o.effectiveTo || '—' }}</td>
                  <td>{{ o.reason }}</td>
                  <td>
                    @if (!o.effectiveTo || o.effectiveTo >= today) {
                      <button type="button" class="btn-ely-ghost" (click)="stop(o)">Arrêter</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }

        <form (ngSubmit)="create()">
          <div class="grid">
            <label>Activité
              <select [(ngModel)]="activity" name="activity">
                @for (a of activities; track a) {
                  <option [value]="a">{{ labels[a] }}</option>
                }
              </select>
            </label>
            <label>Type de valeur
              <select [(ngModel)]="kind" name="kind">
                <option value="rate">Taux (%)</option>
                <option value="flat">Montant par opération (FCFA)</option>
              </select>
            </label>
            <label>Valeur <input type="number" min="0" step="0.1" [(ngModel)]="value" name="value" required /></label>
            <label>Date d'effet <input type="date" [(ngModel)]="from" name="from" required /></label>
            <label>Date de fin (facultative) <input type="date" [(ngModel)]="to" name="to" /></label>
            <label>Motif <input type="text" maxlength="400" [(ngModel)]="reason" name="reason" required /></label>
          </div>
          <button type="submit" class="btn-ely-primary" [disabled]="busy() || !canSubmit()">Ajouter la dérogation</button>
        </form>
      }
    </div>
  `,
  styles: [`
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem 1.25rem; overflow-x: auto; }
    .muted { color: var(--ely-text-muted); }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 0.75rem; margin: 0.75rem 0; }
    label { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; }
    input, select { padding: 0.45rem 0.7rem; border: 1px solid var(--ely-border-subtle); border-radius: 0.5rem; background: var(--ely-surface-page); color: var(--ely-text-primary); }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.5rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.4rem 0.75rem; cursor: pointer; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { background: transparent; border: 1px solid var(--ely-border-subtle); color: var(--ely-primary); }
  `],
})
export class RateOverridesComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly contracts = signal<Array<{ id: number; label: string }>>([]);
  readonly overrides = signal<PayrollRateOverride[]>([]);
  readonly busy = signal(false);
  readonly labels = ACTIVITY_LABELS;
  readonly activities = Object.keys(ACTIVITY_LABELS) as PayrollActivityType[];
  readonly today = new Date().toISOString().slice(0, 10);

  contractId: number | null = null;
  activity: PayrollActivityType = 'CREDIT_RECOVERY';
  kind: 'rate' | 'flat' = 'rate';
  value: number | null = null;
  from = this.today;
  to = '';
  reason = '';

  ngOnInit(): void {
    this.api.listStaff().subscribe({
      next: (staff) => {
        const names = new Map(staff.map((s) => [s.id, s.fullName]));
        this.api.listContracts().subscribe({
          next: (list) =>
            this.contracts.set(
              list
                .filter((c) => c.status === 'ACTIVE' || c.status === 'EXPIRING_SOON')
                .map((c) => ({ id: c.id, label: `${names.get(c.staffMemberId) ?? c.staffMemberId} — ${c.contractNumber}` })),
            ),
          error: (err) => this.alert.showError(err?.error?.message || 'Chargement des contrats impossible.'),
        });
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement du personnel impossible.'),
    });
  }

  load(): void {
    this.overrides.set([]);
    if (!this.contractId) {
      return;
    }
    this.api.listRateOverrides(this.contractId).subscribe({
      next: (list) => this.overrides.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des dérogations impossible.'),
    });
  }

  canSubmit(): boolean {
    return this.value != null && String(this.value) !== '' && !!this.from && !!this.reason.trim();
  }

  create(): void {
    if (!this.contractId || !this.canSubmit() || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api
      .createRateOverride({
        staffContractId: this.contractId,
        activityType: this.activity,
        overrideRate: this.kind === 'rate' ? Number(this.value) : null,
        overrideFlat: this.kind === 'flat' ? Number(this.value) : null,
        effectiveFrom: this.from,
        effectiveTo: this.to || null,
        reason: this.reason.trim(),
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.value = null;
          this.reason = '';
          this.alert.showSuccess('Dérogation enregistrée.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alert.showError(err?.error?.message || 'Dérogation refusée.');
        },
      });
  }

  async stop(override: PayrollRateOverride): Promise<void> {
    const confirmed = await this.alert.showConfirmation(
      'Arrêter la dérogation ?',
      'Le barème du poste s\'applique à partir d\'aujourd\'hui. Les journées passées ne changent pas.',
      'Arrêter',
      'Annuler',
    );
    if (!confirmed) {
      return;
    }
    this.api.stopRateOverride(override.id).subscribe({
      next: () => this.load(),
      error: (err) => this.alert.showError(err?.error?.message || 'Arrêt refusé.'),
    });
  }
}
