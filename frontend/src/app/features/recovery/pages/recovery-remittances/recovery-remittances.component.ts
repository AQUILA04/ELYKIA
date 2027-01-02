import { CommonModule, DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { NgxPermissionsModule } from 'ngx-permissions';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryHubApiService } from '../../services/recovery-hub-api.service';
import { CancelRequestView, PendingBalanceView, RemittanceView } from '../../models/recovery.models';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-recovery-remittances',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule, RouterLink, DecimalPipe, DatePipe, NgxPermissionsModule],
  styleUrls: ['../../styles/_recovery-hub.scss'],
  template: `
    <div class="recovery-page">
      <div class="breadcrumb-bar">
        <div>
          <a routerLink="/recovery">Cockpit Recouvrement</a> / <span>Caisse &amp; Remises RM</span>
        </div>
      </div>

      <section class="page-header-card">
        <div class="header-top">
          <span class="header-surtitle">Trésorerie terrain · Bordereaux de remise &amp; Reçus ELY-XXXX-XXXX</span>
        </div>
        <div class="header-main">
          <div>
            <h1 class="page-title">Ma caisse &amp; Remises Chef de recouvrement</h1>
            <p class="page-subtitle">
              Suivez votre solde encaissé en main, soumettez vos bordereaux à la caisse agence et téléchargez vos reçus authentifiés.
            </p>
          </div>
          <div class="header-actions">
            <button type="button" class="btn-secondary" (click)="load()" [disabled]="loading()">Actualiser</button>
          </div>
        </div>
      </section>

      <section class="kpi-strip">
        <article class="kpi-card kpi-accent">
          <div class="kpi-label">Cash en main à remettre</div>
          <div class="kpi-value">{{ pending()?.totalCashInHand ?? 0 | number:'1.0-0' }} F</div>
          <div class="kpi-sub">{{ pending()?.operationsCount ?? 0 }} encaissement(s) non remis</div>
        </article>
        <article class="kpi-card">
          <div class="kpi-label">Commerciaux concernés</div>
          <div class="kpi-value">{{ pending()?.byCommercial?.length ?? 0 }}</div>
          <div class="kpi-sub">Ventilation automatique</div>
        </article>
        <article class="kpi-card kpi-success">
          <div class="kpi-label">Bordereaux soumis</div>
          <div class="kpi-value">{{ remittances().length }}</div>
          <div class="kpi-sub">Historique récent</div>
        </article>
        <article class="kpi-card kpi-warning">
          <div class="kpi-label">Demandes d'annulation</div>
          <div class="kpi-value">{{ cancelRequests().length }}</div>
          <div class="kpi-sub">Suivi encadré</div>
        </article>
      </section>

      @if (pending()?.operationsCount) {
        <section class="panel-card" *ngxPermissionsOnly="['ROLE_RECOVERY_MANAGER']">
          <h2>Soumettre un bordereau de remise à la caisse agence</h2>
          <div class="form-grid">
            <label>
              Montant déclaré (FCFA)
              <input type="number" [(ngModel)]="declaredAmount" />
            </label>
            <label>
              Note / Billetage
              <input type="text" [(ngModel)]="remittanceNote" placeholder="Ex: Remise fin de tournée" />
            </label>
          </div>
          <button type="button" class="btn-primary" (click)="submitRemittance()" [disabled]="submitting()">
            Soumettre le bordereau ({{ pending()!.operationsCount }} opérations)
          </button>

          <table class="data-table" style="margin-top: 16px;">
            <thead>
              <tr>
                <th>Date</th>
                <th>Réf. / Code reçu</th>
                <th>Client</th>
                <th>Commercial</th>
                <th>Montant</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (op of pending()!.operations; track op.id) {
                <tr>
                  <td>{{ op.operationDate }}</td>
                  <td><strong>{{ op.receiptNumber || op.reference }}</strong><br /><small>{{ op.authenticityCode }}</small></td>
                  <td>{{ op.clientName }}</td>
                  <td>{{ op.commercialUsername }}</td>
                  <td>{{ op.amountCollected | number:'1.0-0' }} F</td>
                  <td>
                    <button type="button" class="btn-secondary" (click)="downloadOpReceipt(op.id)">Reçu PDF</button>
                    <button type="button" class="btn-secondary" (click)="startCancel(op.id)">Demander annulation</button>
                    @if (cancelOperationId() === op.id) {
                      <div class="form-grid">
                        <input type="text" [(ngModel)]="cancelReason" placeholder="Motif de l'annulation (obligatoire)" />
                        <button type="button" class="btn-primary" (click)="submitCancel(op.id)" [disabled]="submitting()">Envoyer</button>
                      </div>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </section>
      }

      <section class="panel-card">
        <h2>Historique des bordereaux de remise</h2>
        @if (remittances().length) {
          <table class="data-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Date</th>
                <th>Chef RM</th>
                <th>Attendu</th>
                <th>Déclaré</th>
                <th>Reçu</th>
                <th>Écart</th>
                <th>Statut</th>
                <th>Code reçu</th>
                <th>PDF</th>
                <th>Validation caisse</th>
              </tr>
            </thead>
            <tbody>
              @for (rem of remittances(); track rem.id) {
                <tr>
                  <td><strong>{{ rem.reference }}</strong></td>
                  <td>{{ rem.businessDate }}</td>
                  <td>{{ rem.recoveryManagerUsername }}</td>
                  <td>{{ rem.expectedAmount | number:'1.0-0' }} F</td>
                  <td>{{ rem.declaredAmount | number:'1.0-0' }} F</td>
                  <td>{{ rem.receivedAmount !== null ? (rem.receivedAmount | number:'1.0-0') + ' F' : '—' }}</td>
                  <td>{{ rem.gapAmount !== null ? (rem.gapAmount | number:'1.0-0') + ' F' : '—' }}</td>
                  <td>
                    <span
                      class="badge"
                      [class.badge-success]="rem.status === 'VALIDATED'"
                      [class.badge-warning]="rem.status === 'SUBMITTED'"
                      [class.badge-danger]="rem.status === 'REJECTED'"
                    >
                      {{ rem.status | statusFr }}
                    </span>
                  </td>
                  <td>{{ rem.authenticityCode }}</td>
                  <td>
                    <button type="button" class="btn-secondary" (click)="downloadRemittancePdf(rem.id)">Bordereau</button>
                  </td>
                  <td>
                    @if (rem.status === 'SUBMITTED') {
                      <div *ngxPermissionsOnly="['ROLE_GESTIONNAIRE', 'ROLE_ADMIN', 'ROLE_FINANCE_DEPOSIT_RECEIVE', 'ROLE_FINANCE_REMITTANCE_RECEIVE']">
                        <input type="number" [ngModel]="receivedFor(rem)" (ngModelChange)="receivedAmounts[rem.id] = $event" placeholder="Montant reçu" />
                        <input type="text" [ngModel]="decisionNotes[rem.id] || ''" (ngModelChange)="decisionNotes[rem.id] = $event" placeholder="Note / motif" />
                        <button type="button" class="btn-primary" (click)="validate(rem)" [disabled]="submitting()">Valider</button>
                        <button type="button" class="btn-secondary" (click)="reject(rem)" [disabled]="submitting()">Rejeter</button>
                      </div>
                    } @else {
                      —
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <div class="empty-state">Aucun bordereau de remise enregistré.</div>
        }
      </section>

      <section class="panel-card">
        <h2>Demandes d'annulation de reçus</h2>
        @if (cancelRequests().length) {
          <table class="data-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Crédit / Client</th>
                <th>Montant</th>
                <th>Demandeur</th>
                <th>Motif</th>
                <th>Statut</th>
                <th>Décision</th>
              </tr>
            </thead>
            <tbody>
              @for (req of cancelRequests(); track req.id) {
                <tr>
                  <td>{{ req.requestedAt | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td><strong>{{ req.creditReference }}</strong><br /><small>{{ req.clientName }}</small></td>
                  <td>{{ req.amountCollected | number:'1.0-0' }} F</td>
                  <td>{{ req.requestedBy }}</td>
                  <td>{{ req.reason }}</td>
                  <td>
                    <span
                      class="badge"
                      [class.badge-success]="req.status === 'APPROVED'"
                      [class.badge-warning]="req.status === 'PENDING'"
                      [class.badge-danger]="req.status === 'REJECTED'"
                    >{{ req.status | statusFr }}</span>
                  </td>
                  <td>
                    @if (req.status === 'PENDING') {
                      <div *ngxPermissionsOnly="['ROLE_GESTIONNAIRE', 'ROLE_ADMIN']">
                        <input type="text" [ngModel]="decisionNotes['c' + req.id] || ''" (ngModelChange)="decisionNotes['c' + req.id] = $event" placeholder="Note de décision" />
                        <button type="button" class="btn-primary" (click)="decideCancel(req, true)" [disabled]="submitting()">Approuver</button>
                        <button type="button" class="btn-secondary" (click)="decideCancel(req, false)" [disabled]="submitting()">Rejeter</button>
                      </div>
                    } @else {
                      {{ req.decidedBy }} — {{ req.decisionNote || '' }}
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <div class="empty-state">Aucune demande d'annulation.</div>
        }
      </section>
    </div>
  `,
})
export class RecoveryRemittancesComponent implements OnInit {
  private readonly api = inject(RecoveryHubApiService);
  private readonly alert = inject(AlertService);

  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly pending = signal<PendingBalanceView | null>(null);
  readonly remittances = signal<RemittanceView[]>([]);
  readonly cancelRequests = signal<CancelRequestView[]>([]);

