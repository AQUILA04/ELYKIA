import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { saveAs } from 'file-saver';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineControlReport,
  TontineControlRow,
  TontinePackLife,
  TontinePackV2Service,
} from '../../services/tontine-pack-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

const STATUS_LABELS: Record<string, string> = {
  PENDING: 'En attente',
  ACKNOWLEDGED: 'Prise en charge',
  REJECTED: 'Refusée',
  NOT_REQUIRED: 'Sans objet',
};

/** Inscriptions au contrôle (RG-47) et vie d'un pack. Ni coût ni marge. */
@Component({
  selector: 'app-tontine-packs-control',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, CommonModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-control">
      <ely-page-header surtitle="TONTINE · PACKS" title="Inscriptions au contrôle"
        subtitle="Prise en charge, inscriptions tardives, écarts de carnet et vie des packs." icon="fact_check">
        <div header-actions class="tp-actions">
          <a class="tp-btn" routerLink="/tontine/packs/dashboard">Bilan</a>
          <a class="tp-btn" routerLink="/tontine/enrolments">Prises en charge</a>
          <button type="button" class="tp-btn" data-testid="e2e-control-excel" (click)="exportCsv()">Excel (CSV)</button>
          <button type="button" class="tp-btn" data-testid="e2e-control-pdf" (click)="print()">PDF (imprimer)</button>
        </div>
      </ely-page-header>

      @if (report(); as r) {
        <section class="tontine-kpis">
          <ely-kpi-card label="En attente" [value]="'' + r.pending" icon="hourglass_empty" />
          <ely-kpi-card label="Prises en charge" [value]="'' + r.acknowledged" icon="task_alt" />
          <ely-kpi-card label="Refusées" [value]="'' + r.rejected" icon="cancel" />
          <ely-kpi-card label="Après clôture" [value]="'' + r.late" icon="schedule" />
          <ely-kpi-card label="Délai moyen (h)"
            [value]="r.averageConfirmationDelayHours == null ? '—' : '' + (r.averageConfirmationDelayHours | number:'1.0-0')"
            icon="timer" />
        </section>

        <p class="tp-muted">
          Packs par membre :
          @for (entry of packsPerMember(); track entry[0]) {
            <span>{{ entry[0] === '0' ? 'formule libre' : entry[0] + ' pack(s)' }} : {{ entry[1] }} · </span>
          }
        </p>

        <section class="tontine-card">
          <ely-data-table>
            <table class="ely-table">
              <thead>
                <tr><th>Client</th><th>Commercial</th><th>Inscrit par</th><th>Date</th><th>Statut</th><th>Délai (h)</th><th>Écarts</th><th>Packs</th></tr>
              </thead>
              <tbody>
                @for (row of r.rows; track row.memberId) {
                  <tr>
                    <td><a [routerLink]="['/tontine/members', row.memberId]">{{ row.clientName }}</a></td>
                    <td>{{ row.commercialUsername ?? '—' }}</td>
                    <td>{{ row.enrolledBy ?? '—' }}</td>
                    <td class="tp-mono">{{ row.registrationDate | date:'dd/MM/yyyy' }}{{ row.late ? ' · tardive' : '' }}</td>
                    <td>{{ statusLabel(row) }}@if (row.rejectedReason) { <div class="tp-muted">{{ row.rejectedReason }}</div> }</td>
                    <td class="tp-mono">{{ row.confirmationDelayHours ?? '—' }}</td>
                    <td class="tp-mono">{{ row.carnetGaps }}</td>
                    <td class="tp-mono">{{ row.packCount }}</td>
                  </tr>
                } @empty {
                  <tr><td colspan="8" class="tp-muted">Aucune inscription au contrôle sur la session active.</td></tr>
                }
              </tbody>
            </table>
          </ely-data-table>
        </section>
      }

      @if (packs().length) {
        <section class="tontine-card">
          <label class="tp-muted" for="life-pack">Vie d'un pack</label>
          <select id="life-pack" data-testid="e2e-control-pack" (change)="loadLife($any($event.target).value)">
            <option value="">Choisir un pack</option>
            @for (p of packs(); track p.packId) { <option [value]="p.packId">{{ p.name }}</option> }
          </select>

          @if (life(); as l) {
            <table class="ely-table">
              <thead><tr><th>Édition</th><th>Session</th><th>Statut</th><th>Inscrits / Quota</th></tr></thead>
              <tbody>
                @for (e of l.editions; track e.packId) {
                  <tr><td>{{ e.name }}</td><td class="tp-mono">{{ e.sessionId }}</td><td>{{ e.status | statusFr }}</td>
                    <td class="tp-mono">{{ e.enrolledCount }} / {{ e.quota ?? '∞' }}</td></tr>
                }
              </tbody>
            </table>
            @for (h of l.history; track $index) {
              <p class="tp-muted">{{ h.occurredAt | date:'dd/MM/yyyy HH:mm' }} · {{ h.action }} · {{ h.actor }}{{ h.reason ? ' · ' + h.reason : '' }}</p>
            }
          }
        </section>
      }
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .tp-actions { display: flex; gap: 10px; flex-wrap: wrap; }
      .tp-btn {
        padding: 7px 12px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card); color: var(--ely-text); font-weight: 600; font-size: 12px;
        text-decoration: none; cursor: pointer;
      }
      .tp-mono { font-family: var(--ely-font-mono); }
      .tp-muted { font-size: 12px; color: var(--ely-text-muted); }
      @media print { .tp-actions, select { display: none; } }
    `,
  ],
})
export class TontinePacksControlComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly report = signal<TontineControlReport | null>(null);
  readonly packs = signal<Array<{ packId: number; name: string }>>([]);
  readonly life = signal<TontinePackLife | null>(null);

  ngOnInit(): void {
    this.service.getDashboard().subscribe({
      next: (d) => {
        this.packs.set(d.packs);
        if (!d.sessionId) return;
        this.service.getControlReport(d.sessionId).subscribe({
          next: (r) => this.report.set(r),
          error: () => this.alerts.showError('Impossible de charger les inscriptions au contrôle.'),
        });
      },
      error: () => this.alerts.showError('Impossible de charger la session des packs.'),
    });
  }

  packsPerMember(): Array<[string, number]> {
    return Object.entries(this.report()?.packsPerMember ?? {});
  }

  statusLabel(row: TontineControlRow): string {
    return STATUS_LABELS[row.status] ?? row.status;
  }

  loadLife(packId: string): void {
    this.life.set(null);
    if (!packId) return;
    this.service.getPackLife(Number(packId)).subscribe({
      next: (l) => this.life.set(l),
      error: () => this.alerts.showError("Impossible de charger la vie du pack."),
    });
  }

  /** CSV séparé par « ; » avec BOM : Excel l'ouvre directement. */
  toCsv(rows: TontineControlRow[]): string {
    const cell = (value: unknown): string => {
      let text = value == null ? '' : String(value);
      // Une cellule commençant par = + - @ serait évaluée comme une formule.
      if (/^[=+\-@]/.test(text)) text = `'${text}`;
      return `"${text.replace(/"/g, '""')}"`;
    };
    const header = ['Client', 'Commercial', 'Inscrit par', 'Date', 'Statut', 'Tardive', 'Délai (h)', 'Motif', 'Écarts', 'Packs'];
    const lines = rows.map((r) => [
      r.clientName, r.commercialUsername, r.enrolledBy, r.registrationDate?.slice(0, 10), this.statusLabel(r),
      r.late ? 'oui' : 'non', r.confirmationDelayHours, r.rejectedReason, r.carnetGaps, r.packCount,
    ]);
    return '﻿' + [header, ...lines].map((line) => line.map(cell).join(';')).join('\r\n');
  }

  exportCsv(): void {
    saveAs(new Blob([this.toCsv(this.report()?.rows ?? [])], { type: 'text/csv;charset=utf-8' }), 'inscriptions-au-controle.csv');
  }

  print(): void {
    window.print();
  }
}
