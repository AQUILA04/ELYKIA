import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import {
  ClientSecretaryVerificationService,
  SecretaryVerificationClient,
  SecretaryVerificationHistoryRow,
  SecretaryVerificationStatus,
} from '../../services/client-secretary-verification.service';

@Component({
  selector: 'app-client-verification-queue',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="main-container client-verif-page a1" data-testid="e2e-client-verification-queue">
      <div class="breadcrumb-bar">
        <a class="breadcrumb-link" routerLink="/modules/clients">Clients</a>
        <span class="breadcrumb-sep">/</span>
        <span>Clients à vérifier</span>
        <span class="date-display">{{ currentDate | date:'dd/MM/yyyy HH:mm:ss' }}</span>
      </div>

      <div class="page-header-card a2">
        <div class="header-card-top">
          <span class="header-surtitle">Vérification secrétariat</span>
          <span class="last-update">Mis à jour : {{ lastUpdate | date:'HH:mm:ss' }}</span>
        </div>
        <div class="header-card-main">
          <div class="title-group">
            <h1 class="page-title">Clients à vérifier</h1>
          </div>
          <button type="button" class="btn-refresh" (click)="load()" [disabled]="loading()">
            Actualiser
          </button>
        </div>
        <p class="page-subtitle">
          Vérifiez les nouveaux clients (saisie personnel et espace client) avant validation de commande ou vente.
        </p>
      </div>

      <div class="toolbar a3">
        <div class="status-tabs">
          <button type="button" class="tab-btn" [class.active]="status() === 'PENDING'" (click)="setStatus('PENDING')">
            En attente
          </button>
          <button type="button" class="tab-btn" [class.active]="status() === 'VERIFIED'" (click)="setStatus('VERIFIED')">
            Vérifiés
          </button>
          <button type="button" class="tab-btn" [class.active]="status() === 'REJECTED'" (click)="setStatus('REJECTED')">
            Rejetés
          </button>
        </div>

        <input
          type="search"
          class="search-input"
          placeholder="Rechercher par nom, téléphone ou code…"
          [(ngModel)]="searchTerm"
          (keyup.enter)="onSearch()"
        />
        <button type="button" class="btn-primary" (click)="onSearch()">Rechercher</button>
        <span class="result-count">{{ totalElements() }} client(s)</span>
      </div>

      <div class="table-card a4">
        <div class="table-wrapper">
          @if (loading()) {
            <div class="empty-state">
              <div class="empty-title">Chargement des dossiers…</div>
            </div>
          } @else if (clients().length === 0) {
            <div class="empty-state">
              <div class="empty-title">Aucun client dans cette file</div>
              <div class="empty-sub">Changez de filtre ou cliquez sur Actualiser.</div>
            </div>
          } @else {
            <table class="data-table">
              <thead>
                <tr>
                  <th>Client</th>
                  <th>Téléphone</th>
                  <th>Quartier</th>
                  <th>Commercial</th>
                  <th>Origine</th>
                  <th>Statut</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (client of clients(); track client.id) {
                  <tr>
                    <td>
                      <div class="client-name">{{ client.firstname }} {{ client.lastname }}</div>
                      @if (client.secretaryVerificationNote) {
                        <div class="client-note">{{ client.secretaryVerificationNote }}</div>
                      }
                    </td>
                    <td class="mono">{{ client.phone || '—' }}</td>
                    <td>{{ client.quarter || '—' }}</td>
                    <td>{{ client.collector || '—' }}</td>
                    <td>
                      <span class="badge badge-source">
                        {{ client.registrationSource === 'CUSTOMER_SPACE' ? 'Espace client' : 'Personnel' }}
                      </span>
                    </td>
                    <td>
                      <span class="badge" [class.badge-pending]="client.secretaryVerificationStatus === 'PENDING'"
                            [class.badge-verified]="client.secretaryVerificationStatus === 'VERIFIED'"
                            [class.badge-rejected]="client.secretaryVerificationStatus === 'REJECTED'">
                        {{ statusLabel(client.secretaryVerificationStatus) }}
                      </span>
                    </td>
                    <td class="actions-cell">
                      @if (client.secretaryVerificationStatus === 'REJECTED') {
                        <button type="button" class="btn-verify" data-testid="e2e-client-review-reopen"
                                [disabled]="busyId() === client.id" (click)="onReview(client, 'PENDING')">
                          Rouvrir
                        </button>
                        <button type="button" class="btn-verify" data-testid="e2e-client-review-accept"
                                [disabled]="busyId() === client.id" (click)="onReview(client, 'VERIFIED')">
                          Accepter après revue
                        </button>
                      } @else {
                        @if (client.secretaryVerificationStatus !== 'VERIFIED') {
                          <button type="button" class="btn-verify" [disabled]="busyId() === client.id" (click)="onVerify(client)">
                            Vérifier
                          </button>
                        }
                        <button type="button" class="btn-reject" [disabled]="busyId() === client.id" (click)="onReject(client)">
                          Rejeter
                        </button>
                      }
                      <button type="button" class="btn-refresh" [disabled]="busyId() === client.id" (click)="onHistory(client)">
                        Historique
                      </button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          }
        </div>
      </div>

      @if (historyClient(); as selected) {
        <div class="table-card a4" data-testid="e2e-client-verification-history">
          <div class="table-wrapper">
            <div class="empty-title">Historique de {{ selected.firstname }} {{ selected.lastname }}</div>
            @if (historyRows().length === 0) {
              <div class="empty-sub">Aucune décision enregistrée pour ce dossier.</div>
            } @else {
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Auteur</th>
                    <th>Avant</th>
                    <th>Après</th>
                    <th>Motif</th>
                  </tr>
                </thead>
                <tbody>
                  @for (row of historyRows(); track row.id) {
                    <tr>
                      <td>{{ row.changedAt | date:'dd/MM/yyyy HH:mm' }}</td>
                      <td>{{ row.actor }}</td>
                      <td>{{ statusLabel(row.previousStatus) }}</td>
                      <td>{{ statusLabel(row.newStatus) }}</td>
                      <td>{{ row.reason || '—' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            }
          </div>
        </div>
      }
    </div>
  `,
  styles: [`
    .client-verif-page {
      padding: 20px;
      background: var(--ely-bg-page);
      min-height: 100%;
    }
    .client-verif-page .breadcrumb-bar {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-bottom: 14px;
      font-size: 13px;
      color: var(--ely-text-muted);
    }
    .client-verif-page .breadcrumb-link {
      color: var(--ely-primary);
      text-decoration: none;
      font-weight: 600;
    }
    .client-verif-page .date-display {
      margin-left: auto;
      font-variant-numeric: tabular-nums;
    }
    .client-verif-page .page-header-card,
    .client-verif-page .toolbar,
    .client-verif-page .table-card {
      background: var(--ely-surface);
      border: 1px solid var(--ely-border);
      border-radius: var(--ely-radius-md);
      margin-bottom: 16px;
    }
    .client-verif-page .page-header-card {
      padding: 18px 20px;
    }
    .client-verif-page .header-card-top,
    .client-verif-page .header-card-main {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
    }
    .client-verif-page .header-surtitle {
      font-size: 11px;
      text-transform: uppercase;
      letter-spacing: 0.08em;
      color: var(--ely-text-muted);
    }
    .client-verif-page .page-title {
      margin: 6px 0 0;
      font-size: 22px;
      font-weight: 800;
      color: var(--ely-primary);
    }
    .client-verif-page .page-subtitle {
      margin: 8px 0 0;
      font-size: 13px;
      color: var(--ely-text-muted);
    }
    .client-verif-page .toolbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
      padding: 12px 16px;
    }
    .client-verif-page .status-tabs {
      display: flex;
      gap: 6px;
    }
    .client-verif-page .tab-btn {
      border: 1px solid var(--ely-border);
      background: var(--ely-surface);
      color: var(--ely-text);
      border-radius: var(--ely-radius-sm);
      padding: 6px 12px;
      cursor: pointer;
      font-weight: 600;
    }
    .client-verif-page .tab-btn.active {
      background: var(--ely-primary);
      color: var(--ely-on-primary);
      border-color: var(--ely-primary);
    }
    .client-verif-page .search-input {
      flex: 1;
      min-width: 220px;
      padding: 7px 12px;
      border: 1px solid var(--ely-border);
      border-radius: var(--ely-radius-sm);
    }
    .client-verif-page .result-count {
      margin-left: auto;
      font-size: 13px;
      color: var(--ely-text-muted);
      font-weight: 600;
    }
    .client-verif-page .btn-refresh,
    .client-verif-page .btn-primary,
    .client-verif-page .btn-verify,
    .client-verif-page .btn-reject {
      border: none;
      border-radius: var(--ely-radius-sm);
      padding: 7px 14px;
      font-weight: 600;
      cursor: pointer;
    }
    .client-verif-page .btn-refresh,
    .client-verif-page .btn-primary {
      background: var(--ely-primary);
      color: var(--ely-on-primary);
    }
    .client-verif-page .btn-verify {
      background: var(--ely-success);
      color: var(--ely-on-primary);
    }
    .client-verif-page .btn-reject {
      background: var(--ely-danger);
      color: var(--ely-on-primary);
    }
    .client-verif-page .data-table {
      width: 100%;
      border-collapse: collapse;
    }
    .client-verif-page .data-table th,
    .client-verif-page .data-table td {
      padding: 12px 14px;
      text-align: left;
      border-bottom: 1px solid var(--ely-border);
      font-size: 13px;
    }
    .client-verif-page .data-table th {
      font-size: 11px;
      text-transform: uppercase;
      color: var(--ely-primary);
      background: var(--ely-surface-subtle);
    }
    .client-verif-page .client-name {
      font-weight: 700;
    }
    .client-verif-page .client-note {
      font-size: 12px;
      color: var(--ely-text-muted);
      margin-top: 2px;
    }
    .client-verif-page .actions-cell {
      display: flex;
      gap: 8px;
    }
    .client-verif-page .badge {
      display: inline-block;
      padding: 3px 8px;
      border-radius: var(--ely-radius-sm);
      font-size: 12px;
      font-weight: 600;
    }
    .client-verif-page .badge-pending {
      background: var(--ely-warning-soft);
      color: var(--ely-warning);
    }
    .client-verif-page .badge-verified {
      background: var(--ely-success-soft);
      color: var(--ely-success);
    }
    .client-verif-page .badge-rejected {
      background: var(--ely-danger-soft);
      color: var(--ely-danger);
    }
    .client-verif-page .badge-source {
      background: var(--ely-surface-subtle);
      color: var(--ely-text);
    }
    .client-verif-page .empty-state {
      padding: 40px 20px;
      text-align: center;
      color: var(--ely-text-muted);
    }
    .client-verif-page .empty-title {
      font-weight: 700;
      font-size: 15px;
      margin-bottom: 4px;
    }
  `],
})
export class ClientVerificationQueueComponent implements OnInit, OnDestroy {
  private readonly service = inject(ClientSecretaryVerificationService);
  private readonly alertService = inject(AlertService);

  readonly clients = signal<SecretaryVerificationClient[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly status = signal<SecretaryVerificationStatus>('PENDING');
  readonly totalElements = signal(0);
  readonly historyClient = signal<SecretaryVerificationClient | null>(null);
  readonly historyRows = signal<SecretaryVerificationHistoryRow[]>([]);

  searchTerm = '';
  currentDate = new Date();
  lastUpdate = new Date();
  private timer?: ReturnType<typeof setInterval>;

  ngOnInit(): void {
    this.timer = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
    this.load();
  }

  ngOnDestroy(): void {
    if (this.timer) {
      clearInterval(this.timer);
    }
  }

  setStatus(next: SecretaryVerificationStatus): void {
    this.status.set(next);
    this.load();
  }

  onSearch(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.service.list(this.status(), this.searchTerm, 0, 50).subscribe({
      next: (page) => {
        this.clients.set(page.content ?? []);
        this.totalElements.set(page.totalElements ?? 0);
        this.lastUpdate = new Date();
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alertService.showError('Impossible de charger la file des clients à vérifier.');
      },
    });
  }

  async onVerify(client: SecretaryVerificationClient): Promise<void> {
    const confirmed = await this.alertService.showConfirmation(
      'Vérifier ce client',
      `Confirmez-vous la vérification de ${client.firstname} ${client.lastname} ?`,
      'Vérifier',
    );
    if (!confirmed) {
      return;
    }
    this.busyId.set(client.id);
    this.service.verify(client.id).subscribe({
      next: () => {
        this.busyId.set(null);
        this.alertService.showSuccess('Client vérifié avec succès.');
        this.load();
      },
      error: (err) => {
        this.busyId.set(null);
        this.alertService.showError(err?.error?.message || 'Erreur lors de la vérification du client.');
      },
    });
  }

  async onReject(client: SecretaryVerificationClient): Promise<void> {
    const reason = await this.alertService.showPrompt({
      title: 'Rejeter la vérification',
      message: `Indiquez le motif de rejet pour ${client.firstname} ${client.lastname} :`,
      inputPlaceholder: 'Motif du rejet',
      confirmButtonText: 'Rejeter',
    });
    if (!reason || !reason.trim()) {
      return;
    }
    this.busyId.set(client.id);
    this.service.reject(client.id, reason.trim()).subscribe({
      next: () => {
        this.busyId.set(null);
        this.alertService.showSuccess('Vérification rejetée.');
        this.load();
      },
      error: (err) => {
        this.busyId.set(null);
        this.alertService.showError(err?.error?.message || 'Erreur lors du rejet du client.');
      },
    });
  }

  async onReview(client: SecretaryVerificationClient, outcome: 'PENDING' | 'VERIFIED'): Promise<void> {
    const reason = await this.alertService.showPrompt({
      title: outcome === 'VERIFIED' ? 'Accepter après revue' : 'Rouvrir le dossier',
      message: `Indiquez le motif de revue pour ${client.firstname} ${client.lastname} :`,
      inputPlaceholder: 'Motif de la revue',
      confirmButtonText: outcome === 'VERIFIED' ? 'Accepter' : 'Rouvrir',
    });
    if (!reason || !reason.trim()) {
      return;
    }
    this.busyId.set(client.id);
    this.service.review(client.id, outcome, reason.trim()).subscribe({
      next: () => {
        this.busyId.set(null);
        this.alertService.showSuccess(outcome === 'VERIFIED' ? 'Dossier accepté après revue.' : 'Dossier rouvert.');
        this.load();
        this.onHistory(client);
      },
      error: (err) => {
        this.busyId.set(null);
        this.alertService.showError(err?.error?.message || 'Erreur lors de la revue du client.');
      },
    });
  }

  onHistory(client: SecretaryVerificationClient): void {
    this.historyClient.set(client);
    this.service.history(client.id).subscribe({
      next: (rows) => this.historyRows.set(rows ?? []),
      error: () => {
        this.historyRows.set([]);
        this.alertService.showError('Impossible de charger l’historique de vérification.');
      },
    });
  }

  statusLabel(status: SecretaryVerificationStatus): string {
    switch (status) {
      case 'PENDING':
        return 'À vérifier';
      case 'VERIFIED':
        return 'Vérifié';
      case 'REJECTED':
        return 'Rejeté';
      default:
        return 'Non requis';
    }
  }
}
