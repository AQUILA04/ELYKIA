import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsService } from 'ngx-permissions';
import { Observable } from 'rxjs';
import { ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { apiMessage } from '../../tontine-v2.service';
import { RmEnrolmentRow, TontineRmEnrolmentService } from '../../services/tontine-rm-enrolment.service';

@Component({
  selector: 'app-tontine-enrolments',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="À traiter · Tontine"
        title="Prises en charge"
        subtitle="Inscriptions faites par le chef de recouvrement. Tant qu'une inscription attend, la commande et la remise sont bloquées ; les cotisations continuent."
        icon="how_to_reg"
      />

      @if (isManager()) {
        <section class="tontine-card">
          <label class="tontine-field">
            <span>
              <input type="checkbox" [checked]="directAcceptance()" (change)="toggleDirectAcceptance()"
                data-testid="e2e-tontine-rm-direct-acceptance" />
              Acceptation directe : les inscriptions du chef de recouvrement n'attendent pas le commercial.
            </span>
          </label>
        </section>
      }

      <section class="tontine-card">
        @if (rows().length === 0) {
          <ely-empty-state title="Aucune inscription en attente" />
        }
        @for (row of rows(); track row.memberId) {
          <div class="enrolment" data-testid="e2e-tontine-enrolment-row">
            <div>
              <strong>{{ row.clientName }}</strong> · {{ row.sessionName }} · mise {{ row.dailyStake }} F CFA
              <div class="tontine-muted">
                Inscrit par {{ row.enrolledBy || '—' }} · commercial {{ row.commercialUsername || '—' }}
                @if (row.lateEnrolment) { · après la clôture }
              </div>
              @if (row.status === 'REJECTED') {
                <div class="tontine-muted">Refusée : {{ row.rejectedReason }}</div>
              }
            </div>
            <div class="tontine-actions">
              @if (row.status === 'PENDING' || isManager()) {
                <button type="button" class="tontine-btn tontine-btn--primary" (click)="takeCharge(row)">Prendre en charge</button>
              }
              @if (row.status === 'PENDING') {
                <input class="tontine-input" placeholder="Motif du refus" [(ngModel)]="reasons[row.memberId]" />
                <button type="button" class="tontine-btn" (click)="reject(row)">Refuser</button>
              }
              @if (isManager()) {
                <input class="tontine-input" placeholder="Nouveau commercial" [(ngModel)]="commercials[row.memberId]" />
                <button type="button" class="tontine-btn" (click)="reassign(row)">Réattribuer</button>
                <button type="button" class="tontine-btn" (click)="cancel(row)">Annuler l'inscription</button>
              }
            </div>
          </div>
        }
      </section>
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .enrolment {
        display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap;
        padding: 10px 0; border-bottom: 1px solid var(--ely-border); font-size: 13px;
      }
    `,
  ],
})
export class TontineEnrolmentsComponent implements OnInit {
  private readonly api = inject(TontineRmEnrolmentService);
  private readonly alerts = inject(AlertService);
  private readonly permissions = inject(NgxPermissionsService);

  readonly rows = signal<RmEnrolmentRow[]>([]);
  readonly directAcceptance = signal(false);
  reasons: Record<number, string> = {};
  commercials: Record<number, string> = {};

  isManager(): boolean {
    const granted = this.permissions.getPermissions();
    return !!(granted['ROLE_TONTINE_RM_MANAGE'] || granted['ROLE_ADMIN']);
  }

  ngOnInit(): void {
    this.load();
    this.api.directAcceptance().subscribe({ next: (value) => this.directAcceptance.set(value) });
  }

  load(): void {
    this.api.pending().subscribe({
      next: (rows) => this.rows.set(rows),
      error: (err) => this.alerts.showError(apiMessage(err, 'Les inscriptions en attente ne sont pas disponibles.')),
    });
  }

  toggleDirectAcceptance(): void {
    const next = !this.directAcceptance();
    this.api.setDirectAcceptance(next).subscribe({
      next: () => this.directAcceptance.set(next),
      error: (err) => this.alerts.showError(apiMessage(err, "Le réglage n'a pas été enregistré.")),
    });
  }

  takeCharge(row: RmEnrolmentRow): void {
    this.run(this.api.takeCharge(row.memberId), 'Inscription prise en charge.');
  }

  reject(row: RmEnrolmentRow): void {
    const reason = this.reasons[row.memberId]?.trim();
    if (!reason) {
      this.alerts.showWarning('Indiquez le motif du refus.');
      return;
    }
    this.run(this.api.reject(row.memberId, reason), 'Inscription refusée : le gestionnaire va la traiter.');
  }

  reassign(row: RmEnrolmentRow): void {
    const commercial = this.commercials[row.memberId]?.trim();
    if (!commercial) {
      this.alerts.showWarning("Indiquez l'identifiant du nouveau commercial.");
      return;
    }
    this.run(this.api.reassign(row.memberId, commercial), 'Inscription réattribuée.');
  }

  cancel(row: RmEnrolmentRow): void {
    this.run(this.api.cancel(row.memberId), 'Inscription annulée.');
  }

  private run(action: Observable<unknown>, success: string): void {
    action.subscribe({
      next: () => {
        this.alerts.showSuccess(success);
        this.load();
      },
      error: (err) => this.alerts.showError(apiMessage(err, "L'action n'a pas été enregistrée.")),
    });
  }
}
