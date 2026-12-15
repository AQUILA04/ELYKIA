import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { Agency, GestionService } from '@features/gestion/service/gestion.service';
import { ClientArchivePreview, ClientService } from '../service/client.service';

/**
 * PU-06 — Archivage des clients dormants d'une agence : prévisualisation, téléchargement de la liste
 * puis confirmation. Seuls les dormants sans opération en cours sont archivés (RG-33, RG-35).
 */
@Component({
  selector: 'app-client-archive',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent],
  template: `
    <div class="ca-page" data-testid="e2e-client-archive">
      <ely-page-header
        surtitle="CLIENTS"
        title="Archivage des dormants"
        subtitle="Choisissez une agence, vérifiez la liste, téléchargez-la puis confirmez l'archivage. Les clients avec une opération en cours restent protégés."
        icon="archive"
      >
        <div header-actions class="ca-actions">
          <a class="ca-btn" routerLink="/client/list">Retour aux clients</a>
        </div>
      </ely-page-header>

      <section class="ca-card">
        <div class="ca-toolbar">
          <label class="ca-field">
            <span>Agence</span>
            <select class="ca-input" [ngModel]="agencyId()" (ngModelChange)="onAgencyChange($event)" data-testid="e2e-ca-agency">
              <option [ngValue]="null">Sélectionner une agence…</option>
              @for (agency of agencies(); track agency.id) {
                <option [ngValue]="agency.id">{{ agency.name }}</option>
              }
            </select>
          </label>
          <button type="button" class="ca-btn ca-btn--primary" [disabled]="!agencyId() || loading()" (click)="loadPreview()" data-testid="e2e-ca-preview">
            {{ loading() ? 'Chargement…' : 'Prévisualiser' }}
          </button>
        </div>
      </section>

      @if (preview(); as p) {
        <section class="ca-kpis">
          <ely-kpi-card label="Clients dormants" [value]="'' + p.dormantCount" icon="schedule" />
          <ely-kpi-card label="Archivables" [value]="'' + p.archivableCount" icon="archive" />
          <ely-kpi-card label="Protégés (opération en cours)" [value]="'' + p.protectedByOngoingOpsCount" icon="shield" />
        </section>

        <section class="ca-card">
          <div class="ca-toolbar">
            <button type="button" class="ca-btn" [disabled]="downloading()" (click)="download()" data-testid="e2e-ca-download">
              {{ downloading() ? 'Téléchargement…' : 'Télécharger la liste (CSV)' }}
            </button>
            <button type="button" class="ca-btn ca-btn--warn" [disabled]="p.archivableCount === 0 || archiving()" (click)="confirmArchive()" data-testid="e2e-ca-archive">
              {{ archiving() ? 'Archivage…' : 'Archiver ' + p.archivableCount + ' client(s)' }}
            </button>
          </div>
          <ely-data-table>
            <table class="ely-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Client</th>
                  <th>Téléphone</th>
                  <th>Commercial</th>
                  <th>Situation</th>
                </tr>
              </thead>
              <tbody>
                @for (item of p.items; track item.clientId) {
                  <tr>
                    <td class="ca-mono">{{ item.code || '—' }}</td>
                    <td><strong>{{ item.fullName }}</strong></td>
                    <td class="ca-mono">{{ item.phone || '—' }}</td>
                    <td>{{ item.commercialUsername || '—' }}</td>
                    <td>
                      @if (item.archivable) {
                        <span class="ca-ok">Archivable</span>
                      } @else {
                        <span class="ca-warn">{{ item.blockers.join(' · ') }}</span>
                      }
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="5" class="ca-muted">Aucun client dormant dans cette agence.</td></tr>
                }
              </tbody>
            </table>
          </ely-data-table>
        </section>
      }
    </div>
  `,
  styles: [`
    .ca-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
    .ca-kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 14px; }
    .ca-card {
      border: 1px solid var(--ely-border);
      border-radius: var(--ely-radius-md);
      background: var(--ely-surface-card);
      padding: 18px;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .ca-toolbar { display: flex; gap: 12px; align-items: flex-end; flex-wrap: wrap; }
    .ca-actions { display: flex; gap: 10px; }
    .ca-field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); min-width: 260px; }
    .ca-input {
      padding: 8px 10px;
      border: 1px solid var(--ely-border-strong);
      border-radius: var(--ely-radius-sm);
      background: var(--ely-surface-card);
      color: var(--ely-text);
      font-size: 13px;
    }
    .ca-btn {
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
    .ca-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
    .ca-btn--warn { background: var(--ely-status-warn-bg); border-color: var(--ely-status-warn); color: var(--ely-status-warn); }
    .ca-btn:disabled { opacity: 0.55; cursor: not-allowed; }
    .ca-mono { font-family: var(--ely-font-mono); }
    .ca-muted { color: var(--ely-text-muted); font-size: 13px; }
    .ca-ok { color: var(--ely-status-ok); font-weight: 600; }
    .ca-warn { color: var(--ely-status-warn); font-weight: 600; }
  `],
})
export class ClientArchiveComponent implements OnInit {
  private readonly clientService = inject(ClientService);
  private readonly gestionService = inject(GestionService);
  private readonly alerts = inject(AlertService);

