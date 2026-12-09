import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  ElyAttentionItem,
  ElyAttentionListComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineDashboardView, TontineV2Service, apiMessage, fcfa } from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-overview',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyAttentionListComponent,
    ElyEmptyStateComponent,
    ElyPillComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Tontine · Pilotage"
        title="Vue d'ensemble"
        subtitle="Les montants sont recalculés à partir des collectes : ils ne se saisissent pas."
        icon="dashboard"
      >
        <div header-actions class="tontine-actions">
          <ely-segmented
            [options]="periodOptions"
            [value]="period()"
            ariaLabel="Période"
            (valueChange)="changePeriod($event)"
          />
          <a class="tontine-btn tontine-btn--primary" routerLink="/tontine/collections/new">Saisir une collecte</a>
          <a class="tontine-btn" routerLink="/tontine/closure">Préparation clôture</a>
        </div>
      </ely-page-header>

      @if (loading()) {
        <ely-empty-state title="Chargement du pilotage Tontine" [loading]="true" icon="hourglass_empty" />
      } @else if (board(); as view) {
        @if (view.focusedSessionName) {
          <section class="tontine-band" aria-label="Session en cours">
            <strong>{{ view.focusedSessionName }}</strong>
            <ely-pill [tone]="statusTone(view.focusedSessionStatus)">{{ statusLabel(view.focusedSessionStatus) }}</ely-pill>
            @if (view.focusedSessionEndDate) {
              <span>
                Fin de collecte : <span class="tontine-mono">{{ view.focusedSessionEndDate }}</span>
                @if (view.focusedSessionAutoClose) {
                  · clôture <strong>automatique</strong>
                }
                @if (view.daysUntilClosure !== null && view.daysUntilClosure >= 0) {
                  (dans {{ view.daysUntilClosure }} j)
                }
              </span>
            }
            <a class="tontine-link tontine-band__spacer" routerLink="/tontine/closure">Préparation de la clôture</a>
          </section>
        }

        <section class="tontine-kpis" aria-label="Indicateurs clés">
          <ely-kpi-card
            label="Épargne détenue"
            [value]="money(view.heldSavings)"
            [subtext]="view.activeMembersCount + ' membres actifs · argent des clients'"
            tone="primary"
          />
          <ely-kpi-card
            label="Part société acquise"
            [value]="money(view.acquiredSocietyShare)"
            [subtext]="'Règle V3 · ' + view.pendingSocietyShareCount + ' membre(s) à valider'"
            tone="accent"
          />
          <ely-kpi-card
            label="Couverture marchandise"
            [value]="view.merchandiseCoverageRate + ' %'"
            [subtext]="'Stock continu : ' + view.stockCoverageRate + ' % des commandes'"
            [tone]="view.merchandiseCoverageRate >= 80 ? 'ok' : 'warn'"
          />
          <ely-kpi-card
            label="Taux de collecte"
            [value]="view.collectionRate + ' %'"
            [subtext]="view.dormantMembersCount + ' dormant(s) > ' + view.dormantThresholdDays + ' j · carnets ' + view.carnetCoverageRate + ' %'"
            [tone]="view.dormantMembersCount > 0 ? 'warn' : 'ok'"
          />
        </section>

        <ely-attention-list [items]="attentionItems()" title="Points d'attention" />

        <section class="tontine-split">
          <div class="tontine-card">
            <div class="tontine-sec-head">
              <h2>Pipeline des commandes et remises</h2>
              <a class="tontine-link" routerLink="/tontine/orders">Ouvrir les commandes</a>
            </div>
            <div class="tontine-pipeline">
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>À commander</span></div>
                <div class="tontine-pipe-col__count">{{ view.ordersToPlaceCount }}</div>
              </div>
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>En attente</span></div>
                <div class="tontine-pipe-col__count">{{ view.ordersAwaitingValidationCount }}</div>
              </div>
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>Validées</span></div>
                <div class="tontine-pipe-col__count">{{ view.ordersValidatedCount }}</div>
              </div>
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>Prêtes</span></div>
                <div class="tontine-pipe-col__count">{{ view.ordersReadyCount }}</div>
              </div>
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>Livrées</span></div>
                <div class="tontine-pipe-col__count">{{ view.ordersDeliveredCount }}</div>
              </div>
              <div class="tontine-pipe-col">
                <div class="tontine-pipe-col__head"><span>Soldés sans livraison</span></div>
                <div class="tontine-pipe-col__count">{{ view.settledNoDeliveryCount }}</div>
              </div>
            </div>
          </div>

          <aside class="tontine-card">
            <div class="tontine-sec-head">
              <h2>Engagement envers les clients</h2>
            </div>
            <dl class="tontine-kv">
              <div class="tontine-kv__row"><dt>Collecté brut</dt><dd>{{ money(view.totalGrossSavings) }}</dd></div>
              <div class="tontine-kv__row"><dt>− Part société acquise</dt><dd>{{ money(view.acquiredSocietyShare) }}</dd></div>
              <div class="tontine-kv__row"><dt>Épargne détenue</dt><dd>{{ money(view.heldSavings) }}</dd></div>
              <div class="tontine-kv__row"><dt>Commandes validées</dt><dd>{{ money(view.validatedOrdersAmount) }}</dd></div>
              <div class="tontine-kv__row"><dt>Stock continu tontine</dt><dd>{{ money(view.continuousTontineStockValue) }}</dd></div>
              <div class="tontine-kv__row"><dt>Reliquats comptes clients</dt><dd>{{ money(view.reliquatAmount) }}</dd></div>
            </dl>
            <p class="tontine-muted">
              L'épargne détenue est la somme des soldes disponibles des membres : c'est un passif jusqu'à la remise de marchandise ou au solde sur compte client.
            </p>
          </aside>
        </section>

        @if (view.agencySessions.length > 0) {
          <section class="tontine-card">
            <div class="tontine-sec-head">
              <h2>Sessions actives et en cours de remise</h2>
              <a class="tontine-link" routerLink="/tontine/sessions">Toutes les sessions</a>
            </div>
            <div class="tontine-table-wrap">
              <table class="tontine-table">
                <thead>
                  <tr>
                    <th>Session</th>
                    <th>Type</th>
                    <th>État</th>
                    <th>Fin de collecte</th>
                    <th class="tontine-num">Membres</th>
                    <th class="tontine-num">Épargne détenue</th>
                  </tr>
                </thead>
                <tbody>
                  @for (s of view.agencySessions; track s.sessionId) {
                    <tr>
                      <td><a class="tontine-link" routerLink="/tontine/closure" [queryParams]="{ sessionId: s.sessionId }">{{ s.sessionName }}</a></td>
                      <td>{{ s.kind === 'ANNUAL' ? 'Annuelle' : 'Extraordinaire' }}</td>
                      <td><ely-pill [tone]="statusTone(s.status)">{{ statusLabel(s.status) }}</ely-pill></td>
                      <td class="tontine-mono">{{ s.effectiveEndDate || '—' }}</td>
                      <td class="tontine-num">{{ s.memberCount }}</td>
                      <td class="tontine-num">{{ money(s.heldSavings) }}</td>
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
export class TontineOverviewComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly period = signal<'DAY' | 'WEEK' | 'MONTH'>('MONTH');
  readonly board = signal<TontineDashboardView | null>(null);

  readonly periodOptions: readonly ElySegmentedOption<'DAY' | 'WEEK' | 'MONTH'>[] = [
    { value: 'DAY', label: "Aujourd'hui" },
    { value: 'WEEK', label: 'Semaine' },
    { value: 'MONTH', label: 'Mois' },
  ];

  readonly attentionItems = computed<ElyAttentionItem[]>(() => {
    const view = this.board();
    if (!view) return [];
    return view.attentions.map((a) => ({
      id: a.id,
      severity: a.severity === 'LATE' ? 'late' : a.severity === 'WARN' ? 'warn' : 'info',
      title: a.title,
      detail: a.detail,
      count: a.count,
      route: a.route,
      actionLabel: a.actionLabel,
    }));
  });

  ngOnInit(): void {
    this.load();
  }

  changePeriod(next: 'DAY' | 'WEEK' | 'MONTH'): void {
    this.period.set(next);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.dashboard(null, this.period()).subscribe({
      next: (view) => {
        this.board.set(view);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, "La vue d'ensemble Tontine n'a pas pu être chargée."));
      },
    });
  }

  money(v: number | null | undefined): string {
    return fcfa(v);
  }

  statusLabel(status: string | null | undefined): string {
    switch (status) {
      case 'ACTIVE':
        return 'Ouverte';
      case 'CLOSED':
        return 'Collecte close';
      case 'ENDED':
        return 'Soldée';
      default:
        return status || '—';
    }
  }

  statusTone(status: string | null | undefined): 'ok' | 'warn' | 'neutral' {
    if (status === 'ACTIVE') return 'ok';
    if (status === 'CLOSED') return 'warn';
    return 'neutral';
  }
}
