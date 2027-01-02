import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import { PayrollRoleScale, SimulationResult } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { RateOverridesComponent } from './rate-overrides.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-payroll-scales',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule, RateOverridesComponent],
  template: `
    <section class="scales-page">
      <nav class="breadcrumb">
        <span>Organisation &amp; Équipe</span>
        <span>/</span>
        <strong>Barèmes de commissions &amp; Simulateur</strong>
      </nav>

      <header class="page-header">
        <div>
          <h1>Barèmes de commissions</h1>
          <p>Paramétrage versionné par poste métier et simulation de rémunération variable.</p>
        </div>
        <button type="button" class="btn-ely-primary" (click)="showForm.set(!showForm())">
          {{ showForm() ? 'Fermer' : 'Nouveau barème' }}
        </button>
      </header>

      @if (showForm()) {
        <form class="card" (ngSubmit)="createScale()">
          <h2>Créer un barème brouillon</h2>
          <div class="grid">
            <label>Code * <input [(ngModel)]="code" name="code" required placeholder="COM-2026-V1" /></label>
            <label>Libellé * <input [(ngModel)]="name" name="name" required placeholder="Barème Commercial 2026" /></label>
            <label>Poste <input [(ngModel)]="jobRoleCode" name="jobRoleCode" required /></label>
            <label>Date d'effet <input type="date" [(ngModel)]="effectiveFrom" name="effectiveFrom" required /></label>
            <label>Taux Vente à crédit validée (%) <input type="number" step="0.1" [(ngModel)]="salesRate" name="salesRate" /></label>
            <label>Taux Recouvrement (%) <input type="number" step="0.1" [(ngModel)]="recoveryRate" name="recoveryRate" /></label>
            <label>Taux recouvrement de crédit échu par le chef (%) <input type="number" step="0.1" [(ngModel)]="lateRate" name="lateRate" /></label>
            <label>Taux Tontine (%) <input type="number" step="0.1" [(ngModel)]="tontineRate" name="tontineRate" /></label>
            <label>Taux tontine payée en ligne (%) <input type="number" step="0.05" [(ngModel)]="onlineRate" name="onlineRate" /></label>
            <label>Part du commercial sur l'encaissement du chef (%) <input type="number" step="0.05" [(ngModel)]="sharedRate" name="sharedRate" /></label>
            <label>Montant par carnet vendu (FCFA) <input type="number" step="1" [(ngModel)]="bookletAmount" name="bookletAmount" /></label>
            <label>Jours tolérés après l'échéance <input type="number" min="0" step="1" [(ngModel)]="lateGraceDays" name="lateGraceDays" /></label>
          </div>
          <div class="actions">
            <button type="submit" class="btn-ely-primary">Créer le barème</button>
          </div>
        </form>
      }

      <div class="card">
        <h2>Barèmes configurés</h2>
        @if (scales().length === 0) {
          <p class="muted">Aucun barème configuré pour le moment.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Libellé</th>
                <th>Poste</th>
                <th>Effet</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (s of scales(); track s.id) {
                <tr>
                  <td><code>{{ s.code }}</code></td>
                  <td><strong>{{ s.name }}</strong></td>
                  <td>{{ s.jobRoleCode }}</td>
                  <td>{{ s.effectiveFrom }}</td>
                  <td><span class="pill">{{ s.status | statusFr }}</span></td>
                  <td class="actions-cell">
                    @if (s.status === 'DRAFT') {
                      <button type="button" class="btn-ely-primary" (click)="activate(s)">Activer</button>
                    }
                    <button type="button" class="btn-ely-ghost" (click)="runSimulation(s)">Simuler</button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      <div class="card">
        <h2>Simulateur rapide</h2>
        <div class="grid">
          <label>Vente à crédit validée (FCFA) <input type="number" [(ngModel)]="simSales" name="simSales" /></label>
          <label>Recouvrement crédit (FCFA) <input type="number" [(ngModel)]="simRecovery" name="simRecovery" /></label>
          <label>Collecte tontine (FCFA) <input type="number" [(ngModel)]="simTontine" name="simTontine" /></label>
        </div>
        @if (simulation()) {
          <div class="sim-result">
            <strong>{{ simulation()?.scaleName }}</strong> — Total estimé :
            <strong>{{ simulation()?.totalEarned | number: '1.0-0' }} FCFA</strong>
          </div>
        }
      </div>

      <app-rate-overrides />
    </section>
  `,
  styles: [`
    .scales-page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; color: var(--ely-text-primary); }
    .breadcrumb { display: flex; gap: 0.5rem; font-size: 0.85rem; color: var(--ely-text-muted); }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; font-size: 1.5rem; }
    .page-header p, .muted { margin: 0; color: var(--ely-text-muted); }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-md, 0.75rem); padding: 1rem 1.25rem; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 0.75rem; margin: 0.75rem 0; }
    .grid label { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; color: var(--ely-text-secondary); }
    .grid input { padding: 0.5rem 0.75rem; border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); background: var(--ely-surface-page); color: var(--ely-text-primary); }
    .actions, .actions-cell { display: flex; gap: 0.5rem; justify-content: flex-end; }
    .actions-cell { justify-content: flex-start; }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.5rem 0.9rem; cursor: pointer; font-weight: 600; }
    .btn-ely-ghost { background: transparent; color: var(--ely-primary); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-sm, 0.5rem); padding: 0.4rem 0.75rem; cursor: pointer; }
    .pill { padding: 0.2rem 0.55rem; border-radius: 999px; font-size: 0.75rem; background: var(--ely-surface-subtle); }
    .sim-result { margin-top: 0.75rem; padding: 0.75rem; border-radius: var(--ely-radius-sm, 0.5rem); background: var(--ely-surface-subtle); }
  `],
})
export class PayrollScalesComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly scales = signal<PayrollRoleScale[]>([]);
  readonly showForm = signal(false);
  readonly simulation = signal<SimulationResult | null>(null);

  code = '';
  name = '';
  jobRoleCode = 'COMMERCIAL';
  effectiveFrom = new Date().toISOString().slice(0, 10);
  salesRate = 0;
  recoveryRate = 2.5;
  tontineRate = 1.5;
  lateRate = 0;
  onlineRate = 0;
  sharedRate = 0;
  bookletAmount = 0;
  lateGraceDays: number | null = null;

  simSales = 0;
  simRecovery = 500000;
  simTontine = 300000;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.listScales().subscribe({
      next: (list) => this.scales.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Erreur chargement barèmes.'),
    });
  }

  createScale(): void {
    this.api
      .createScale({
        code: this.code.trim(),
        name: this.name.trim(),
        jobRoleCode: this.jobRoleCode.trim(),
        effectiveFrom: this.effectiveFrom,
        lateGraceDays: this.lateGraceDays,
        rules: [
          ...(Number(this.lateRate) > 0
            ? [{ activityType: 'RM_LATE_RECOVERY' as const, calcMode: 'PERCENTAGE' as const, ratePercent: Number(this.lateRate), flatAmount: 0, minThreshold: 0 }]
            : []),
          ...(Number(this.salesRate) > 0
            ? [{ activityType: 'CREDIT_SALE' as const, calcMode: 'PERCENTAGE' as const, ratePercent: Number(this.salesRate), flatAmount: 0, minThreshold: 0 }]
            : []),
          { activityType: 'CREDIT_RECOVERY', calcMode: 'PERCENTAGE', ratePercent: Number(this.recoveryRate), flatAmount: 0, minThreshold: 0 },
          { activityType: 'TONTINE_COLLECTION', calcMode: 'PERCENTAGE', ratePercent: Number(this.tontineRate), flatAmount: 0, minThreshold: 0 },
          ...(Number(this.onlineRate) > 0
            ? [{ activityType: 'TONTINE_ONLINE' as const, calcMode: 'PERCENTAGE' as const, ratePercent: Number(this.onlineRate), flatAmount: 0, minThreshold: 0 }]
            : []),
          ...(Number(this.sharedRate) > 0
            ? [{ activityType: 'RM_SHARED_RECOVERY' as const, calcMode: 'PERCENTAGE' as const, ratePercent: Number(this.sharedRate), flatAmount: 0, minThreshold: 0 }]
            : []),
          ...(Number(this.bookletAmount) > 0
            ? [{ activityType: 'MEMBERSHIP_FEE' as const, calcMode: 'FLAT_PER_OP' as const, ratePercent: 0, flatAmount: Number(this.bookletAmount), minThreshold: 0 }]
            : []),
        ],
      })
      .subscribe({
        next: () => {
          this.showForm.set(false);
          this.alert.showSuccess('Barème créé en brouillon.');
          this.load();
        },
        error: (err) => this.alert.showError(err?.error?.message || 'Création barème impossible.'),
      });
  }

  activate(scale: PayrollRoleScale): void {
    this.api.activateScale(scale.id).subscribe({
      next: () => {
        this.alert.showSuccess(`Barème ${scale.code} activé.`);
        this.load();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Activation impossible.'),
    });
  }

  runSimulation(scale: PayrollRoleScale): void {
    this.api
      .simulateScale({
        scaleId: scale.id,
        volumes: {
          CREDIT_SALE: Number(this.simSales) || 0,
          CREDIT_RECOVERY: Number(this.simRecovery) || 0,
          TONTINE_COLLECTION: Number(this.simTontine) || 0,
        },
      })
      .subscribe({
        next: (res) => this.simulation.set(res),
        error: (err) => this.alert.showError(err?.error?.message || 'Simulation impossible.'),
      });
  }
}
