import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { PayrollDailyEarning } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';

@Component({
  selector: 'app-payroll-daily',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page">
      <nav class="breadcrumb"><span>Organisation &amp; Équipe</span><span>/</span><strong>Gains du jour</strong></nav>
      <header class="page-header">
        <div>
          <h1>Gains quotidiens</h1>
          <p>Les volumes viennent des ventes et des mises. Un jour clos fige le gain.</p>
        </div>
        <div class="filters">
          <input type="date" [(ngModel)]="from" name="from" />
          <input type="date" [(ngModel)]="to" name="to" />
          <button type="button" class="btn-ely-primary" (click)="reload()">Afficher</button>
        </div>
      </header>
      <div class="card">
        @if (earnings().length === 0) {
          <p class="muted">Aucun gain sur la période.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Date</th><th>Collaborateur</th><th>Brut</th><th>Ajustements</th><th>Net</th><th>Statut</th></tr>
            </thead>
            <tbody>
              @for (e of earnings(); track e.id) {
                <tr>
                  <td>{{ e.businessDate }}</td>
                  <td>{{ e.staffMemberId }}</td>
                  <td>{{ e.grossVariable | number: '1.0-0' }}</td>
                  <td>{{ e.adjustmentsTotal | number: '1.0-0' }}</td>
                  <td>{{ e.netVariable | number: '1.0-0' }}</td>
                  <td>{{ e.status === 'FROZEN' ? 'Figé' : 'Provisoire' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>
    </section>
  `,
  styles: [`
    .page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; }
    .breadcrumb { display: flex; gap: 0.5rem; color: var(--ely-text-muted); font-size: 0.85rem; }
    .page-header { display: flex; justify-content: space-between; gap: 1rem; flex-wrap: wrap; }
    .filters { display: flex; gap: 0.5rem; align-items: center; }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; border-radius: 0.5rem; padding: 0.45rem 0.8rem; cursor: pointer; }
    .muted { color: var(--ely-text-muted); }
  `],
})
export class PayrollDailyComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);
  readonly earnings = signal<PayrollDailyEarning[]>([]);
  from = '';
  to = '';

  ngOnInit(): void {
    const now = new Date();
    this.to = this.iso(now);
    this.from = this.iso(new Date(now.getFullYear(), now.getMonth(), 1));
    this.reload();
  }

  reload(): void {
    this.api.listDailyEarnings(this.from, this.to).subscribe({
      next: (list) => this.earnings.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des gains impossible.'),
    });
  }

  private iso(date: Date): string {
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${month}-${day}`;
  }
}