  readonly agencies = signal<Agency[]>([]);
  readonly agencyId = signal<number | null>(null);
  readonly preview = signal<ClientArchivePreview | null>(null);
  readonly loading = signal(false);
  readonly downloading = signal(false);
  readonly archiving = signal(false);
  private previewToken = 0;

  ngOnInit(): void {
    this.gestionService.getAllAgencies().subscribe({
      next: (agencies) => this.agencies.set(agencies),
      error: () => this.alerts.showWarning('Impossible de charger la liste des agences.'),
    });
  }

  onAgencyChange(agencyId: number | null): void {
    this.previewToken++;
    this.agencyId.set(agencyId);
    this.preview.set(null);
  }

  loadPreview(): void {
    const agencyId = this.agencyId();
    if (!agencyId) {
      return;
    }
    const token = ++this.previewToken;
    this.loading.set(true);
    this.clientService.getArchivePreview(agencyId).subscribe({
      next: (p) => {
        if (token !== this.previewToken || this.agencyId() !== agencyId) {
          return;
        }
        this.preview.set(p);
        this.loading.set(false);
      },
      error: () => {
        if (token !== this.previewToken) {
          return;
        }
        this.loading.set(false);
        this.alerts.showError("Impossible de charger la prévisualisation de l'archivage.");
      },
    });
  }

  download(): void {
    const agencyId = this.agencyId();
    if (!agencyId) {
      return;
    }
    this.downloading.set(true);
    this.clientService.exportArchivePreview(agencyId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `clients-dormants-agence-${agencyId}.csv`;
        link.style.display = 'none';
        document.body.appendChild(link);
        link.click();
        window.setTimeout(() => {
          URL.revokeObjectURL(url);
          link.remove();
        }, 1000);
        this.downloading.set(false);
      },
      error: () => {
        this.downloading.set(false);
        this.alerts.showError('Impossible de télécharger la liste.');
      },
    });
  }

  async confirmArchive(): Promise<void> {
    if (this.archiving()) {
      return;
    }
    const agencyId = this.agencyId();
    const p = this.preview();
    if (!agencyId || !p || p.agencyId !== agencyId || p.archivableCount === 0) {
      return;
    }
    this.archiving.set(true);
    const confirmed = await this.alerts.showConfirmation(
      "Confirmer l'archivage",
      `${p.archivableCount} client(s) dormant(s) seront archivés. ${p.protectedByOngoingOpsCount} client(s) avec une opération en cours resteront dormants. Avez-vous téléchargé la liste ?`,
      'Archiver',
      'Annuler',
      'danger',
    );
    if (!confirmed) {
      this.archiving.set(false);
      return;
    }
    this.clientService.archiveAgencyDormants(agencyId).subscribe({
      next: (result) => {
        this.archiving.set(false);
        this.alerts.showSuccess(
          `${result.archivedCount} client(s) archivé(s), ${result.skippedWithOngoingOperationsCount} protégé(s).`,
        );
        this.loadPreview();
      },
      error: () => {
        this.archiving.set(false);
        this.alerts.showError("L'archivage a échoué.");
      },
    });
  }
}
