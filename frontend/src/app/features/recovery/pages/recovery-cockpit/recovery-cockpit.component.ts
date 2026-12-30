import { CommonModule, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryHubApiService } from '../../services/recovery-hub-api.service';
import {
  AgingSummaryView,
  PendingBalanceView,
  PreDelinquencyItemView,
  RiskMatrixView,
} from '../../models/recovery.models';

@Component({
  selector: 'app-recovery-cockpit',
  standalone: true,
  imports: [CommonModule, RouterLink, DecimalPipe],
  styleUrls: ['../../styles/_recovery-hub.scss'],
  template: `
    <div class="recovery-page">
      <div class="breadcrumb-bar">
        <div>
          <a routerLink="/home">Tableau de bord</a> / <span>Recouvrement terrain</span>
        </div>
        <span>Actualisé : {{ lastUpdated() }}</span>
      </div>

      <section class="page-header-card">
        <div class="header-top">
          <span class="header-surtitle">Ventes &amp; Recouvrement · Hub Chef de recouvrement</span>
        </div>
        <div class="header-main">
          <div>
            <h1 class="page-title">Cockpit Recouvrement</h1>
            <p class="page-subtitle">
              Balance âgée, pré-recouvrement préventif, matrice de risque territorial et accès directs au terrain.
            </p>
          </div>
          <div class="header-actions">
            <a class="btn-secondary" routerLink="/report/daily/recovery">Board mensuel</a>
            <button type="button" class="btn-primary" (click)="load()" [disabled]="loading()">
              {{ loading() ? 'Chargement…' : 'Actualiser' }}
            </button>
          </div>
        </div>
      </section>

      <div class="quick-links">
        <a class="btn-secondary" routerLink="/recovery/tours">Mes tournées (Plan du jour)</a>
        <a class="btn-secondary" routerLink="/recovery/promises">Agenda promesses (PTP)</a>
        <a class="btn-secondary" routerLink="/recovery/cases">Dossiers &amp; Contentieux</a>
        <a class="btn-secondary" routerLink="/recovery/remittances">Ma caisse &amp; Remises</a>
        <a class="btn-secondary" routerLink="/carnet-ecarts">Mes écarts de carnet</a>
      </div>

      <section class="kpi-strip">
        <article class="kpi-card kpi-danger">
          <div class="kpi-label">Retards délai (encours)</div>
          <div class="kpi-value">{{ aging()?.totalRemainingAmount ?? 0 | number:'1.0-0' }} F</div>
          <div class="kpi-sub">{{ aging()?.totalCreditsCount ?? 0 }} dossier(s) échu(s)</div>
        </article>
        <article class="kpi-card kpi-warning">
          <div class="kpi-label">Pré-recouvrement (≤ 10 j)</div>
          <div class="kpi-value">{{ preDelinquency().length }}</div>
          <div class="kpi-sub">Dossiers à risque avant échéance</div>
        </article>
        <article class="kpi-card kpi-accent">
          <div class="kpi-label">Cash en main à remettre</div>
          <div class="kpi-value">{{ pendingBalance()?.totalCashInHand ?? 0 | number:'1.0-0' }} F</div>
          <div class="kpi-sub">{{ pendingBalance()?.operationsCount ?? 0 }} encaissement(s) non remis</div>
        </article>
        <article class="kpi-card kpi-success">
          <div class="kpi-label">Commerciaux suivis</div>
          <div class="kpi-value">{{ riskMatrix()?.byCommercial?.length ?? 0 }}</div>
          <div class="kpi-sub">{{ riskMatrix()?.byQuarter?.length ?? 0 }} localité(s) en retard</div>
        </article>
      </section>

      <div class="toolbar">
        <div class="tab-bar">
          <button type="button" class="btn-tab" [class.active]="activeTab() === 'aging'" (click)="activeTab.set('aging')">
            Balance âgée
          </button>
          <button type="button" class="btn-tab" [class.active]="activeTab() === 'pre'" (click)="activeTab.set('pre')">
            Pré-recouvrement ({{ preDelinquency().length }})
          </button>
          <button type="button" class="btn-tab" [class.active]="activeTab() === 'risk'" (click)="activeTab.set('risk')">
            Risque par commercial &amp; localité
          </button>
        </div>
      </div>

      @if (activeTab() === 'aging') {
        <section class="panel-card">
          <h2>Balance âgée des retards délai</h2>
          @if (aging()?.buckets?.length) {
            <div class="aging-bars">
              @for (b of aging()!.buckets; track b.code) {
                <div class="aging-row">
                  <strong>{{ b.label }}</strong>
                  <div class="aging-track">
                    <div class="aging-fill" [style.width.%]="b.sharePercent"></div>
                  </div>
                  <span>{{ b.remainingAmount | number:'1.0-0' }} F ({{ b.creditsCount }} · {{ b.sharePercent }}%)</span>
                </div>
              }
            </div>
          } @else {
            <div class="empty-state">Aucun crédit en retard de délai.</div>
          }
        </section>
      }

      @if (activeTab() === 'pre') {
        <section class="panel-card">
          <h2>Pré-recouvrement — Dossiers à risque avant échéance (actions préventives uniquement)</h2>
          @if (preDelinquency().length) {
            <table class="data-table">
              <thead>
                <tr>
                  <th>Référence</th>
                  <th>Client</th>
                  <th>Localité</th>
                  <th>Commercial</th>
                  <th>Échéance</th>
                  <th>Restant</th>
                  <th>Alerte</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (item of preDelinquency(); track item.creditId) {
                  <tr>
                    <td>
                      <a [routerLink]="['/credit/details', item.creditId]">
                        <strong>{{ item.reference }}</strong>
                      </a>
                    </td>
                    <td>{{ item.clientName }}</td>
                    <td>{{ item.quarter || '—' }}</td>
                    <td>{{ item.commercialUsername }}</td>
                    <td>{{ item.expectedEndDate }} (J-{{ item.daysToDue }})</td>
                    <td>{{ item.remainingAmount | number:'1.0-0' }} F</td>
                    <td><span class="badge badge-warning">{{ item.riskReason }}</span></td>
                    <td>
                      <a
                        class="btn-secondary"
                        [routerLink]="['/recovery/promises']"
                        [queryParams]="{ creditId: item.creditId }"
                      >
                        Relancer / Promesse
                      </a>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <div class="empty-state">Aucun dossier en pré-recouvrement sur les 10 prochains jours.</div>
          }
        </section>
      }

      @if (activeTab() === 'risk') {
        <section class="panel-card">
          <h2>Risque par commercial</h2>
          @if (riskMatrix()?.byCommercial?.length) {
            <table class="data-table">
              <thead>
                <tr>
                  <th>Commercial</th>
                  <th>Crédits en retard</th>
                  <th>Encours retard</th>
                  <th>Écarts carnet ouverts</th>
                  <th>Promesses cassées</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                @for (row of riskMatrix()!.byCommercial; track row.key) {
                  <tr>
                    <td><strong>{{ row.label }}</strong></td>
                    <td>{{ row.lateCreditsCount }}</td>
                    <td>{{ row.lateRemainingAmount | number:'1.0-0' }} F</td>
                    <td>{{ row.pendingEcartsCount }}</td>
                    <td>{{ row.brokenPromisesCount }}</td>
                    <td>
                      <a
                        class="btn-secondary"
                        [routerLink]="['/recovery/tours']"
                        [queryParams]="{ commercial: row.key }"
                      >
                        Planifier tournée
                      </a>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <div class="empty-state">Aucune donnée de risque par commercial.</div>
          }
        </section>

        <section class="panel-card">
          <h2>Risque par localité</h2>
          @if (riskMatrix()?.byQuarter?.length) {
            <table class="data-table">
              <thead>
                <tr>
                  <th>Localité</th>
                  <th>Crédits en retard</th>
                  <th>Encours retard</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                @for (row of riskMatrix()!.byQuarter; track row.key) {
                  <tr>
                    <td><strong>{{ row.label }}</strong></td>
                    <td>{{ row.lateCreditsCount }}</td>
                    <td>{{ row.lateRemainingAmount | number:'1.0-0' }} F</td>
                    <td>
                      <a
                        class="btn-secondary"
                        [routerLink]="['/recovery/tours']"
                        [queryParams]="{ quarter: row.key }"
                      >
                        Planifier zone
                      </a>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <div class="empty-state">Aucune donnée de risque par localité.</div>
          }
        </section>
      }
    </div>
  `,
})
export class RecoveryCockpitComponent implements OnInit {
  private readonly api = inject(RecoveryHubApiService);
  private readonly alert = inject(AlertService);

  readonly loading = signal(false);
  readonly activeTab = signal<'aging' | 'pre' | 'risk'>('aging');
  readonly lastUpdated = signal('');
  readonly aging = signal<AgingSummaryView | null>(null);
  readonly preDelinquency = signal<PreDelinquencyItemView[]>([]);
  readonly riskMatrix = signal<RiskMatrixView | null>(null);
  readonly pendingBalance = signal<PendingBalanceView | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    forkJoin({
      aging: this.api.getAging().pipe(catchError(() => of(null))),
      pre: this.api.getPreDelinquency().pipe(catchError(() => of([]))),
      risk: this.api.getRiskMatrix().pipe(catchError(() => of(null))),
      balance: this.api.getPendingBalance().pipe(catchError(() => of(null))),
    }).subscribe({
      next: (res) => {
        this.aging.set(res.aging);
        this.preDelinquency.set(res.pre);
        this.riskMatrix.set(res.risk);
        this.pendingBalance.set(res.balance);
        this.lastUpdated.set(new Date().toLocaleTimeString('fr-FR'));
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alert.showError('Impossible de charger le cockpit recouvrement.');
      },
    });
  }
}
