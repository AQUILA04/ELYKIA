import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryHubApiService } from '../../services/recovery-hub-api.service';
import { CaseStatusView, RecoveryCaseStage } from '../../models/recovery.models';

@Component({
  selector: 'app-recovery-cases',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  styleUrls: ['../../styles/_recovery-hub.scss'],
  template: `
    <div class="recovery-page">
      <div class="breadcrumb-bar">
        <div>
          <a routerLink="/recovery">Cockpit Recouvrement</a> / <span>Dossiers &amp; Contentieux</span>
        </div>
      </div>

      <section class="page-header-card">
        <div class="header-top">
          <span class="header-surtitle">CRM Recouvrement · Suivi des dossiers sensibles et escalades</span>
        </div>
        <div class="header-main">
          <div>
            <h1 class="page-title">Dossiers &amp; Escalades Contentieux</h1>
            <p class="page-subtitle">
              Classez les dossiers difficiles, escaladez au gestionnaire et suivez les arbitrages rendus.
            </p>
          </div>
          <div class="header-actions">
            <button type="button" class="btn-secondary" (click)="load()" [disabled]="loading()">Actualiser</button>
          </div>
        </div>
      </section>

      <section class="panel-card">
        <h2>Mettre à jour / Escalader un dossier crédit</h2>
        <div class="form-grid">
          <label>
            ID Crédit
            <input type="number" [(ngModel)]="creditId" placeholder="Ex: 1024" />
          </label>
          <label>
            Stade cible
            <select [(ngModel)]="targetStage">
              <option value="WATCHLIST">Sous surveillance</option>
              <option value="UNREACHABLE">Injoignable</option>
              <option value="DISPUTED">En litige (Escalade)</option>
              <option value="LITIGATION">Contentieux (Escalade)</option>
              <option value="WRITE_OFF_PROPOSED">Irrécouvrable proposé (Escalade)</option>
              <option value="NORMAL">Normal</option>
            </select>
          </label>
          <label>
            Motif / Justification
            <input type="text" [(ngModel)]="reason" placeholder="Détail de la situation terrain..." />
          </label>
        </div>
        <button type="button" class="btn-primary" (click)="updateStage()" [disabled]="submitting() || !creditId">
          Enregistrer le stade
        </button>
      </section>

      <div class="toolbar">
        <div class="tab-bar">
          @for (s of stages; track s.label) {
            <button
              type="button"
              class="btn-tab"
              [class.active]="selectedStage() === s.value"
              (click)="selectStage(s.value)"
            >
              {{ s.label }}
            </button>
          }
        </div>
      </div>

      <section class="panel-card">
        @if (cases().length) {
          <table class="data-table">
            <thead>
              <tr>
                <th>Crédit</th>
                <th>Client</th>
                <th>Commercial</th>
                <th>Stade</th>
                <th>Motif escalade</th>
                <th>Décision gestionnaire</th>
                <th>Arbitrage</th>
              </tr>
            </thead>
            <tbody>
              @for (c of cases(); track c.creditId) {
                <tr>
                  <td>
                    <a [routerLink]="['/credit/details', c.creditId]">
                      <strong>{{ c.creditReference || ('#' + c.creditId) }}</strong>
                    </a>
                  </td>
                  <td>{{ c.clientName || '—' }}</td>
                  <td>{{ c.commercialUsername || '—' }}</td>
                  <td>
                    <span
                      class="badge"
                      [class.badge-danger]="c.stage === 'LITIGATION' || c.stage === 'WRITE_OFF_PROPOSED'"
                      [class.badge-warning]="c.stage === 'DISPUTED' || c.stage === 'UNREACHABLE' || c.stage === 'WATCHLIST'"
                    >
                      {{ c.stage }}
                    </span>
                  </td>
                  <td>{{ c.escalationReason || '—' }}</td>
                  <td>{{ c.managerDecision || 'En attente' }}</td>
                  <td>
                    <select [ngModel]="decisionStageFor(c)" (ngModelChange)="decisionStages[c.creditId] = $event">
                      <option value="NORMAL">Retour Normal</option>
                      <option value="WATCHLIST">Surveillance</option>
                      <option value="DISPUTED">Litige</option>
                      <option value="LITIGATION">Contentieux</option>
                      <option value="WRITE_OFF_PROPOSED">Irrécouvrable</option>
                    </select>
                    <input
                      type="text"
                      [ngModel]="decisionNotes[c.creditId] || ''"
                      (ngModelChange)="decisionNotes[c.creditId] = $event"
                      placeholder="Note d'arbitrage"
                    />
                    <button type="button" class="btn-secondary" (click)="decide(c)" [disabled]="submitting()">
                      Décider
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <div class="empty-state">Aucun dossier dans cette catégorie.</div>
        }
      </section>
    </div>
  `,
})
export class RecoveryCasesComponent implements OnInit {
  private readonly api = inject(RecoveryHubApiService);
  private readonly alert = inject(AlertService);

  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly selectedStage = signal<RecoveryCaseStage | undefined>(undefined);
  readonly cases = signal<CaseStatusView[]>([]);

  readonly stages: { label: string; value: RecoveryCaseStage | undefined }[] = [
    { label: 'Tous', value: undefined },
    { label: 'Contentieux', value: 'LITIGATION' },
    { label: 'Litiges', value: 'DISPUTED' },
    { label: 'Injoignables', value: 'UNREACHABLE' },
    { label: 'Surveillance', value: 'WATCHLIST' },
    { label: 'Irrécouvrables', value: 'WRITE_OFF_PROPOSED' },
  ];

  creditId: number | null = null;
  targetStage: RecoveryCaseStage = 'LITIGATION';
  reason = '';
  decisionStages: Record<number, RecoveryCaseStage> = {};
  decisionNotes: Record<number, string> = {};

  ngOnInit(): void {
    this.load();
  }

  decisionStageFor(c: CaseStatusView): RecoveryCaseStage {
    return this.decisionStages[c.creditId] ?? c.stage;
  }

  selectStage(stage: RecoveryCaseStage | undefined): void {
    this.selectedStage.set(stage);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.searchCases(this.selectedStage()).subscribe({
      next: (page) => {
        this.cases.set(page?.content ?? []);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alert.showError('Erreur lors du chargement des dossiers.');
      },
    });
  }

  updateStage(): void {
    if (!this.creditId) return;
    this.submitting.set(true);
    this.api.updateCaseStage(this.creditId, this.targetStage, this.reason || undefined).subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess('Stade du dossier mis à jour.');
        this.reason = '';
        this.load();
      },
      error: () => {
        this.submitting.set(false);
        this.alert.showError('Impossible de mettre à jour le stade du dossier.');
      },
    });
  }

  decide(c: CaseStatusView): void {
    const stage = this.decisionStageFor(c);
    const note = (this.decisionNotes[c.creditId] || '').trim() || undefined;
    this.submitting.set(true);
    this.api.decideCase(c.creditId, stage, note).subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess('Arbitrage gestionnaire enregistré.');
        this.load();
      },
      error: (err) => {
        this.submitting.set(false);
        this.alert.showError(err?.error?.message || "Impossible d'enregistrer la décision gestionnaire.");
      },
    });
  }
}
