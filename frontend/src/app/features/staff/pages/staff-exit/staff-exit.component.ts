import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { StaffContract } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-staff-exit',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule, RouterLink],
  template: `
    <section class="page">
      <nav class="breadcrumb">
        <a routerLink="/equipe/contracts">Contrats</a><span>/</span><strong>Sortie</strong>
      </nav>
      <header>
        <h1>Solde de tout compte</h1>
        <p>La validation exécute la checklist : contrat, accès, stock, écarts, avoir, prêts et dettes.</p>
      </header>
      @if (contract()) {
        <form class="card" (ngSubmit)="createDraft()">
          <p>Contrat {{ contract()?.contractNumber }} · collaborateur {{ contract()?.staffMemberId }}</p>
          <label>Date de sortie <input type="date" [(ngModel)]="exitDate" name="exitDate" required /></label>
          <label>Motif <input [(ngModel)]="exitReason" name="exitReason" required /></label>
          <label>Salaire proratisé <input type="number" [(ngModel)]="proratedSalary" name="proratedSalary" /></label>
          <label>Commissions non payées <input type="number" [(ngModel)]="unpaidCommissions" name="unpaidCommissions" /></label>
          <label>Indemnité <input type="number" [(ngModel)]="exitIndemnity" name="exitIndemnity" /></label>
          <button type="submit" class="btn-ely-primary">Créer le brouillon</button>
        </form>
      }
      @if (settlement()) {
        <div class="card">
          <p>Solde #{{ settlement()?.id }} · {{ settlement()?.status | statusFr }} · net {{ settlement()?.netExitAmount | number: '1.0-0' }} FCFA</p>
          <button type="button" class="btn-ely-primary" (click)="validate()" [disabled]="settlement()?.status !== 'DRAFT'">
            Valider et exécuter la checklist
          </button>
          <button type="button" class="btn-ely-ghost" (click)="downloadPdf()">PDF</button>
        </div>
      }
    </section>
  `,
  styles: [`
    .page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; }
    .breadcrumb { display: flex; gap: 0.5rem; }
    .card { display: flex; flex-direction: column; gap: 0.75rem; background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; max-width: 36rem; }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.45rem 0.8rem; cursor: pointer; width: fit-content; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { background: transparent; border: 1px solid var(--ely-border-subtle); }
  `],
})
export class StaffExitComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);
  readonly contract = signal<StaffContract | null>(null);
  readonly settlement = signal<{ id: number; status: string; netExitAmount: number } | null>(null);
  exitDate = '';
  exitReason = '';
  proratedSalary = 0;
  unpaidCommissions = 0;
  exitIndemnity = 0;

  ngOnInit(): void {
    const contractId = Number(this.route.snapshot.paramMap.get('contractId'));
    this.api.getContract(contractId).subscribe({
      next: (contract) => this.contract.set(contract),
      error: (err) => this.alert.showError(err?.error?.message || 'Contrat introuvable.'),
    });
  }

  createDraft(): void {
    const contract = this.contract();
    if (!contract) return;
    this.api.createExitSettlement({
      staffMemberId: contract.staffMemberId,
      exitDate: this.exitDate,
      exitReason: this.exitReason,
      proratedSalary: this.proratedSalary,
      unpaidCommissions: this.unpaidCommissions,
      exitIndemnity: this.exitIndemnity,
    }).subscribe({
      next: (created) => {
        this.settlement.set(created);
        this.alert.showSuccess('Brouillon de sortie créé.');
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Création impossible.'),
    });
  }

  validate(): void {
    const current = this.settlement();
    if (!current) return;
    this.api.validateExitSettlement(current.id).subscribe({
      next: (validated) => {
        this.settlement.set(validated);
        this.alert.showSuccess('Sortie validée. La checklist a été exécutée.');
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Validation refusée.'),
    });
  }

  downloadPdf(): void {
    const current = this.settlement();
    if (!current) return;
    this.api.exitPdf(current.id).subscribe({
      next: (blob) => this.openBlob(blob, `solde-sortie-${current.id}.pdf`),
      error: (err) => this.alert.showError(err?.error?.message || 'PDF indisponible.'),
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
}
