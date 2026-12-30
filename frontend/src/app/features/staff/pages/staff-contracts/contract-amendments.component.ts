import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnChanges, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import {
  StaffContract,
  StaffContractAmendment,
  StaffJobRoleRef,
  StaffRemunerationMode,
} from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';

const MODE_LABELS: Record<StaffRemunerationMode, string> = {
  FIXED_ONLY: 'Fixe seul',
  VARIABLE_ONLY: 'Variable seul',
  FIXED_PLUS_VARIABLE: 'Fixe et variable',
  STIPEND: 'Indemnité',
};

const STATUS_LABELS = { PENDING_VALIDATION: 'En attente', APPROVED: 'Approuvé', REJECTED: 'Rejeté' };

@Component({
  selector: 'app-contract-amendments',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="card" data-testid="e2e-amendments">
      <header>
        <h2>Avenants du contrat {{ contract.contractNumber }}</h2>
        <button type="button" class="btn-ely-ghost" (click)="closed.emit()">Fermer</button>
      </header>

      @if (amendments().length === 0) {
        <p class="muted">Aucun avenant.</p>
      } @else {
        <table class="ely-table">
          <thead>
            <tr><th>N°</th><th>Date d'effet</th><th>Changements</th><th>Motif</th><th>Statut</th><th>Décision</th></tr>
          </thead>
          <tbody>
            @for (a of amendments(); track a.id) {
              <tr>
                <td>{{ a.amendmentNumber }}</td>
                <td>{{ a.effectiveDate }}</td>
                <td>{{ changes(a) }}</td>
                <td>{{ a.reason }}</td>
                <td>{{ statusLabels[a.status] }}<div class="muted">{{ a.decisionNote }}</div></td>
                <td>
                  @if (a.status === 'PENDING_VALIDATION') {
                    <input type="text" maxlength="500" placeholder="Note de décision" [(ngModel)]="notes[a.id]" [name]="'note' + a.id" />
                    <button type="button" class="btn-ely-primary" [disabled]="busy()" (click)="decide(a, true)">Approuver</button>
                    <button type="button" class="btn-ely-ghost" [disabled]="busy() || !notes[a.id]?.trim()" (click)="decide(a, false)">Rejeter</button>
                  } @else {
                    {{ a.decidedBy }}
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }

      @if (contract.status === 'ACTIVE' || contract.status === 'EXPIRING_SOON') {
        <form (ngSubmit)="submit()">
          <h3>Nouvel avenant</h3>
          <div class="grid">
            <label>Date d'effet <input type="date" [(ngModel)]="effectiveDate" name="effectiveDate" required /></label>
            <label>Motif <input type="text" maxlength="500" [(ngModel)]="reason" name="reason" required /></label>
            <label>Nouveau salaire de base <input type="number" min="0" [(ngModel)]="salary" name="salary" /></label>
            <label>Nouveau poste
              <select [(ngModel)]="jobRole" name="jobRole">
                <option value="">Inchangé</option>
                @for (r of jobRoles; track r.code) {
                  <option [value]="r.code">{{ r.label }}</option>
                }
              </select>
            </label>
            <label>Nouveau mode de rémunération
              <select [(ngModel)]="mode" name="mode">
                <option value="">Inchangé</option>
                @for (m of modes; track m) {
                  <option [value]="m">{{ modeLabels[m] }}</option>
                }
              </select>
            </label>
            <label>Nouvelle date de fin <input type="date" [(ngModel)]="endDate" name="endDate" /></label>
          </div>
          <button type="submit" class="btn-ely-primary" [disabled]="busy() || !canSubmit()">Demander l'avenant</button>
        </form>
      }
    </div>
  `,
  styles: [`
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; overflow-x: auto; }
    header { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }
    .muted { color: var(--ely-text-muted); }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 0.75rem; margin-bottom: 0.75rem; }
    label { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; }
    input, select { padding: 0.45rem 0.7rem; border: 1px solid var(--ely-border-subtle); border-radius: 0.5rem; background: var(--ely-surface-page); color: var(--ely-text-primary); }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.5rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.4rem 0.75rem; cursor: pointer; margin-right: 0.25rem; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { background: transparent; border: 1px solid var(--ely-border-subtle); color: var(--ely-primary); }
  `],
})
export class ContractAmendmentsComponent implements OnChanges {
  @Input({ required: true }) contract!: StaffContract;
  @Input() jobRoles: StaffJobRoleRef[] = [];
  @Output() closed = new EventEmitter<void>();
  @Output() changed = new EventEmitter<void>();

  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly amendments = signal<StaffContractAmendment[]>([]);
  readonly busy = signal(false);
  readonly modes = Object.keys(MODE_LABELS) as StaffRemunerationMode[];
  readonly modeLabels = MODE_LABELS;
  readonly statusLabels = STATUS_LABELS;
  notes: Record<number, string> = {};

  effectiveDate = '';
  reason = '';
  salary: number | null = null;
  jobRole = '';
  mode: StaffRemunerationMode | '' = '';
  endDate = '';

  ngOnChanges(): void {
    this.reset();
    this.load();
  }

  load(): void {
    this.api.listAmendments(this.contract.id).subscribe({
      next: (list) => this.amendments.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des avenants impossible.'),
    });
  }

  changes(a: StaffContractAmendment): string {
    return [
      a.newBaseSalary != null ? `Salaire : ${a.newBaseSalary} FCFA` : '',
      a.newJobRoleCode ? `Poste : ${this.jobRoles.find((r) => r.code === a.newJobRoleCode)?.label ?? a.newJobRoleCode}` : '',
      a.newRemunerationMode ? `Mode : ${MODE_LABELS[a.newRemunerationMode]}` : '',
      a.newEndDate ? `Fin : ${a.newEndDate}` : '',
    ].filter(Boolean).join(' · ');
  }

  canSubmit(): boolean {
    const hasChange = this.hasSalary() || !!this.jobRole || !!this.mode || !!this.endDate;
    return !!this.effectiveDate && !!this.reason.trim() && hasChange;
  }

  submit(): void {
    if (!this.canSubmit() || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api
      .createAmendment(this.contract.id, {
        effectiveDate: this.effectiveDate,
        reason: this.reason.trim(),
        newBaseSalary: this.hasSalary() ? Number(this.salary) : null,
        newJobRoleCode: this.jobRole || null,
        newRemunerationMode: this.mode || null,
        newEndDate: this.endDate || null,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.alert.showSuccess('Avenant demandé. Il attend une décision.');
          this.reset();
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alert.showError(err?.error?.message || 'Avenant refusé.');
        },
      });
  }

  async decide(amendment: StaffContractAmendment, approved: boolean): Promise<void> {
    if (this.busy()) {
      return;
    }
    const confirmed = await this.alert.showConfirmation(
      approved ? 'Approuver l\'avenant ?' : 'Rejeter l\'avenant ?',
      approved ? `Le contrat est modifié tout de suite : ${this.changes(amendment)}.` : 'Le contrat reste inchangé.',
      'Confirmer',
      'Annuler',
    );
    if (!confirmed) {
      return;
    }
    this.busy.set(true);
    this.api.decideAmendment(amendment.id, approved, this.notes[amendment.id]?.trim() ?? '').subscribe({
      next: () => {
        this.busy.set(false);
        this.alert.showSuccess(approved ? 'Avenant approuvé.' : 'Avenant rejeté.');
        this.load();
        this.changed.emit();
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Décision refusée.');
      },
    });
  }

  private hasSalary(): boolean {
    return this.salary != null && String(this.salary) !== '';
  }

  private reset(): void {
    this.effectiveDate = '';
    this.reason = '';
    this.salary = null;
    this.jobRole = '';
    this.mode = '';
    this.endDate = '';
    this.notes = {};
  }
}