  readonly cancelOperationId = signal<number | null>(null);

  declaredAmount = 0;
  remittanceNote = '';
  cancelReason = '';
  receivedAmounts: Record<number, number> = {};
  decisionNotes: Record<string, string> = {};

  receivedFor(rem: RemittanceView): number {
    return this.receivedAmounts[rem.id] ?? rem.declaredAmount;
  }

  startCancel(operationId: number): void {
    this.cancelReason = '';
    this.cancelOperationId.set(this.cancelOperationId() === operationId ? null : operationId);
  }

  submitCancel(operationId: number): void {
    const reason = this.cancelReason.trim();
    if (!reason) {
      this.alert.showError("Le motif de l'annulation est obligatoire.");
      return;
    }
    this.runAction(this.api.requestOperationCancel(operationId, reason), "Demande d'annulation transmise au gestionnaire.", () =>
      this.cancelOperationId.set(null),
    );
  }

  validate(rem: RemittanceView): void {
    const received = Number(this.receivedFor(rem));
    const note = (this.decisionNotes[rem.id] || '').trim();
    if (received !== Number(rem.expectedAmount) && !note) {
      this.alert.showError('Indiquez une note lorsque le montant reçu diffère du montant attendu.');
      return;
    }
    this.runAction(
      this.api.validateRemittance(rem.id, received, note || undefined),
      'Remise validée par la caisse.',
    );
  }

