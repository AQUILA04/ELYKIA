import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { PayrollPayslip, PayrollRun } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-payroll-runs',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule],
  template: `
    <section class="payroll-page">
      <nav class="breadcrumb">
        <span>Organisation &amp; Équipe</span>
        <span>/</span>
        <strong>Campagnes de Paie &amp; Bulletins</strong>
      </nav>

      <header class="page-header">
        <div>
          <h1>Campagnes de paie</h1>
          <p>Préparation mensuelle, validation double contrôle, bulletins et décaissements.</p>
        </div>
        <div class="prepare-bar">
          <input type="month" [(ngModel)]="targetMonth" name="targetMonth" />
          <button type="button" class="btn-ely-primary" (click)="prepareRun()">
            Préparer la paie
          </button>
          <input [(ngModel)]="verifyCode" name="verifyCode" placeholder="Code ELY-PAY-…" />
          <button type="button" class="btn-ely-ghost" (click)="verifyPayslip()">Vérifier</button>
        </div>
      </header>

      <div class="card">
        <h2>Historique des campagnes</h2>
        @if (runs().length === 0) {
          <p class="muted">Aucune campagne de paie enregistrée.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Mois</th>
                <th>Effectif</th>
                <th>Brut (FCFA)</th>
                <th>Retenues</th>
                <th>Net à payer</th>
                <th>Payé</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (r of runs(); track r.id) {
                <tr>
                  <td><code>{{ r.reference }}</code></td>
                  <td>{{ r.payrollMonth }}</td>
                  <td>{{ r.staffCount }}</td>
                  <td>{{ r.totalGross | number: '1.0-0' }}</td>
                  <td>{{ r.totalDeductions | number: '1.0-0' }}</td>
                  <td><strong>{{ r.totalNet | number: '1.0-0' }}</strong></td>
                  <td>{{ r.totalPaid | number: '1.0-0' }}</td>
                  <td><span class="pill">{{ r.status | statusFr }}</span></td>
                  <td class="actions-cell">
                    <button type="button" class="btn-ely-ghost" (click)="selectRun(r)">Bulletins</button>
                    <button type="button" class="btn-ely-ghost" (click)="downloadLedger(r)">Livre PDF</button>
                    @if (r.status === 'PREPARED') {
                      <button type="button" class="btn-ely-primary" (click)="validateRun(r)">Valider</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      @if (selectedRun()) {
        <div class="card">
          <h2>Bulletins — {{ selectedRun()?.reference }}</h2>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Matricule</th>
                <th>Collaborateur</th>
                <th>Fixe proratisé</th>
                <th>Variable</th>
                <th>Retenues</th>
                <th>Net</th>
                <th>Code</th>
                <th>Statut</th>
                <th>Paiement</th>
              </tr>
            </thead>
            <tbody>
              @for (s of payslips(); track s.id) {
                <tr>
                  <td><code>{{ s.matricule }}</code></td>
                  <td><strong>{{ s.staffFullName }}</strong></td>
                  <td>{{ s.baseSalaryProrated | number: '1.0-0' }}</td>
                  <td>{{ s.variableEarnings | number: '1.0-0' }}</td>
                  <td>{{ s.deductionsTotal | number: '1.0-0' }}</td>
                  <td><strong>{{ s.netPayable | number: '1.0-0' }}</strong></td>
                  <td><code>{{ s.authenticityCode }}</code></td>
                  <td><span class="pill">{{ s.paymentStatus | statusFr }}</span></td>
                  <td class="actions-cell">
                    <button type="button" class="btn-ely-ghost" (click)="downloadPayslip(s)">PDF</button>
                    @if (selectedRun()?.status !== 'PREPARED' && s.paymentStatus !== 'PAID') {
                      <button type="button" class="btn-ely-primary" (click)="paySlip(s)">Payer (Espèces)</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
  styles: [`
    .payroll-page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; color: var(--ely-text-primary); }
    .breadcrumb { display: flex; gap: 0.5rem; font-size: 0.85rem; color: var(--ely-text-muted); }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; font-size: 1.5rem; }
    .page-header p, .muted { margin: 0; color: var(--ely-text-muted); }
    .prepare-bar { display: flex; gap: 0.5rem; align-items: center; }
    .prepare-bar input { padding: 0.45rem 0.7rem; border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); background: var(--ely-surface-card); color: var(--ely-text-primary); }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-md, 0.75rem); padding: 1rem 1.25rem; overflow-x: auto; }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .actions-cell { display: flex; gap: 0.5rem; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.5rem 0.9rem; cursor: pointer; font-weight: 600; }
    .btn-ely-ghost { background: transparent; color: var(--ely-primary); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.4rem 0.75rem; cursor: pointer; }
    .pill { padding: 0.2rem 0.55rem; border-radius: 999px; font-size: 0.75rem; background: var(--ely-surface-subtle); }
  `],
})
export class PayrollRunsComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly runs = signal<PayrollRun[]>([]);
  readonly selectedRun = signal<PayrollRun | null>(null);
  readonly payslips = signal<PayrollPayslip[]>([]);

  targetMonth = `${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`;
  verifyCode = '';

  ngOnInit(): void {
    this.loadRuns();
  }

  loadRuns(): void {
    this.api.listRuns().subscribe({
      next: (list) => this.runs.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur chargement campagnes.'),
    });
  }

  prepareRun(): void {
    this.api.prepareRun(this.targetMonth).subscribe({
      next: (run) => {
        this.alert.showSuccess(`Campagne ${run.reference} préparée.`);
        this.loadRuns();
        this.selectRun(run);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Préparation impossible.'),
    });
  }

  validateRun(run: PayrollRun): void {
    this.api.validateRun(run.id).subscribe({
      next: (validated) => {
        this.alert.showSuccess(`Campagne ${validated.reference} validée et figée.`);
        this.loadRuns();
        this.selectRun(validated);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Validation refusée.'),
    });
  }

  selectRun(run: PayrollRun): void {
    this.selectedRun.set(run);
    this.api.listPayslips(run.id).subscribe({
      next: (list) => this.payslips.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur chargement bulletins.'),
    });
  }

  downloadLedger(run: PayrollRun): void {
    this.api.ledgerPdf(run.id).subscribe({
      next: (blob) => this.openBlob(blob, `${run.reference}.pdf`),
      error: (err) => this.alert.showError(err?.error?.message || 'Livre de paie indisponible.'),
    });
  }

  downloadPayslip(slip: PayrollPayslip): void {
    this.api.payslipPdf(slip.id).subscribe({
      next: (blob) => this.openBlob(blob, `${slip.authenticityCode}.pdf`),
      error: (err) => this.alert.showError(err?.error?.message || 'Bulletin indisponible.'),
    });
  }

  verifyPayslip(): void {
    this.api.verifyPayslip(this.verifyCode).subscribe({
      next: (slip) => this.alert.showSuccess(`Bulletin authentique : ${slip.staffFullName} · ${slip.payrollMonth}.`),
      error: (err) => this.alert.showError(err?.error?.message || 'Code inconnu.'),
    });
  }

  private openBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
  }

  paySlip(slip: PayrollPayslip): void {
    this.api.payPayslip(slip.id, 'CASH').subscribe({
      next: () => {
        this.alert.showSuccess(`Paiement enregistré pour ${slip.staffFullName}.`);
        const run = this.selectedRun();
        this.loadRuns();
        if (run) this.selectRun(run);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Paiement impossible.'),
    });
  }
}
