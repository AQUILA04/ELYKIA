import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  ClientIdCardTypeRule,
  ClientValidationRules,
  DEFAULT_CLIENT_VALIDATION_RULES,
} from '../service/client-validation.util';
import {
  ClientKpis,
  ClientRolloverRun,
  ClientService,
} from '../service/client.service';

@Component({
  selector: 'app-client-validation-settings',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    NgxPermissionsModule,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
  ],
  template: `
    <div class="cvs-page" data-testid="e2e-client-validation-settings">
      <ely-page-header
        surtitle="CLIENTS"
        title="Validation & Bascule annuelle"
        subtitle="Paramétrez les règles communes de validation client (Web, Mobile, Espace client) et pilotez le passage au nouveau cycle."
        icon="verified_user"
      >
        <div header-actions class="cvs-actions">
          <a class="cvs-btn" routerLink="/client/list">Retour aux clients</a>
          <button
            *ngxPermissionsOnly="['ROLE_CLIENT_VALIDATION_SETTINGS', 'ROLE_ADMIN']"
            type="button"
            class="cvs-btn cvs-btn--primary"
            [disabled]="saving()"
            (click)="saveRules()"
            data-testid="e2e-cvs-save-rules"
          >
            {{ saving() ? 'Enregistrement…' : 'Enregistrer les règles' }}
          </button>
        </div>
      </ely-page-header>

      @if (kpis(); as k) {
        <section class="cvs-kpis">
          <ely-kpi-card label="Clients actifs" [value]="'' + (k.activeClients ?? k.totalRegistered)" icon="check_circle" />
          <ely-kpi-card label="Clients dormants" [value]="'' + (k.dormantClients ?? 0)" icon="schedule" />
          <ely-kpi-card label="Clients archivés" [value]="'' + (k.archivedClients ?? 0)" icon="archive" />
          <ely-kpi-card label="Cycle actif" [value]="'' + rules().activeCycleYear" icon="event" />
        </section>
      }

      <section class="cvs-card">
        <h2 class="cvs-section-title">Critères de validation communs (RG-01 à RG-05)</h2>
        <div class="cvs-grid">
          <label class="cvs-field">
            <span>Âge minimum (ans)</span>
            <input class="cvs-input" type="number" min="14" max="30" [(ngModel)]="minAge" />
          </label>
          <label class="cvs-field">
            <span>Année de cycle active</span>
            <input class="cvs-input" type="number" min="2025" max="2040" [(ngModel)]="activeCycleYear" />
          </label>
          <label class="cvs-field">
            <span>Préfixes téléphoniques autorisés (séparés par virgules)</span>
            <input class="cvs-input cvs-mono" type="text" [(ngModel)]="allowedPrefixesText" />
          </label>
          <label class="cvs-field">
            <span>Numéros de téléphone génériques interdits</span>
            <input class="cvs-input cvs-mono" type="text" [(ngModel)]="forbiddenPhonesText" />
          </label>
          <label class="cvs-field">
            <span>Numéros de pièce génériques interdits</span>
            <input class="cvs-input cvs-mono" type="text" [(ngModel)]="forbiddenCardIdsText" />
          </label>
        </div>

        <div class="cvs-checks">
          <label class="cvs-check">
            <input type="checkbox" [(ngModel)]="idCardPhotoRequired" />
            <span>Photo de la pièce d'identité obligatoire à la création et au renouvellement</span>
          </label>
          <label class="cvs-check">
            <input type="checkbox" [(ngModel)]="contactPersonRequired" />
            <span>Personne à contacter obligatoire</span>
          </label>
          <label class="cvs-check">
            <input type="checkbox" [(ngModel)]="strictValidationEnabled" />
            <span>Validation stricte activée côté serveur</span>
          </label>
        </div>

        <div class="cvs-subhead">
          <h3>Types de pièces d'identité acceptés</h3>
          <button type="button" class="cvs-btn" (click)="addIdCardType()">Ajouter un type</button>
        </div>
        <div class="cvs-table-wrap">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Libellé</th>
                <th>Regex</th>
                <th>Min</th>
                <th>Max</th>
                <th>Actif</th>
              </tr>
            </thead>
            <tbody>
              @for (item of idCardTypes; track item.code + $index; let i = $index) {
                <tr>
                  <td><input class="cvs-input cvs-mono" [(ngModel)]="item.code" /></td>
                  <td><input class="cvs-input" [(ngModel)]="item.label" /></td>
                  <td><input class="cvs-input cvs-mono" [(ngModel)]="item.regexPattern" /></td>
                  <td><input class="cvs-input cvs-num-in" type="number" min="1" [(ngModel)]="item.minLength" /></td>
                  <td><input class="cvs-input cvs-num-in" type="number" min="1" [(ngModel)]="item.maxLength" /></td>
                  <td><input type="checkbox" [(ngModel)]="item.active" /></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </section>

      <section class="cvs-card" *ngxPermissionsOnly="['ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN']">
        <h2 class="cvs-section-title">Bascule vers le nouveau cycle &amp; Archivage manuel</h2>
        <p class="cvs-muted">
          La bascule passe à l'état <strong>DORMANT</strong> tous les clients actifs saisis avant la date de coupure (les inscriptions en attente et les clients déjà créés/renouvelés depuis la coupure sont préservés). L'opération est idempotente.
        </p>
        <div class="cvs-grid">
          <label class="cvs-field">
            <span>Année cible</span>
            <input class="cvs-input" type="number" min="2026" max="2040" [(ngModel)]="rolloverYear" />
          </label>
          <label class="cvs-field">
            <span>Date de coupure</span>
            <input class="cvs-input" type="date" [(ngModel)]="rolloverCutoffDate" />
          </label>
          <label class="cvs-field">
            <span>Note d'exécution</span>
            <input class="cvs-input" type="text" [(ngModel)]="rolloverNote" placeholder="Bascule cycle 2027" />
          </label>
        </div>
        <label class="cvs-check">
          <input type="checkbox" [(ngModel)]="excludePromoters" />
          <span>Exclure les profils commerciaux / promoteurs (recommandé)</span>
        </label>
        <div class="cvs-actions">
          <button
            type="button"
            class="cvs-btn cvs-btn--warn"
            [disabled]="rolloverRunning()"
            (click)="triggerRollover()"
            data-testid="e2e-cvs-run-rollover"
          >
            {{ rolloverRunning() ? 'Bascule en cours…' : 'Exécuter la bascule annuelle' }}
          </button>
          <button
            type="button"
            class="cvs-btn"
            [disabled]="archiving()"
            (click)="triggerArchiveDormants()"
            data-testid="e2e-cvs-archive-dormants"
          >
            {{ archiving() ? 'Archivage…' : 'Archiver les dormants sans opération en cours' }}
          </button>
        </div>
      </section>

      <ely-data-table title="Historique des bascules annuelles" [subtitle]="runs().length + ' exécution(s)'">
        <table class="ely-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Année</th>
              <th>Coupure</th>
              <th>Clients passés dormants</th>
              <th>Promoteurs exclus</th>
              <th>Exécuté par</th>
              <th>Note</th>
            </tr>
          </thead>
          <tbody>
            @for (run of runs(); track run.id) {
              <tr>
                <td>{{ run.executedAt | date:'dd/MM/yyyy HH:mm' }}</td>
                <td><strong>{{ run.targetYear }}</strong></td>
                <td>{{ run.cutoffDate }}</td>
                <td><strong>{{ run.affectedCount }}</strong></td>
                <td>{{ run.excludePromoters ? 'Oui' : 'Non' }}</td>
                <td>{{ run.executedBy }}</td>
                <td>{{ run.note || '—' }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="7" class="cvs-muted">Aucune bascule annuelle exécutée pour le moment.</td>
              </tr>
            }
          </tbody>
        </table>
      </ely-data-table>
    </div>
  `,
  styles: [`
    .cvs-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
    .cvs-kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 14px; }
    .cvs-card {
      border: 1px solid var(--ely-border);
      border-radius: var(--ely-radius-md);
      background: var(--ely-surface-card);
      padding: 18px;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .cvs-section-title { margin: 0; font-size: 16px; font-weight: 700; color: var(--ely-color-primary); }
    .cvs-subhead { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    .cvs-subhead h3 { margin: 0; font-size: 14px; font-weight: 700; color: var(--ely-text); }
    .cvs-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; }
    .cvs-field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
    .cvs-input {
      padding: 8px 10px;
      border: 1px solid var(--ely-border-strong);
      border-radius: var(--ely-radius-sm);
      background: var(--ely-surface-card);
      color: var(--ely-text);
      font-size: 13px;
    }
    .cvs-mono { font-family: var(--ely-font-mono); }
    .cvs-num-in { width: 76px; }
    .cvs-checks { display: flex; flex-direction: column; gap: 8px; }
    .cvs-check { display: inline-flex; align-items: center; gap: 8px; font-size: 13px; color: var(--ely-text); cursor: pointer; }
    .cvs-actions { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
    .cvs-btn {
      padding: 8px 14px;
      border-radius: var(--ely-radius-sm);
      border: 1px solid var(--ely-border-strong);
      background: var(--ely-surface-card);
      color: var(--ely-text);
      font-weight: 600;
      font-size: 13px;
      text-decoration: none;
      cursor: pointer;
    }
    .cvs-btn--primary {
      background: var(--ely-color-primary);
      border-color: var(--ely-color-primary);
      color: var(--ely-color-on-primary);
    }
    .cvs-btn--warn {
      background: var(--ely-status-warn-bg);
      border-color: var(--ely-status-warn);
      color: var(--ely-status-warn);
    }
    .cvs-btn:disabled { opacity: 0.55; cursor: not-allowed; }
    .cvs-muted { margin: 0; font-size: 13px; color: var(--ely-text-muted); }
    .cvs-table-wrap { overflow-x: auto; }
  `],
})
export class ClientValidationSettingsComponent implements OnInit {
  private readonly clientService = inject(ClientService);
  private readonly alerts = inject(AlertService);

