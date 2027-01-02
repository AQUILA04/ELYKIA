import { CommonModule, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryHubApiService } from '../../services/recovery-hub-api.service';
import {
  PromiseView,
  RecoveryPromiseStatus,
  RecoveryVisitChannel,
  RecoveryVisitOutcome,
} from '../../models/recovery.models';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-recovery-promises',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule, RouterLink, DecimalPipe],
  styleUrls: ['../../styles/_recovery-hub.scss'],
  template: `
    <div class="recovery-page">
      <div class="breadcrumb-bar">
        <div>
          <a routerLink="/recovery">Cockpit Recouvrement</a> / <span>Promesses &amp; Relances</span>
        </div>
      </div>

      <section class="page-header-card">
        <div class="header-top">
          <span class="header-surtitle">CRM Recouvrement · Suivi des engagements client</span>
        </div>
        <div class="header-main">
          <div>
            <h1 class="page-title">Agenda des promesses de paiement (PTP)</h1>
            <p class="page-subtitle">
              Consignez les visites terrain et suivez les promesses en cours, tenues ou cassées.
            </p>
          </div>
          <div class="header-actions">
            <button type="button" class="btn-secondary" (click)="load()" [disabled]="loading()">Actualiser</button>
          </div>
        </div>
      </section>

      <section class="panel-card">
        <h2>Consigner une visite / promesse de paiement</h2>
        <div class="form-grid">
          <label>
            ID Crédit
            <input type="number" [(ngModel)]="visitCreditId" placeholder="Ex: 1024" />
          </label>
          <label>
            Canal
            <select [(ngModel)]="visitChannel">
              <option value="FIELD_VISIT">Visite terrain</option>
              <option value="PHONE_CALL">Appel téléphonique</option>
              <option value="WHATSAPP">WhatsApp</option>
              <option value="SMS">SMS</option>
            </select>
          </label>
          <label>
            Résultat
            <select [(ngModel)]="visitOutcome">
              <option value="PROMISE_TO_PAY">Promesse de paiement</option>
              <option value="ABSENT">Client absent</option>
              <option value="UNREACHABLE">Injoignable</option>
              <option value="REFUSAL">Refus de payer</option>
              <option value="DISPUTE">Litige</option>
              <option value="MOVED">Déménagé</option>
              <option value="OTHER">Autre</option>
            </select>
          </label>
          @if (visitOutcome === 'PROMISE_TO_PAY') {
            <label>
              Montant promis (FCFA)
              <input type="number" [(ngModel)]="promisedAmount" placeholder="10000" />
            </label>
            <label>
              Échéance promesse
              <input type="date" [(ngModel)]="promiseDueDate" />
            </label>
          }
          <label>
            Note / Observation
            <input type="text" [(ngModel)]="visitNote" placeholder="Compte-rendu de la visite..." />
          </label>
        </div>
        <button type="button" class="btn-primary" (click)="submitVisit()" [disabled]="submitting() || !visitCreditId">
          Enregistrer la visite
        </button>
      </section>

      <div class="toolbar">
        <div class="tab-bar">
          @for (st of statuses; track st.value) {
            <button
              type="button"
              class="btn-tab"
              [class.active]="selectedStatus() === st.value"
              (click)="selectStatus(st.value)"
            >
              {{ st.label }}
            </button>
          }
        </div>
      </div>

      <section class="panel-card">
        @if (promises().length) {
          <table class="data-table">
            <thead>
              <tr>
                <th>Échéance</th>
                <th>Client</th>
                <th>Crédit</th>
                <th>Commercial</th>
                <th>Promis</th>
                <th>Réalisé</th>
                <th>Statut</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              @for (p of promises(); track p.id) {
                <tr>
                  <td><strong>{{ p.dueDate }}</strong></td>
                  <td>{{ p.clientName || '—' }}</td>
                  <td>{{ p.creditReference || ('#' + p.creditId) }}</td>
                  <td>{{ p.commercialUsername }}</td>
                  <td>{{ p.promisedAmount | number:'1.0-0' }} F</td>
                  <td>{{ p.amountRealized | number:'1.0-0' }} F</td>
                  <td>
                    <span
                      class="badge"
                      [class.badge-success]="p.status === 'KEPT'"
                      [class.badge-warning]="p.status === 'PENDING' || p.status === 'PARTIALLY_KEPT'"
                      [class.badge-danger]="p.status === 'BROKEN'"
                    >
                      {{ p.status | statusFr }}
                    </span>
                  </td>
                  <td>
                    @if (p.status === 'PENDING') {
                      <button type="button" class="btn-secondary" (click)="cancelPromise(p.id)">Annuler</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <div class="empty-state">Aucune promesse de paiement pour ce filtre.</div>
        }
      </section>
    </div>
  `,
})
export class RecoveryPromisesComponent implements OnInit {
  private readonly api = inject(RecoveryHubApiService);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly selectedStatus = signal<RecoveryPromiseStatus | undefined>('PENDING');
  readonly promises = signal<PromiseView[]>([]);

  readonly statuses: { label: string; value: RecoveryPromiseStatus | undefined }[] = [
    { label: 'En cours', value: 'PENDING' },
    { label: 'Cassées', value: 'BROKEN' },
    { label: 'Tenues', value: 'KEPT' },
    { label: 'Partielles', value: 'PARTIALLY_KEPT' },
    { label: 'Toutes', value: undefined },
  ];

  visitCreditId: number | null = null;
  visitChannel: RecoveryVisitChannel = 'FIELD_VISIT';
  visitOutcome: RecoveryVisitOutcome = 'PROMISE_TO_PAY';
  promisedAmount: number | null = null;
  promiseDueDate = new Date().toISOString().slice(0, 10);
  visitNote = '';

  ngOnInit(): void {
    const prefillId = Number(this.route.snapshot.queryParamMap.get('creditId'));
    if (Number.isFinite(prefillId) && prefillId > 0) {
      this.visitCreditId = prefillId;
    }
    this.load();
  }

  selectStatus(status: RecoveryPromiseStatus | undefined): void {
    this.selectedStatus.set(status);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.searchPromises(this.selectedStatus()).subscribe({
      next: (page) => {
        this.promises.set(page?.content ?? []);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alert.showError('Erreur lors du chargement des promesses.');
      },
    });
  }

  submitVisit(): void {
    if (!this.visitCreditId) return;
    this.submitting.set(true);
    this.api
      .recordVisit({
        creditId: this.visitCreditId,
        channel: this.visitChannel,
        outcome: this.visitOutcome,
        note: this.visitNote || undefined,
        promisedAmount: this.visitOutcome === 'PROMISE_TO_PAY' && this.promisedAmount ? this.promisedAmount : undefined,
        promiseDueDate: this.visitOutcome === 'PROMISE_TO_PAY' ? this.promiseDueDate : undefined,
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.alert.showSuccess('Visite enregistrée.');
          this.visitNote = '';
          this.load();
        },
        error: () => {
          this.submitting.set(false);
          this.alert.showError("Impossible d'enregistrer la visite.");
        },
      });
  }

  cancelPromise(id: number): void {
    this.api.cancelPromise(id, 'Annulée depuis agenda web').subscribe({
      next: () => {
        this.alert.showSuccess('Promesse annulée.');
        this.load();
      },
      error: () => this.alert.showError("Impossible d'annuler la promesse."),
    });
  }
}
