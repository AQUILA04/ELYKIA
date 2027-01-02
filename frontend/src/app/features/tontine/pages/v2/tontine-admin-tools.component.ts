import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineAdminToolApprovalRow, TontineV2Service, apiMessage } from '../../tontine-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-admin-tools',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Réglages · Double validation GES + ADM"
        title="Outils d'administration"
        subtitle="Les régularisations lourdes exigent un aperçu chiffré, un motif et une double validation entre deux utilisateurs distincts."
        icon="build"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/admin/allocation-migration">Recalcul part société V3</a>
        </div>
      </ely-page-header>

      <section class="tontine-card">
        <h2>Soumettre une demande d'opération lourde</h2>
        <div class="tontine-grid3">
          <label class="tontine-field">
            <span>Type d'outil</span>
            <select class="tontine-input" [(ngModel)]="toolType">
              <option value="COLLECTION_RESET">Remise à zéro / archivage collectes</option>
              <option value="BULK_VOID_COMMERCIAL">Annulation en masse d'un commercial</option>
              <option value="SOCIETY_SHARE_RECOMPUTE">Recalcul global part société V3</option>
            </select>
          </label>
          <label class="tontine-field">
            <span>Portée</span>
            <input class="tontine-input" [(ngModel)]="scopeLabel" placeholder="Ex. COM012 · 01/12 au 04/12" />
          </label>
          <label class="tontine-field">
            <span>Commercial (optionnel)</span>
            <input class="tontine-input tontine-mono" [(ngModel)]="commercialUsername" placeholder="COM012" />
          </label>
        </div>
        <div class="tontine-grid2">
          <label class="tontine-field">
            <span>Aperçu chiffré obligatoire</span>
            <input class="tontine-input" [(ngModel)]="previewSummary" placeholder="Ex. 118 collectes · 148 000 F · 41 membres" />
          </label>
          <label class="tontine-field">
            <span>Motif obligatoire</span>
            <input class="tontine-input" [(ngModel)]="reason" placeholder="Motif conservé dans le journal" />
          </label>
        </div>
        <div class="tontine-actions">
          <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="busy()" (click)="submitRequest()">
            Soumettre pour validation ADM
          </button>
        </div>
      </section>

      <section class="tontine-card">
        <div class="tontine-sec-head">
          <h2>Demandes et historique des exécutions</h2>
        </div>
        @if (loading()) {
          <ely-empty-state title="Chargement de l'historique" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucune demande enregistrée" icon="build" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Outil</th>
                  <th>Portée</th>
                  <th>Aperçu</th>
                  <th>Demandé par</th>
                  <th>État</th>
                  <th>Décision ADM</th>
                </tr>
              </thead>
              <tbody>
                @for (row of pageData().content; track row.id) {
                  <tr>
                    <td class="tontine-mono">{{ row.requestedAt }}</td>
                    <td>{{ row.toolType }}</td>
                    <td>{{ row.scopeLabel }}</td>
                    <td>{{ row.previewSummary }}</td>
                    <td class="tontine-mono">{{ row.requestedBy }}</td>
                    <td><ely-pill [tone]="row.status === 'REQUESTED' ? 'warn' : row.status === 'APPROVED' || row.status === 'EXECUTED' ? 'ok' : 'late'">{{ row.status | statusFr }}</ely-pill></td>
                    <td>
                      @if (row.status === 'REQUESTED') {
                        <div class="tontine-actions">
                          <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="decide(row.id, false)">Refuser</button>
                          <button type="button" class="tontine-btn tontine-btn--sm tontine-btn--primary" [disabled]="busy()" (click)="decide(row.id, true)">Approuver</button>
                        </div>
                      } @else {
                        <span class="tontine-muted">{{ row.approvedBy || '—' }}</span>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <ely-paginator
            [pageIndex]="pageData().page.number"
            [pageSize]="pageData().page.size"
            [totalElements]="pageData().page.totalElements"
            [totalPages]="pageData().page.totalPages"
            (pageChange)="onPageChange($event)"
          />
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineAdminToolsComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineAdminToolApprovalRow>>(emptyElyPage());

  toolType = 'COLLECTION_RESET';
  scopeLabel = '';
  commercialUsername = '';
  previewSummary = '';
  reason = '';

  ngOnInit(): void {
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.adminToolApprovals(undefined, this.page(), this.size()).subscribe({
      next: (data) => {
        this.pageData.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, "Impossible de charger les outils d'administration."));
      },
    });
  }

  submitRequest(): void {
    if (!this.scopeLabel.trim() || !this.previewSummary.trim() || !this.reason.trim()) {
      this.alerts.showWarning("Renseignez la portée, l'aperçu chiffré et le motif.");
      return;
    }
    this.busy.set(true);
    this.api
      .requestAdminToolApproval({
        toolType: this.toolType,
        scopeLabel: this.scopeLabel.trim(),
        commercialUsername: this.commercialUsername.trim() || undefined,
        previewSummary: this.previewSummary.trim(),
        reason: this.reason.trim(),
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.scopeLabel = '';
          this.commercialUsername = '';
          this.previewSummary = '';
          this.reason = '';
          this.alerts.showSuccess('Demande soumise pour double validation ADM.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alerts.showError(apiMessage(err, 'Soumission refusée.'));
        },
      });
  }

  decide(id: number, approve: boolean): void {
    this.busy.set(true);
    this.api
      .decideAdminToolApproval(id, approve, approve ? 'Approuvé (double validation)' : 'Refusé')
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.alerts.showSuccess(approve ? 'Demande approuvée.' : 'Demande refusée.');
          this.load();
        },
        error: (err) => {
          this.busy.set(false);
          this.alerts.showError(apiMessage(err, 'Décision refusée.'));
        },
      });
  }
}
