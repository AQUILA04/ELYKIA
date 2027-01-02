import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { MyRemunerationView, PayrollDailyEarning, PayrollDispute } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-my-remuneration',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule],
  template: `
    <section class="self-page">
      <header class="page-header">
        <div>
          <h1>Ma rémunération</h1>
          <p>Suivi strictement personnel de vos gains quotidiens, avances et bulletins de paie.</p>
        </div>
        <input type="month" [(ngModel)]="month" (ngModelChange)="load()" />
      </header>

      @if (data()) {
        <div class="kpi-strip">
          <article class="kpi-card">
            <span class="kpi-label">Collaborateur</span>
            <strong>{{ data()?.fullName }} ({{ data()?.matricule }})</strong>
          </article>
          <article class="kpi-card">
            <span class="kpi-label">Salaire de base</span>
            <strong class="kpi-value">{{ data()?.baseSalary | number: '1.0-0' }} FCFA</strong>
          </article>
          <article class="kpi-card">
            <span class="kpi-label">Variable cumulé (mois)</span>
            <strong class="kpi-value">{{ data()?.variableEarningsMtd | number: '1.0-0' }} FCFA</strong>
            @if (data()?.pendingVariableMtd) {
              <span class="kpi-label" data-testid="e2e-payroll-pending">dont {{ data()?.pendingVariableMtd | number: '1.0-0' }} FCFA en attente du versement à la caisse</span>
            }
          </article>
        </div>

        <div class="card">
          <h2>Mes gains du mois</h2>
          @if ((data()?.dailyEarnings?.length ?? 0) === 0) {
            <p class="muted">Aucun gain sur ce mois.</p>
          } @else {
            <table class="ely-table">
              <thead>
                <tr><th>Date</th><th>Gain (FCFA)</th><th>Statut</th><th>Contestation</th></tr>
              </thead>
              <tbody>
                @for (e of data()?.dailyEarnings ?? []; track e.id) {
                  <tr>
                    <td>{{ e.businessDate }}</td>
                    <td>{{ e.netVariable | number: '1.0-0' }}</td>
                    <td>{{ e.status === 'FROZEN' ? 'Figé' : 'Provisoire' }}</td>
                    <td>
                      @if (openDisputeFor(e)) {
                        <span class="muted">En attente</span>
                      } @else {
                        <button type="button" class="btn-ely-ghost" [attr.data-testid]="'e2e-dispute-open-' + e.id" (click)="startDispute(e)">Contester</button>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </div>

        @if (disputed(); as day) {
          <form class="card" (ngSubmit)="submitDispute()" data-testid="e2e-dispute-form">
            <h2>Contester le gain du {{ day.businessDate }}</h2>
            <div class="grid">
              <label>Motif <input type="text" maxlength="600" [(ngModel)]="disputeReason" name="disputeReason" required /></label>
              <label>Montant attendu (FCFA, facultatif) <input type="number" min="0" [(ngModel)]="disputeExpected" name="disputeExpected" /></label>
            </div>
            <button type="submit" class="btn-ely-primary" [disabled]="submittingDispute() || !disputeReason.trim()">Envoyer la contestation</button>
            <button type="button" class="btn-ely-ghost" (click)="disputed.set(null)">Annuler</button>
          </form>
        }

        @if (disputes().length > 0) {
          <div class="card">
            <h2>Mes contestations</h2>
            <table class="ely-table">
              <thead>
                <tr><th>Journée</th><th>Motif</th><th>Attendu</th><th>Statut</th><th>Réponse</th></tr>
              </thead>
              <tbody>
                @for (d of disputes(); track d.id) {
                  <tr>
                    <td>{{ d.businessDate }}</td>
                    <td>{{ d.reason }}</td>
                    <td>{{ d.expectedAmount | number: '1.0-0' }}</td>
                    <td>{{ statusLabels[d.status] }}</td>
                    <td>
                      {{ d.resolutionNote }}
                      @if (d.adjustmentAmount) {
                        <strong>Ajustement : {{ d.adjustmentAmount | number: '1.0-0' }} FCFA</strong>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }

        <form class="card" (ngSubmit)="requestAdvance()">
          <h2>Demander une avance sur salaire</h2>
          <div class="grid">
            <label>Montant (FCFA) <input type="number" min="1000" [(ngModel)]="advanceAmount" name="advanceAmount" required /></label>
            <label>Motif <input type="text" [(ngModel)]="advanceReason" name="advanceReason" required /></label>
          </div>
          <button type="submit" class="btn-ely-primary">Soumettre la demande</button>
        </form>

        <div class="card">
          <h2>Mes bulletins de paie</h2>
          @if ((data()?.payslips?.length ?? 0) === 0) {
            <p class="muted">Aucun bulletin disponible pour le moment.</p>
          } @else {
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Mois</th>
                  <th>Brut</th>
                  <th>Retenues</th>
                  <th>Net</th>
                  <th>Code authenticité</th>
                  <th>Statut</th>
                </tr>
              </thead>
              <tbody>
                @for (p of data()?.payslips ?? []; track p.id) {
                  <tr>
                    <td>{{ p.payrollMonth }}</td>
                    <td>{{ p.grossTotal | number: '1.0-0' }}</td>
                    <td>{{ p.deductionsTotal | number: '1.0-0' }}</td>
                    <td><strong>{{ p.netPayable | number: '1.0-0' }}</strong></td>
                    <td><code>{{ p.authenticityCode }}</code></td>
                    <td>{{ p.paymentStatus | statusFr }}</td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </div>
      } @else {
        <p class="muted">Aucune donnée de rémunération disponible pour votre compte.</p>
      }
    </section>
  `,
  styles: [`
    .self-page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; color: var(--ely-text-primary); }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; font-size: 1.5rem; }
    .page-header p, .muted { margin: 0; color: var(--ely-text-muted); }
    .kpi-strip { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 1rem; }
    .kpi-card, .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-md, 0.75rem); padding: 1rem 1.25rem; }
    .kpi-label { display: block; font-size: 0.8rem; color: var(--ely-text-muted); }
    .kpi-value { font-size: 1.4rem; color: var(--ely-primary); }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 0.75rem; margin: 0.75rem 0; }
    .grid label { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; }
    .grid input, .page-header input { padding: 0.45rem 0.7rem; border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); background: var(--ely-surface-page); color: var(--ely-text-primary); }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-ghost { background: transparent; color: var(--ely-primary); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.35rem 0.7rem; cursor: pointer; margin-left: 0.25rem; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.5rem 0.9rem; cursor: pointer; font-weight: 600; }
  `],
})
export class MyRemunerationComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly data = signal<MyRemunerationView | null>(null);
  month = new Date().toISOString().slice(0, 7);
  advanceAmount = 25000;
  advanceReason = '';

  readonly statusLabels = { OPEN: 'En attente', APPROVED: 'Acceptée', REJECTED: 'Rejetée' };
  readonly disputes = signal<PayrollDispute[]>([]);
  readonly disputed = signal<PayrollDailyEarning | null>(null);
  readonly submittingDispute = signal(false);
  disputeReason = '';
  disputeExpected: number | null = null;

  ngOnInit(): void {
    this.load();
    this.loadDisputes();
  }

  loadDisputes(): void {
    this.api.listMyDisputes().subscribe({
      next: (list) => this.disputes.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible de charger vos contestations.'),
    });
  }

  openDisputeFor(day: PayrollDailyEarning): PayrollDispute | undefined {
    return this.disputes().find((d) => d.dailyEarningId === day.id && d.status === 'OPEN');
  }

  startDispute(day: PayrollDailyEarning): void {
    this.disputeReason = '';
    this.disputeExpected = null;
    this.disputed.set(day);
  }

  submitDispute(): void {
    const day = this.disputed();
    if (!day || !this.disputeReason.trim() || this.submittingDispute()) {
      return;
    }
    this.submittingDispute.set(true);
    this.api.openMyDispute(day.id, this.disputeReason.trim(), this.disputeExpected).subscribe({
      next: () => {
        this.submittingDispute.set(false);
        this.disputed.set(null);
        this.alert.showSuccess('Contestation envoyée au gestionnaire.');
        this.loadDisputes();
      },
      error: (err) => {
        this.submittingDispute.set(false);
        this.alert.showError(err?.error?.message || 'Contestation refusée.');
      },
    });
  }

  load(): void {
    this.api.getMyRemuneration(this.month).subscribe({
      next: (res) => this.data.set(res),
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible de charger votre rémunération.'),
    });
  }

  requestAdvance(): void {
    this.api.requestMyAdvance(this.month, Number(this.advanceAmount), this.advanceReason).subscribe({
      next: () => {
        this.alert.showSuccess('Demande d\'avance soumise.');
        this.advanceReason = '';
        this.load();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Demande d\'avance refusée.'),
    });
  }
}