  readonly rules = signal<ClientValidationRules>(DEFAULT_CLIENT_VALIDATION_RULES);
  readonly kpis = signal<ClientKpis | null>(null);
  readonly runs = signal<ClientRolloverRun[]>([]);
  readonly saving = signal(false);
  readonly rolloverRunning = signal(false);
  readonly archiving = signal(false);

  minAge = 18;
  activeCycleYear = 2027;
  idCardPhotoRequired = true;
  contactPersonRequired = false;
  strictValidationEnabled = true;
  allowedPrefixesText = DEFAULT_CLIENT_VALIDATION_RULES.allowedPhonePrefixes.join(', ');
  forbiddenPhonesText = DEFAULT_CLIENT_VALIDATION_RULES.forbiddenGenericPhones.join(', ');
  forbiddenCardIdsText = DEFAULT_CLIENT_VALIDATION_RULES.forbiddenGenericCardIds.join(', ');
  idCardTypes: ClientIdCardTypeRule[] = DEFAULT_CLIENT_VALIDATION_RULES.idCardTypes.map(t => ({ ...t }));

  rolloverYear = 2027;
  rolloverCutoffDate = '2027-01-01';
  excludePromoters = true;
  rolloverNote = 'Passage au cycle 2027';

  ngOnInit(): void {
    this.loadData();
  }

