import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-payroll-deductions',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule],
  template: `
    <section class="page">
      <nav class="breadcrumb"><span>Organisation &amp; Équipe</span><span>/</span><strong>Avances, prêts et retenues</strong></nav>
      <header class="page-header">
        <div>
          <h1>Avances, prêts et retenues</h1>
          <p>Les retenues s'appliquent à la validation de campagne, dans l'ordre de priorité.</p>
        </div>
        <input type="month" [(ngModel)]="month" name="month" (change)="reload()" />
      </header>

      <div class="card">
        <h2>Avances</h2>
        <table class="ely-table">
          <thead><tr><th>Collaborateur</th><th>Mois</th><th>Montant</th><th>Statut</th><th>Actions</th></tr></thead>
          <tbody>
            @for (a of advances(); track a.id) {
              <tr>
                <td>{{ a.staffMemberId }}</td>
                <td>{{ a.payrollMonth }}</td>
                <td>{{ a.amount | number: '1.0-0' }}</td>
                <td>{{ a.status | statusFr }}</td>
                <td>
                  @if (a.status === 'REQUESTED') {
                    <button type="button" class="btn-ely-primary" (click)="decide(a.id, true)">Accorder</button>
                    <button type="button" class="btn-ely-ghost" (click)="decide(a.id, false)">Refuser</button>
                  }
                  @if (a.status === 'APPROVED') {
                    <button type="button" class="btn-ely-primary" (click)="disburse(a.id)">Décaisser</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="card">
        <h2>Prêts</h2>
        <table class="ely-table">
          <thead><tr><th>Collaborateur</th><th>Capital</th><th>Reste</th><th>Statut</th></tr></thead>
          <tbody>
            @for (l of loans(); track l.id) {
              <tr>
                <td>{{ l.staffMemberId }}</td>
                <td>{{ l.principalAmount | number: '1.0-0' }}</td>
                <td>{{ l.remainingAmount | number: '1.0-0' }}</td>
                <td>{{ l.status | statusFr }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="card">
        <h2>Retenues</h2>
        <table class="ely-table">
          <thead><tr><th>Collaborateur</th><th>Libellé</th><th>Montant</th><th>Statut</th></tr></thead>
          <tbody>
            @for (d of deductions(); track d.id) {
              <tr>
                <td>{{ d.staffMemberId }}</td>
                <td>{{ d.label }}</td>
                <td>{{ d.amount | number: '1.0-0' }}</td>
                <td>{{ d.status | statusFr }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </section>
  `,
  styles: [`
    .page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; }
    .breadcrumb { display: flex; gap: 0.5rem; color: var(--ely-text-muted); font-size: 0.85rem; }
    .page-header { display: flex; justify-content: space-between; gap: 1rem; }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; overflow-x: auto; }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.35rem 0.7rem; cursor: pointer; margin-right: 0.35rem; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { background: transparent; border: 1px solid var(--ely-border-subtle); }
  `],
})
export class PayrollDeductionsComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);
  readonly advances = signal<Array<{ id: number; staffMemberId: number; payrollMonth: string; amount: number; status: string }>>([]);
  readonly loans = signal<Array<{ id: number; staffMemberId: number; principalAmount: number; remainingAmount: number; status: string }>>([]);
  readonly deductions = signal<Array<{ id: number; staffMemberId: number; label: string; amount: number; status: string }>>([]);
  month = `${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`;

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.api.listAdvances(this.month).subscribe({
      next: (list) => this.advances.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des avances impossible.'),
    });
    this.api.listLoans().subscribe({
      next: (list) => this.loans.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des prêts impossible.'),
    });
    this.api.listDeductions(this.month).subscribe({
      next: (list) => this.deductions.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des retenues impossible.'),
    });
  }

  decide(id: number, approved: boolean): void {
    this.api.decideAdvance(id, approved).subscribe({
      next: () => this.reload(),
      error: (err) => this.alert.showError(err?.error?.message || 'Décision impossible.'),
    });
  }

  disburse(id: number): void {
    this.api.disburseAdvance(id).subscribe({
      next: () => this.reload(),
      error: (err) => this.alert.showError(err?.error?.message || 'Décaissement impossible.'),
    });
  }
}
