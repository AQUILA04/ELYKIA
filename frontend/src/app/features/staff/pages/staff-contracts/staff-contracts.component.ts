import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { StaffContract, StaffJobRoleRef } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { ContractAmendmentsComponent } from './contract-amendments.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-staff-contracts',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, RouterLink, ContractAmendmentsComponent],
  template: `
    <section class="staff-page">
      <nav class="breadcrumb"><span>Organisation &amp; Équipe</span><span>/</span><strong>Contrats</strong></nav>
      <header class="page-header">
        <div>
          <h1>Contrats</h1>
          <p>Cycle de vie des contrats, validation et sortie du collaborateur.</p>
        </div>
        <label class="btn-ely-ghost">
          Importer un fichier Excel
          <input type="file" accept=".xlsx,.xls" (change)="onImport($event)" hidden />
        </label>
      </header>
      @if (importErrors().length > 0) {
        <div class="card">
          <h2>Lignes refusées</h2>
          <ul>
            @for (err of importErrors(); track err.line) {
              <li>Ligne {{ err.line }} : {{ err.message }}</li>
            }
          </ul>
        </div>
      }
      <div class="card">
        @if (contracts().length === 0) {
          <p class="muted">Aucun contrat enregistré.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Numéro</th><th>Collaborateur</th><th>Type</th><th>Poste</th>
                <th>Base (FCFA)</th><th>Début</th><th>Statut</th><th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (c of contracts(); track c.id) {
                <tr>
                  <td><code>{{ c.contractNumber }}</code></td>
                  <td>{{ c.staffMemberId }}</td>
                  <td>{{ c.contractTypeCode }}</td>
                  <td>{{ c.jobRoleCode }}</td>
                  <td>{{ c.baseSalary | number: '1.0-0' }}</td>
                  <td>{{ c.startDate }}</td>
                  <td>{{ c.status | statusFr }}</td>
                  <td class="actions">
                    @if (c.status === 'DRAFT' || c.status === 'PENDING_VALIDATION') {
                      <button type="button" class="btn-ely-primary" (click)="validate(c)">Valider</button>
                    }
                    @if (c.status !== 'DRAFT' && c.status !== 'PENDING_VALIDATION') {
                      <button type="button" class="btn-ely-ghost" [attr.data-testid]="'e2e-amendments-' + c.id" (click)="selected.set(c)">Avenants</button>
                    }
                    @if (c.status === 'ACTIVE' || c.status === 'EXPIRING_SOON' || c.status === 'SUSPENDED' || c.status === 'EXPIRED_NO_DECISION') {
                      <a class="btn-ely-ghost" [routerLink]="['/equipe/exit', c.id]">Sortie</a>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>
      @if (selected(); as contract) {
        <app-contract-amendments [contract]="contract" [jobRoles]="jobRoles()" (closed)="selected.set(null)" (changed)="reload()" />
      }
    </section>
  `,
  styles: [`
    .staff-page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; }
    .breadcrumb { display: flex; gap: 0.5rem; color: var(--ely-text-muted); font-size: 0.85rem; }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; }
    .muted { color: var(--ely-text-muted); }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: 0.75rem; padding: 1rem; overflow-x: auto; }
    .ely-table { width: 100%; border-collapse: collapse; }
    .ely-table th, .ely-table td { text-align: left; padding: 0.65rem 0.75rem; border-bottom: 1px solid var(--ely-border-subtle); }
    .actions { display: flex; gap: 0.5rem; }
    .btn-ely-primary, .btn-ely-ghost { border-radius: 0.5rem; padding: 0.4rem 0.75rem; cursor: pointer; }
    .btn-ely-primary { background: var(--ely-primary); color: var(--ely-text-on-primary); border: none; }
    .btn-ely-ghost { border: 1px solid var(--ely-border-subtle); color: var(--ely-primary); text-decoration: none; }
  `],
})
export class StaffContractsComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);
  readonly contracts = signal<StaffContract[]>([]);
  readonly importErrors = signal<Array<{ line: number; message: string }>>([]);

  readonly selected = signal<StaffContract | null>(null);
  readonly jobRoles = signal<StaffJobRoleRef[]>([]);

  ngOnInit(): void {
    this.reload();
    this.api.getReferences().subscribe({
      next: (refs) => this.jobRoles.set(refs.jobRoles ?? []),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des postes impossible.'),
    });
  }

  reload(): void {
    this.api.listContracts().subscribe({
      next: (list) => this.contracts.set(list),
      error: (err) => this.alert.showError(err?.error?.message || 'Chargement des contrats impossible.'),
    });
  }

  onImport(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.api.importContracts(file).subscribe({
      next: (result) => {
        this.importErrors.set(result.errors ?? []);
        this.alert.showSuccess(`${result.created?.length ?? 0} contrat(s) importé(s) en brouillon.`);
        this.reload();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Import des contrats refusé.'),
    });
  }

  validate(contract: StaffContract): void {
    this.api.validateContract(contract.id).subscribe({
      next: () => {
        this.alert.showSuccess(`Contrat ${contract.contractNumber} activé.`);
        this.reload();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Validation refusée.'),
    });
  }
}