  loadData(): void {
    this.clientService.getValidationRules().subscribe({
      next: (r) => {
        if (!r) return;
        this.rules.set(r);
        this.minAge = r.minAge;
        this.activeCycleYear = r.activeCycleYear;
        this.idCardPhotoRequired = r.idCardPhotoRequired;
        this.contactPersonRequired = r.contactPersonRequired;
        this.strictValidationEnabled = r.strictValidationEnabled;
        this.allowedPrefixesText = (r.allowedPhonePrefixes || []).join(', ');
        this.forbiddenPhonesText = (r.forbiddenGenericPhones || []).join(', ');
        this.forbiddenCardIdsText = (r.forbiddenGenericCardIds || []).join(', ');
        this.idCardTypes = (r.idCardTypes || []).map(t => ({ ...t }));
        this.rolloverYear = r.activeCycleYear;
        this.rolloverCutoffDate = `${r.activeCycleYear}-01-01`;
      },
      error: () => {
        this.alerts.showWarning('Impossible de charger les règles serveur : valeurs par défaut affichées.');
      },
    });

    this.clientService.getClientKpis().subscribe({
      next: (k) => this.kpis.set(k),
      error: () => {},
    });

    this.clientService.listRolloverRuns().subscribe({
      next: (list) => this.runs.set(list),
      error: () => {},
    });
  }