  reject(rem: RemittanceView): void {
    const reason = (this.decisionNotes[rem.id] || '').trim();
    if (!reason) {
      this.alert.showError('Un motif est obligatoire pour rejeter une remise.');
      return;
    }
    this.runAction(this.api.rejectRemittance(rem.id, reason), 'Remise rejetée.');
  }

  decideCancel(req: CancelRequestView, approve: boolean): void {
    const note = this.decisionNotes['c' + req.id] || undefined;
    const call = approve ? this.api.approveCancelRequest(req.id, note) : this.api.rejectCancelRequest(req.id, note);
    this.runAction(call, approve ? 'Annulation approuvée : encaissement extourné.' : 'Demande rejetée.');
  }

  private runAction(call: Observable<unknown>, successMessage: string, after?: () => void): void {
    this.submitting.set(true);
    call.subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess(successMessage);
        after?.();
        this.load();
      },
      error: (err) => {
        this.submitting.set(false);
        this.alert.showError(err?.error?.message || "L'opération a échoué (droits ou état invalide).");
      },
    });
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    forkJoin({
      pending: this.api.getPendingBalance().pipe(catchError(() => of(null))),
      remittances: this.api
        .searchRemittances()
        .pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 30 }))),
      cancels: this.api
        .searchCancelRequests()
        .pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 30 }))),
    }).subscribe({
      next: (res) => {
        this.pending.set(res.pending);
        this.declaredAmount = res.pending?.totalCashInHand ?? 0;
        this.remittances.set(res.remittances?.content ?? []);
        this.cancelRequests.set(res.cancels?.content ?? []);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alert.showError('Erreur lors du chargement de la caisse RM.');
      },
    });
  }

  submitRemittance(): void {
    this.submitting.set(true);
    this.api.submitRemittance(this.declaredAmount, this.remittanceNote || undefined).subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess('Bordereau de remise soumis à la caisse agence.');
        this.remittanceNote = '';
        this.load();
      },
      error: () => {
        this.submitting.set(false);
        this.alert.showError('Impossible de soumettre le bordereau de remise.');
      },
    });
  }

  downloadOpReceipt(operationId: number): void {
    this.api.downloadOperationReceiptPdf(operationId).subscribe({
      next: (blob) => this.openBlob(blob, `recu_recouvrement_${operationId}.pdf`),
      error: () => this.alert.showError('Impossible de télécharger le reçu PDF.'),
    });
  }

  downloadRemittancePdf(remittanceId: number): void {
    this.api.downloadRemittanceReceiptPdf(remittanceId).subscribe({
      next: (blob) => this.openBlob(blob, `bordereau_remise_rm_${remittanceId}.pdf`),
      error: () => this.alert.showError('Impossible de télécharger le bordereau PDF.'),
    });
  }

  private openBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}
