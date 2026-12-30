import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { PayrollDispute, PayrollDisputeStatus } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';

@Component({
  selector: 'app-payroll-disputes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page">
      <nav class="breadcrumb"><span>Organisation &amp; Équipe</span><span>/</span><strong>Contestations de gains</strong></nav>
      <header class="page-header">
        <div>
          <h1>Contestations de gains</h1>
          <p>Un ajustement accordé est payé ou repris par la prochaine campagne de paie.</p>
        </div>
        <label>Statut
          <select [(ngModel)]="status" name="status" (ngModelChange)="reload()">
            <option value="OPEN">En attente</option>
            <option value="APPROVED">Acceptées</option>
            <option value="REJECTED">Rejetées</option>
            <option value="">Toutes</option>
          </select>
        </label>
      </header>

      <div class="card">
        @if (disputes().length === 0) {
          <p class="muted">Aucune contestation.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Collaborateur</th><th>Journée</th><th>Gain</th><th>Attendu</th><th>Motif</th><th>Statut</th><th>Actions</th></tr>
            </thead>
            <tbody>
              @for (d of disputes(); track d.id) {
                <tr>
                  <td>{{ d.staffFullName }} <code>{{ d.matricule }}</code></td>
                  <td>{{ d.businessDate }}</td>
                  <td>{{ d.netVariable | number: '1.0-0' }}</td>
                  <td>{{ d.expectedAmount | number: '1.0-0' }}</td>
                  <td>{{ d.reason }}</td>
                  <td>
                    {{ statusLabels[d.status] }}
                    @if (d.status !== 'OPEN') {
                      <div class="muted">{{ d.resolvedBy }} — {{ d.resolutionNote }}</div>
                    }
                    @if (d.adjustmentAmount) {
                      <div>Ajustement : {{ d.adjustmentAmount | number: '1.0-0' }} FCFA</div>
                    }
                  </td>
                  <td>
                    @if (d.status === 'OPEN') {
                      <button type="button" class="btn-ely-ghost" [attr.data-testid]="'e2e-dispute-handle-' + d.id" (click)="select(d)">Traiter</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      @if (selected(); as d) {
        <form class="card" data-testid="e2e-dispute-decision" (ngSubmit)="decide(true)">
          <h2>{{ d.staffFullName }} — {{ d.businessDate }}</h2>
          <label>Ajustement à accorder (FCFA, négatif pour une reprise)
            <input type="number" [(ngModel)]="amount" name="amount" />
          </label>
          <label>Réponse au collaborateur
            <input type="text" maxlength="500" [(ngModel)]="note" name="note" />
          </label>
          <div class="actions">
            <button type="submit" class="btn-ely-primary" [disabled]="deciding()">Accepter</button>
            <button type="button" class="btn-ely-ghost" [disabled]="deciding() || !note.trim()" (click)="decide(false)">Rejeter</button>
            <button type="button" class="btn-ely-ghost" (click)="selected.set(null)">Fermer</button>
          </div>
        </form>
      }
    </section>
  `,
  styles: [`
    .page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; color: var(--ely-text-primary); }
    .breadcrumb { display: flex; gap: 0.5rem; color: var(--ely-text-muted); font-size: 0.85rem; }
    .page-header { display: flex; justify-content: space-between; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; }
    .muted, .page-header p { color: var(--ely-text-muted); }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; overflow-x: auto; }
    form.card { display: flex; flex-direction: column; gap: 0.75rem; }
    label { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; }
    input, select { padding: 0.45rem 0.7rem; border: 1px solid var(--ely-border-subtle); border-radius: 0.5rem; background: var(--ely-surface-page); color: var(--ely-text-primary); }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .actions { display: flex; gap: 0.5rem; }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.4rem 0.75rem; cursor: pointer; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { background: transparent; border: 1px solid var(--ely-border-subtle); color: var(--ely-primary); }
  `],
})
export class PayrollDisputesComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly statusLabels = { OPEN: 'En attente', APPROVED: 'Acceptée', REJECTED: 'Rejetée' };
  readonly disputes = signal<PayrollDispute[]>([]);
  readonly selected = signal<PayrollDispute | null>(null);
  readonly deciding = signal(false);
  status: PayrollDisputeStatus | '' = 'OPEN';
  amount: number | null = null;
  note = '';

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.selected.set(null);
    this.api.listDisputes(this.status || undefined).subscribe({
      next: (list) => this.disputes.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des contestations impossible.'),
    });
  }

  select(dispute: PayrollDispute): void {
    this.note = '';
    this.amount =
      dispute.expectedAmount != null && dispute.netVariable != null
        ? dispute.expectedAmount - dispute.netVariable
        : null;
    this.selected.set(dispute);
  }

  async decide(approved: boolean): Promise<void> {
    const dispute = this.selected();
    if (!dispute || this.deciding()) {
      return;
    }
    const amount = approved ? Number(this.amount) || 0 : 0;
    const confirmed = await this.alert.showConfirmation(
      approved ? 'Accepter la contestation ?' : 'Rejeter la contestation ?',
      approved
        ? `Ajustement accordé à ${dispute.staffFullName} : ${amount} FCFA.`
        : `Aucun ajustement pour ${dispute.staffFullName}.`,
      'Confirmer',
      'Annuler',
    );
    if (!confirmed) {
      return;
    }
    this.deciding.set(true);
    this.api
      .resolveDispute(dispute.id, {
        approved,
        resolutionNote: this.note.trim(),
        adjustmentAmount: approved ? amount : null,
      })
      .subscribe({
        next: () => {
          this.deciding.set(false);
          this.alert.showSuccess(approved ? 'Contestation acceptée.' : 'Contestation rejetée.');
          this.reload();
        },
        error: (err) => {
          this.deciding.set(false);
          this.alert.showError(err?.error?.message || 'Décision refusée.');
        },
      });
  }
}