  addIdCardType(): void {
    this.idCardTypes = [
      ...this.idCardTypes,
      { code: '', label: '', regexPattern: '^[A-Za-z0-9\\-/]{5,30}$', minLength: 5, maxLength: 30, active: true },
    ];
  }

  saveRules(): void {
    this.saving.set(true);
    const payload: ClientValidationRules = {
      minAge: Number(this.minAge) || 18,
      activeCycleYear: Number(this.activeCycleYear) || 2027,
      idCardPhotoRequired: this.idCardPhotoRequired,
      contactPersonRequired: this.contactPersonRequired,
      strictValidationEnabled: this.strictValidationEnabled,
      allowedPhonePrefixes: this.splitCsv(this.allowedPrefixesText),
      forbiddenGenericPhones: this.splitCsv(this.forbiddenPhonesText),
      forbiddenGenericCardIds: this.splitCsv(this.forbiddenCardIdsText),
      idCardTypes: this.idCardTypes.filter(t => t.code.trim() && t.label.trim()),
    };

    this.clientService.updateValidationRules(payload).subscribe({
      next: (updated) => {
        this.saving.set(false);
        this.rules.set(updated);
        this.alerts.toastSuccess('Règles de validation client enregistrées.');
      },
      error: (err) => {
        this.saving.set(false);
        this.alerts.showError(err?.error?.message || "Impossible d'enregistrer les règles.");
      },
    });
  }

  triggerRollover(): void {
    void this.alerts
      .showConfirmation(
        `Confirmer la bascule vers ${this.rolloverYear}`,
        `Tous les clients actifs saisis avant le ${this.rolloverCutoffDate} passeront à l'état DORMANT et devront être renouvelés avant toute nouvelle opération. Continuer ?`,
        'Exécuter la bascule',
        'Annuler'
      )
      .then((confirmed) => {
        if (!confirmed) return;
        this.rolloverRunning.set(true);
        this.clientService
          .executeRollover({
            targetYear: this.rolloverYear,
            cutoffDate: this.rolloverCutoffDate,
            excludePromoters: this.excludePromoters,
            note: this.rolloverNote,
          })
          .subscribe({
            next: (res) => {
              this.rolloverRunning.set(false);
              this.alerts.showSuccess(
                `Bascule terminée : ${res.affectedCount} client(s) passés dormants, ${res.remainingActiveCount} actifs conservés, ${res.pendingKeptCount} inscriptions en attente préservées.`
              );
              this.loadData();
            },
            error: (err) => {
              this.rolloverRunning.set(false);
              this.alerts.showError(err?.error?.message || 'Erreur lors de la bascule annuelle.');
            },
          });
      });
  }

  triggerArchiveDormants(): void {
    void this.alerts
      .showConfirmation(
        'Archiver les clients dormants éligibles',
        'Seuls les clients dormants sans crédit, tontine, commande ni solde de compte en cours seront archivés (RG-33). Continuer ?',
        'Archiver les éligibles',
        'Annuler'
      )
      .then((confirmed) => {
        if (!confirmed) return;
        this.archiving.set(true);
        this.clientService.archiveDormants().subscribe({
          next: (res) => {
            this.archiving.set(false);
            this.alerts.showSuccess(
              `${res.archivedCount} client(s) archivé(s), ${res.skippedWithOngoingOperationsCount} client(s) conservé(s) dormants (opérations en cours).`
            );
            this.loadData();
          },
          error: (err) => {
            this.archiving.set(false);
            this.alerts.showError(err?.error?.message || "Erreur lors de l'archivage en lot.");
          },
        });
      });
  }

  private splitCsv(raw: string): string[] {
    return (raw || '')
      .split(',')
      .map(s => s.trim())
      .filter(Boolean);
  }
}
