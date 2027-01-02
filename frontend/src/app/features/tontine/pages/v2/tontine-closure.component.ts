import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ElyEmptyStateComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineClosureCheckReport,
  TontineSessionClosureRow,
  TontineSessionRow,
  TontineV2Service,
  apiMessage,
  downloadBlob,
  fcfa,
} from '../../tontine-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-closure',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, FormsModule, RouterLink, ElyPageHeaderComponent, ElyEmptyStateComponent, ElyPillComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Contrôle · Clôture automatique par agence"
        title="Clôture de session"
        subtitle="La collecte se clôture automatiquement à la date de fin. Cet écran prépare la clôture en lecture seule (7 points de contrôle)."
        icon="event_available"
      >
        <div header-actions class="tontine-actions">
          @if (selectedSessionId(); as sid) {
            <button type="button" class="tontine-btn" (click)="downloadSheetPdf(sid)">Fiche de clôture PDF</button>
          }
        </div>
      </ely-page-header>

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <label class="tontine-field">
            <span>Session</span>
            <select class="tontine-input" [ngModel]="selectedSessionId()" (ngModelChange)="selectSession($event)">
              @for (s of sessions(); track s.id) {
                <option [ngValue]="s.id">{{ s.name }} · {{ s.status | statusFr }} ({{ s.effectiveEndDate }})</option>
              }
            </select>
          </label>
        </div>
      </section>

      @if (loading()) {
        <ely-empty-state title="Calcul des 7 points de contrôle" [loading]="true" icon="hourglass_empty" />
      } @else if (report(); as rep) {
        <section class="tontine-split">
          <div class="tontine-card">
            <div class="tontine-sec-head">
              <h2>Préparation de la clôture ({{ rep.checks.length }} points)</h2>
              <ely-pill [tone]="rep.warningCount === 0 ? 'ok' : 'warn'">
                {{ rep.warningCount === 0 ? 'En ordre' : rep.warningCount + ' point(s) à régler' }}
              </ely-pill>
            </div>
            @for (chk of rep.checks; track chk.code) {
              <div class="tontine-check">
                <div>
                  <span class="tontine-check__title">{{ chk.label }}</span>
                  <span class="tontine-check__detail">{{ chk.detail }}</span>
                </div>
                <div class="tontine-actions">
                  <ely-pill [tone]="chk.severity === 'OK' ? 'ok' : chk.severity === 'WARN' ? 'warn' : 'info'">
                    {{ chk.severity }}
                  </ely-pill>
                  @if (chk.actionRoute) {
                    <a class="tontine-link" [routerLink]="chk.actionRoute">Voir</a>
                  }
                </div>
              </div>
            }
          </div>

          <aside class="tontine-card">
            <h2>Synthèse et actions</h2>
            <dl class="tontine-kv">
              <div class="tontine-kv__row"><dt>Membres</dt><dd>{{ rep.totalMembers }}</dd></div>
              <div class="tontine-kv__row"><dt>Total cotisé</dt><dd>{{ money(rep.totalSavings) }}</dd></div>
              <div class="tontine-kv__row"><dt>Part société V3</dt><dd>{{ money(rep.totalSocietyShare) }}</dd></div>
              <div class="tontine-kv__row"><dt>Épargne détenue figée</dt><dd>{{ money(rep.totalAvailable) }}</dd></div>
              <div class="tontine-kv__row"><dt>Livrés / soldés</dt><dd>{{ rep.deliveredCount }} / {{ rep.settledCount }}</dd></div>
            </dl>

            @if (rep.status === 'ACTIVE') {
              <label class="tontine-field">
                <span>Prolonger la date de fin</span>
                <input class="tontine-input tontine-mono" type="date" [(ngModel)]="extendDate" />
              </label>
              <label class="tontine-field">
                <span>Motif de prolongation</span>
                <input class="tontine-input" [(ngModel)]="extendReason" placeholder="Motif obligatoire" />
              </label>
              <div class="tontine-actions">
                <button type="button" class="tontine-btn" [disabled]="busy()" (click)="extendSession(rep.sessionId)">Prolonger</button>
                <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="busy()" (click)="closeNow(rep.sessionId)">Clôturer maintenant</button>
              </div>
            }

            @if (rep.status === 'CLOSED') {
              <label class="tontine-field">
                <span>Réouverture exceptionnelle (ADM uniquement)</span>
                <input class="tontine-input" [(ngModel)]="reopenReason" placeholder="Motif obligatoire" />
              </label>
              <label class="tontine-actions">
                <input type="checkbox" [(ngModel)]="confirmAfterDeliveries" />
                <span class="tontine-muted">Confirmer même si une remise a déjà eu lieu</span>
              </label>
              <button type="button" class="tontine-btn tontine-btn--danger" [disabled]="busy()" (click)="reopenSession(rep.sessionId)">
                Rouvrir la session
              </button>
            }
          </aside>
        </section>

        @if (history().length > 0) {
          <section class="tontine-card">
            <h2>Historique de clôture</h2>
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Action</th>
                    <th>Mode</th>
                    <th>Acteur</th>
                    <th class="tontine-num">Épargne figée</th>
                    <th>Motif</th>
                  </tr>
                </thead>
                <tbody>
                  @for (h of history(); track h.id) {
                    <tr>
                      <td class="tontine-mono">{{ h.performedAt }}</td>
                      <td><ely-pill tone="primary">{{ h.action }}</ely-pill></td>
                      <td>{{ h.automatic ? 'Automatique' : 'Manuel' }}</td>
                      <td class="tontine-mono">{{ h.performedBy }}</td>
                      <td class="tontine-num">{{ money(h.totalAvailable) }}</td>
                      <td>{{ h.reason || '—' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </section>
        }
      }
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineClosureComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly sessions = signal<TontineSessionRow[]>([]);
  readonly selectedSessionId = signal<number | null>(null);
  readonly report = signal<TontineClosureCheckReport | null>(null);
  readonly history = signal<TontineSessionClosureRow[]>([]);

  extendDate = '';
  extendReason = '';
  reopenReason = '';
  confirmAfterDeliveries = false;

  ngOnInit(): void {
    const qpSid = this.route.snapshot.queryParamMap.get('sessionId');
    this.api.sessions({ page: 0, size: 50 }).subscribe({
      next: (page) => {
        this.sessions.set(page.content);
        const initialId = qpSid ? Number(qpSid) : page.content[0]?.id ?? null;
        if (initialId) {
          this.selectSession(initialId);
        } else {
          this.loading.set(false);
        }
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger les sessions.'));
      },
    });
  }

  selectSession(sessionId: number): void {
    this.selectedSessionId.set(sessionId);
    this.loading.set(true);
    this.api.closeChecks(sessionId).subscribe({
      next: (rep) => {
        this.report.set(rep);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de calculer les contrôles de clôture.'));
      },
    });
    this.api.closureHistory(sessionId).subscribe({
      next: (rows) => this.history.set(rows),
    });
  }

  extendSession(sessionId: number): void {
    if (!this.extendDate || !this.extendReason.trim()) {
      this.alerts.showWarning('Renseignez la nouvelle date de fin et le motif de prolongation.');
      return;
    }
    this.busy.set(true);
    this.api.extendSession(sessionId, this.extendDate, this.extendReason.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.extendReason = '';
        this.alerts.showSuccess('Date de fin de session prolongée.');
        this.selectSession(sessionId);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Prolongation refusée.'));
      },
    });
  }

  closeNow(sessionId: number): void {
    this.busy.set(true);
    this.api.closeSession(sessionId, 'Clôture manuelle back-office').subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Collecte de la session clôturée.');
        this.selectSession(sessionId);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Clôture refusée.'));
      },
    });
  }

  reopenSession(sessionId: number): void {
    if (!this.reopenReason.trim()) {
      this.alerts.showWarning('Indiquez un motif obligatoire pour la réouverture.');
      return;
    }
    this.busy.set(true);
    this.api.reopenSession(sessionId, this.reopenReason.trim(), this.confirmAfterDeliveries).subscribe({
      next: () => {
        this.busy.set(false);
        this.reopenReason = '';
        this.alerts.showSuccess('Session rouverte par décision motivée.');
        this.selectSession(sessionId);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Réouverture refusée.'));
      },
    });
  }

  downloadSheetPdf(sessionId: number): void {
    this.api.closureSheetPdf(sessionId).subscribe({
      next: (blob) => downloadBlob(blob, `fiche-cloture-tontine-${sessionId}.pdf`),
      error: (err) => this.alerts.showError(apiMessage(err, 'Téléchargement de la fiche PDF impossible.')),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }
}
