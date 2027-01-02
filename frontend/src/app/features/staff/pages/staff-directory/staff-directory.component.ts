import { ActivatedRoute } from '@angular/router';
import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AlertService } from '@shared/service/alert.service';
import {
  StaffContract,
  StaffMember,
  StaffReferences,
  StaffRemunerationMode,
  StaffStatus,
} from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-staff-directory',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule],
  template: `
    <section class="staff-page">
      <nav class="staff-breadcrumb" aria-label="Fil d'Ariane">
        <span>Organisation &amp; Équipe</span>
        <span aria-hidden="true">/</span>
        <strong>Annuaire Personnel &amp; Contrats</strong>
      </nav>

      <header class="staff-header">
        <div>
          <h1>Personnel &amp; Contrats</h1>
          <p>Fiches collaborateurs, suspension immédiate et gestion du cycle de vie des contrats.</p>
        </div>
        <button type="button" class="btn-ely-primary" (click)="showCreateForm.set(!showCreateForm())">
          {{ showCreateForm() ? 'Fermer le formulaire' : 'Nouveau collaborateur' }}
        </button>
      </header>

      <div class="kpi-strip">
        <article class="kpi-card">
          <span class="kpi-label">Effectif affiché</span>
          <strong class="kpi-value">{{ members().length }}</strong>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">Actifs</span>
          <strong class="kpi-value">{{ activeCount() }}</strong>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">Suspendus</span>
          <strong class="kpi-value">{{ suspendedCount() }}</strong>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">Contrats suivis</span>
          <strong class="kpi-value">{{ contracts().length }}</strong>
        </article>
      </div>

      @if (showCreateForm()) {
        <form class="form-card" (ngSubmit)="submitStaff()">
          <h2>Créer une fiche collaborateur</h2>
          <div class="form-grid">
            <label>
              Prénom *
              <input type="text" [(ngModel)]="formFirstName" name="firstName" required />
            </label>
            <label>
              Nom *
              <input type="text" [(ngModel)]="formLastName" name="lastName" required />
            </label>
            <label>
              Téléphone
              <input type="text" [(ngModel)]="formPhone" name="phoneNumber" />
            </label>
            <label>
              Poste métier *
              <select [(ngModel)]="formJobRole" name="jobRoleCode">
                @for (r of references()?.jobRoles ?? []; track r.code) {
                  <option [value]="r.code">{{ r.label }}</option>
                }
              </select>
            </label>
          </div>
          <div class="form-actions">
            <button type="submit" class="btn-ely-primary" [disabled]="saving()">
              {{ saving() ? 'Enregistrement...' : 'Enregistrer la fiche' }}
            </button>
          </div>
        </form>
      }

      <div class="toolbar-card">
        <input
          type="search"
          placeholder="Rechercher par nom, matricule ou téléphone..."
          [(ngModel)]="searchTerm"
          (ngModelChange)="loadAll()"
        />
        <select [(ngModel)]="statusFilter" (ngModelChange)="loadAll()">
          <option value="">Tous les statuts</option>
          <option value="ACTIVE">Actif</option>
          <option value="SUSPENDED">Suspendu</option>
          <option value="ON_LEAVE">En congé</option>
          <option value="EXITED">Sorti</option>
        </select>
      </div>

      <div class="table-card">
        @if (loading()) {
          <p class="empty-state">Chargement de l'annuaire du personnel...</p>
        } @else if (members().length === 0) {
          <p class="empty-state">Aucun collaborateur ne correspond aux filtres.</p>
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Matricule</th>
                <th>Collaborateur</th>
                <th>Poste</th>
                <th>Téléphone</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (m of members(); track m.id) {
                <tr>
                  <td><code>{{ m.matricule }}</code></td>
                  <td><strong>{{ m.fullName }}</strong></td>
                  <td>{{ m.jobRoleCode }}</td>
                  <td>{{ m.phoneNumber || '—' }}</td>
                  <td>
                    <span class="status-pill" [attr.data-status]="m.status">{{ m.status | statusFr }}</span>
                  </td>
                  <td class="actions-cell">
                    <button type="button" class="btn-ely-ghost" (click)="openContractDraft(m)">
                      Contrat
                    </button>
                    @if (m.status === 'ACTIVE') {
                      <button type="button" class="btn-ely-danger" (click)="suspend(m)">
                        Suspendre
                      </button>
                    } @else if (m.status === 'SUSPENDED') {
                      <button type="button" class="btn-ely-ghost" (click)="reactivate(m)">
                        Réactiver
                      </button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>

      @if (contractTarget()) {
        <form class="form-card" (ngSubmit)="submitContract()">
          <h2>Nouveau contrat — {{ contractTarget()?.fullName }}</h2>
          <div class="form-grid">
            <label>
              Type de contrat
              <select [(ngModel)]="contractTypeCode" name="contractTypeCode">
                @for (t of references()?.contractTypes ?? []; track t.code) {
                  <option [value]="t.code">{{ t.label }}</option>
                }
              </select>
            </label>
            <label>
              Mode de rémunération
              <select [(ngModel)]="remunerationMode" name="remunerationMode">
                <option value="FIXED_PLUS_VARIABLE">Fixe + Variable</option>
                <option value="FIXED_ONLY">Fixe uniquement</option>
                <option value="VARIABLE_ONLY">Variable uniquement</option>
                <option value="STIPEND">Indemnité / Stage</option>
              </select>
            </label>
            <label>
              Salaire de base (FCFA)
              <input type="number" min="0" [(ngModel)]="contractBaseSalary" name="baseSalary" required />
            </label>
            <label>
              Date de début
              <input type="date" [(ngModel)]="contractStartDate" name="startDate" required />
            </label>
          </div>
          <div class="form-actions">
            <button type="button" class="btn-ely-ghost" (click)="contractTarget.set(null)">Annuler</button>
            <button type="submit" class="btn-ely-primary" [disabled]="saving()">Créer brouillon</button>
          </div>
        </form>
      }

      @if (contracts().length > 0) {
        <div class="table-card">
          <h2>Contrats enregistrés</h2>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Numéro</th>
                <th>Type</th>
                <th>Poste</th>
                <th>Base (FCFA)</th>
                <th>Début</th>
                <th>Statut</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              @for (c of contracts(); track c.id) {
                <tr>
                  <td><code>{{ c.contractNumber }}</code></td>
                  <td>{{ c.contractTypeCode }}</td>
                  <td>{{ c.jobRoleCode }}</td>
                  <td>{{ c.baseSalary | number: '1.0-0' }}</td>
                  <td>{{ c.startDate }}</td>
                  <td><span class="status-pill" [attr.data-status]="c.status">{{ c.status | statusFr }}</span></td>
                  <td>
                    @if (c.status === 'DRAFT' || c.status === 'PENDING_VALIDATION') {
                      <button type="button" class="btn-ely-primary" (click)="validateContract(c)">
                        Valider &amp; Activer
                      </button>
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
    .staff-page {
      display: flex;
      flex-direction: column;
      gap: var(--ely-space-4, 1rem);
      padding: var(--ely-space-5, 1.25rem);
      color: var(--ely-text-primary);
    }
    .staff-breadcrumb {
      display: flex;
      gap: 0.5rem;
      font-size: 0.85rem;
      color: var(--ely-text-muted);
    }
    .staff-header {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;
      flex-wrap: wrap;
    }
    .staff-header h1 {
      margin: 0 0 0.25rem;
      font-size: 1.5rem;
      color: var(--ely-text-primary);
    }
    .staff-header p {
      margin: 0;
      color: var(--ely-text-muted);
    }
    .kpi-strip {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
      gap: 1rem;
    }
    .kpi-card, .toolbar-card, .table-card, .form-card {
      background: var(--ely-surface-card);
      border: 1px solid var(--ely-border-subtle);
      border-radius: var(--ely-radius-md, 0.75rem);
      padding: 1rem 1.25rem;
    }
    .kpi-label {
      display: block;
      font-size: 0.8rem;
      color: var(--ely-text-muted);
    }
    .kpi-value {
      font-size: 1.5rem;
      color: var(--ely-primary);
    }
    .toolbar-card {
      display: flex;
      gap: 0.75rem;
      flex-wrap: wrap;
    }
    .toolbar-card input, .toolbar-card select, .form-grid input, .form-grid select {
      padding: 0.5rem 0.75rem;
      border: 1px solid var(--ely-border-subtle);
      border-radius: var(--ely-radius-sm, 0.5rem);
      background: var(--ely-surface-page);
      color: var(--ely-text-primary);
    }
    .form-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
      gap: 0.75rem;
      margin: 0.75rem 0;
    }
    .form-grid label {
      display: flex;
      flex-direction: column;
      gap: 0.25rem;
      font-size: 0.85rem;
      color: var(--ely-text-secondary);
    }
    .form-actions {
      display: flex;
      justify-content: flex-end;
      gap: 0.5rem;
    }
    .ely-table {
      width: 100%;
      border-collapse: collapse;
    }
    .ely-table th, .ely-table td {
      text-align: left;
      padding: 0.65rem 0.75rem;
      border-bottom: 1px solid var(--ely-border-subtle);
    }
    .ely-table th {
      font-size: 0.8rem;
      color: var(--ely-text-muted);
      text-transform: uppercase;
    }
    .actions-cell {
      display: flex;
      gap: 0.5rem;
    }
    .btn-ely-primary {
      background: var(--ely-primary);
      color: var(--ely-text-on-primary);
      border: none;
      border-radius: var(--ely-radius-sm, 0.5rem);
      padding: 0.5rem 0.9rem;
      cursor: pointer;
      font-weight: 600;
    }
    .btn-ely-ghost {
      background: transparent;
      color: var(--ely-primary);
      border: 1px solid var(--ely-border-subtle);
      border-radius: var(--ely-radius-sm, 0.5rem);
      padding: 0.4rem 0.75rem;
      cursor: pointer;
    }
    .btn-ely-danger {
      background: var(--ely-danger);
      color: var(--ely-text-on-primary);
      border: none;
      border-radius: var(--ely-radius-sm, 0.5rem);
      padding: 0.4rem 0.75rem;
      cursor: pointer;
    }
    .status-pill {
      display: inline-block;
      padding: 0.2rem 0.55rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 600;
      background: var(--ely-surface-subtle);
      color: var(--ely-text-primary);
    }
    .empty-state {
      text-align: center;
      color: var(--ely-text-muted);
      padding: 1.5rem 0;
      margin: 0;
    }
  `],
})
export class StaffDirectoryComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly showCreateForm = signal(false);
  readonly references = signal<StaffReferences | null>(null);
  readonly members = signal<StaffMember[]>([]);
  readonly contracts = signal<StaffContract[]>([]);
  readonly contractTarget = signal<StaffMember | null>(null);

  private readonly route = inject(ActivatedRoute, { optional: true });

  searchTerm = '';
  statusFilter: StaffStatus | '' = '';

  formFirstName = '';
  formLastName = '';
  formPhone = '';
  formJobRole = 'COMMERCIAL';

  contractTypeCode = 'CDI';
  remunerationMode: StaffRemunerationMode = 'FIXED_PLUS_VARIABLE';
  contractBaseSalary = 100000;
  contractStartDate = new Date().toISOString().slice(0, 10);

  ngOnInit(): void {
    this.searchTerm = this.route?.snapshot.queryParamMap.get('search') ?? '';
    this.api.getReferences().subscribe({
      next: (refs) => this.references.set(refs),
      error: () => {},
    });
    this.loadAll();
  }

  activeCount(): number {
    return this.members().filter((m) => m.status === 'ACTIVE').length;
  }

  suspendedCount(): number {
    return this.members().filter((m) => m.status === 'SUSPENDED').length;
  }

  loadAll(): void {
    this.loading.set(true);
    this.api
      .listStaff({
        status: this.statusFilter || undefined,
        search: this.searchTerm || undefined,
      })
      .subscribe({
        next: (list) => {
          this.members.set(list);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alert.showError(err?.error?.message || 'Impossible de charger l\'annuaire personnel.');
        },
      });
    this.api.listContracts().subscribe({
      next: (list) => this.contracts.set(list),
      error: () => {},
    });
  }

  submitStaff(): void {
    if (!this.formFirstName.trim() || !this.formLastName.trim()) {
      this.alert.showError('Le prénom et le nom sont obligatoires.');
      return;
    }
    this.saving.set(true);
    this.api
      .createStaff({
        firstName: this.formFirstName.trim(),
        lastName: this.formLastName.trim(),
        phoneNumber: this.formPhone.trim() || undefined,
        jobRoleCode: this.formJobRole,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.showCreateForm.set(false);
          this.formFirstName = '';
          this.formLastName = '';
          this.formPhone = '';
          this.alert.showSuccess('Fiche collaborateur créée.');
          this.loadAll();
        },
        error: (err) => {
          this.saving.set(false);
          this.alert.showError(err?.error?.message || 'Erreur lors de la création de la fiche.');
        },
      });
  }

  openContractDraft(member: StaffMember): void {
    this.contractTarget.set(member);
  }

  submitContract(): void {
    const target = this.contractTarget();
    if (!target) return;
    this.saving.set(true);
    this.api
      .createContract(target.id, {
        contractTypeCode: this.contractTypeCode,
        jobRoleCode: target.jobRoleCode,
        remunerationMode: this.remunerationMode,
        baseSalary: Number(this.contractBaseSalary) || 0,
        startDate: this.contractStartDate,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.contractTarget.set(null);
          this.alert.showSuccess('Brouillon de contrat créé.');
          this.loadAll();
        },
        error: (err) => {
          this.saving.set(false);
          this.alert.showError(err?.error?.message || 'Erreur lors de la création du contrat.');
        },
      });
  }

  validateContract(c: StaffContract): void {
    this.api.validateContract(c.id).subscribe({
      next: () => {
        this.alert.showSuccess(`Contrat ${c.contractNumber} activé.`);
        this.loadAll();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Validation impossible.'),
    });
  }

  suspend(m: StaffMember): void {
    this.api.suspendStaff(m.id, 'Suspension administrative').subscribe({
      next: () => {
        this.alert.showSuccess(`${m.fullName} suspendu (accès révoqué).`);
        this.loadAll();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Suspension impossible.'),
    });
  }

  reactivate(m: StaffMember): void {
    this.api.reactivateStaff(m.id, 'Réactivation').subscribe({
      next: () => {
        this.alert.showSuccess(`${m.fullName} réactivé.`);
        this.loadAll();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Réactivation impossible.'),
    });
  }
}
