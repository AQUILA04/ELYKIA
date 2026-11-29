import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent, ElyPillComponent, ElyPillTone } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { DashboardPeriod, MonthFlow, StockDashboard, StockDashboardService } from '../../services/stock-dashboard.service';
import { RequestBoardRow, RequestKpis, RequestStage, StockPreparationService } from '../../services/stock-preparation.service';
import { ReturnStage, StockReturnControlService } from '../../services/stock-return-control.service';
import { StockAgency, StockV2Service } from '../../services/stock-v2.service';
import { REQUEST_STAGE_LABELS } from '../stock-demandes/stock-demandes-page.component';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

export const PERIOD_LABELS: Record<DashboardPeriod, string> = {
  TODAY: 'Aujourd’hui',
  WEEK: 'Semaine',
  MONTH: 'Mois',
  YEAR: '12 mois',
};

export interface AttentionItem {
  tone: ElyPillTone;
  title: string;
  detail: string;
  link: string;
  queryParams?: Record<string, string>;
}

/** Montant compact en francs : 73,2 M F, 412 k F, 950 F. */
export function compactMoney(value: number | null | undefined): string {
  const v = value ?? 0;
  const abs = Math.abs(v);
  const fmt = (n: number) => n.toLocaleString('fr-FR', { maximumFractionDigits: 1 });
  if (abs >= 1_000_000) {
    return `${fmt(v / 1_000_000)} M F`;
  }
  if (abs >= 10_000) {
    return `${fmt(v / 1_000)} k F`;
  }
  return `${Math.round(v).toLocaleString('fr-FR')} F`;
}

/** Hauteurs (en %) des barres entrées / sorties, rapportées au plus grand mois. */
export function flowBars(months: MonthFlow[]): { month: string; entries: number; releases: number }[] {
  const max = Math.max(1, ...months.map((m) => Math.max(m.entries, m.releases)));
  return months.map((m) => ({
    month: m.month,
    entries: Math.round((m.entries / max) * 100),
    releases: Math.round((m.releases / max) * 100),
  }));
}

/** Points d'attention, du plus urgent au moins urgent (maquette 01). */
export function attentionItems(
  d: StockDashboard,
  requests: Partial<Record<RequestStage, number>>,
  returns: Partial<Record<ReturnStage, number>>,
): AttentionItem[] {
  const a = d.attention;
  const items: AttentionItem[] = [];
  if (a.outOfStock > 0) {
    items.push({ tone: 'late', title: `${a.outOfStock} article(s) en rupture`, detail: `${a.reorder} sous le point de commande`, link: '/stock/magasin', queryParams: { state: 'OUT_OF_STOCK' } });
  }
  if ((requests.BACKORDER ?? 0) > 0) {
    items.push({ tone: 'late', title: `${requests.BACKORDER} demande(s) en reliquat`, detail: 'en attente de stock', link: '/stock/demandes', queryParams: { stage: 'BACKORDER' } });
  }
  if ((returns.TO_INSPECT ?? 0) > 0) {
    items.push({ tone: 'warn', title: `${returns.TO_INSPECT} retour(s) à contrôler`, detail: 'bon, abîmé, périmé ou manquant', link: '/stock/retours' });
  }
  if (a.receptionsToValidate > 0) {
    items.push({ tone: 'warn', title: `${a.receptionsToValidate} réception(s) à valider`, detail: 'soumises par le magasinier', link: '/stock/receptions' });
  }
  if (a.adjustmentsToApprove > 0) {
    items.push({ tone: 'warn', title: `${a.adjustmentsToApprove} ajustement(s) à approuver`, detail: compactMoney(a.adjustmentsValue), link: '/stock/ajustements' });
  }
  if ((returns.TO_VALIDATE ?? 0) > 0) {
    items.push({ tone: 'info', title: `${returns.TO_VALIDATE} retour(s) contrôlé(s) à valider`, detail: 'quarantaine et imputations à la validation', link: '/stock/retours', queryParams: { stage: 'TO_VALIDATE' } });
  }
  if (a.transfersInTransit > 0) {
    items.push({ tone: 'info', title: `${a.transfersInTransit} transfert(s) en transit`, detail: `${a.transferUnitsInTransit} unité(s) à recevoir`, link: '/stock/transfers' });
  }
  if (a.openCounts > 0) {
    items.push({ tone: 'info', title: `${a.openCounts} inventaire(s) en cours`, detail: 'comptage, revue ou approbation', link: '/stock/inventaires' });
  }
  if (!a.previousMonthClosed) {
    items.push({ tone: 'warn', title: `Clôture de ${monthLabel(a.previousMonth)} à faire`, detail: d.agencyId ? 'agence courante' : 'au moins une agence', link: '/stock/clotures' });
  }
  if (a.quarantineUnits > 0) {
    items.push({ tone: 'neutral', title: `${a.quarantineUnits} unité(s) en quarantaine`, detail: 'rebut en attente de décision', link: '/stock/ajustements' });
  }
  return items;
}

export function monthLabel(isoMonth: string): string {
  const [y, m] = isoMonth.split('-').map(Number);
  if (!y || !m) {
    return isoMonth;
  }
  return new Date(y, m - 1, 1).toLocaleDateString('fr-FR', { month: 'long', year: 'numeric' });
}

@Component({
  selector: 'app-stock-dashboard-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyKpiCardComponent, ElyDataTableComponent, ElyPillComponent],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        [surtitle]="'STOCK & LOGISTIQUE · ' + (dash()?.agencyName ? 'AGENCE ' + dash()!.agencyName : 'TOUTES LES AGENCES')"
        title="Tableau de bord du stock"
        subtitle="Ce qui doit sortir, ce qui doit entrer et ce qui reste à contrôler."
        icon="dashboard"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <a class="ely-btn" routerLink="/stock/receptions">Nouvelle réception</a>
          <a class="ely-btn" routerLink="/stock/reappro">Réapprovisionner</a>
          <button type="button" class="ely-btn" (click)="load()">Actualiser</button>
        </div>
      </ely-page-header>

      <div class="stock-v2-filters" role="tablist" aria-label="Période">
        @for (p of periods; track p) {
          <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="period() === p" (click)="setPeriod(p)">{{ periodLabel(p) }}</button>
        }
        @if (agencies().length > 1) {
          <select class="stock-v2-select" [ngModel]="agencyId()" (ngModelChange)="setAgency($event)" aria-label="Agence">
            <option [ngValue]="null">Toutes les agences</option>
            @for (a of agencies(); track a.id) { <option [ngValue]="a.id">{{ a.name }}</option> }
          </select>
        }
      </div>

      @if (dash(); as d) {
        <section class="stock-v2-kpis" aria-label="Magasin du jour">
          <ely-kpi-card label="Demandes à servir" [value]="'' + toServe()"
            [subtext]="(requestCounters().READY ?? 0) + ' prête(s) à remettre · ' + (requestCounters().BACKORDER ?? 0) + ' reliquat(s)'" tone="primary" />
          <ely-kpi-card label="Retours à contrôler" [value]="'' + (returnCounters().TO_INSPECT ?? 0)"
            [subtext]="(returnCounters().TO_VALIDATE ?? 0) + ' contrôlé(s) à valider'" tone="warn" />
          <ely-kpi-card label="Réceptions attendues" [value]="'' + d.attention.awaitedOrders" [subtext]="awaitedSubtext()" tone="accent" />
          <ely-kpi-card label="Inventaires en cours" [value]="'' + d.attention.openCounts" tone="primary" />
        </section>

        <section class="stock-v2-kpis" aria-label="Pilotage">
          <ely-kpi-card label="Valeur du magasin" [value]="money(d.location.warehouseValue)" subtext="lots FIFO ouverts" tone="primary" />
          <ely-kpi-card label="Taux de service" [value]="(requestKpis()?.serviceRate30d ?? 0 | number: '1.0-1') + ' %'" subtext="quantité remise / demandée · 30 jours" tone="ok" />
          <ely-kpi-card label="Ruptures" [value]="'' + d.attention.outOfStock" [subtext]="d.attention.reorder + ' sous le point de commande'" [tone]="d.attention.outOfStock > 0 ? 'late' : 'ok'" />
          <ely-kpi-card label="Stock dormant" [value]="'' + d.attention.dormant" subtext="article(s) sans sortie récente" tone="warn" />
        </section>

        <div class="dash-grid">
          <section class="stock-v2-card" aria-label="Points d’attention">
            <h3>Points d’attention</h3>
            @if (attention().length === 0) {
              <p class="stock-v2-muted">Rien d’urgent.</p>
            }
            @for (item of attention(); track item.title) {
              <a class="dash-attention" [routerLink]="item.link" [queryParams]="item.queryParams">
                <ely-pill [tone]="item.tone">{{ item.title }}</ely-pill>
                <span class="stock-v2-muted">{{ item.detail }}</span>
              </a>
            }
          </section>

          <section class="stock-v2-card" aria-label="Entrées et sorties">
            <h3>Entrées et sorties, 6 derniers mois</h3>
            <div class="dash-legend">
              <span><i class="dash-dot dash-dot--in"></i>Entrées</span>
              <span><i class="dash-dot dash-dot--out"></i>Sorties (coût FIFO)</span>
            </div>
            <div class="dash-bars" role="img" [attr.aria-label]="'Entrées et sorties valorisées par mois'">
              @for (b of bars(); track b.month; let i = $index) {
                <div class="dash-month" [title]="monthTitle(i)">
                  <div class="dash-pair">
                    <span class="dash-bar dash-bar--in" [style.height.%]="b.entries"></span>
                    <span class="dash-bar dash-bar--out" [style.height.%]="b.releases"></span>
                  </div>
                  <span class="dash-month-label">{{ shortMonth(b.month) }}</span>
                </div>
              }
            </div>
            <p class="stock-v2-muted">
              {{ periodLabel(period()) }} : entrées {{ money(d.periodFlow.entriesValue) }} ({{ d.periodFlow.entriesQty }} u.) ·
              sorties {{ money(d.periodFlow.releasesValue) }} ({{ d.periodFlow.releasesQty }} u.) ·
              commandé non reçu {{ money(d.attention.pendingOrderedValue) }}
            </p>
          </section>
        </div>

        <div class="dash-grid">
          <ely-data-table title="Demandes à servir" [subtitle]="toServe() + ' demande(s)'">
            <a elyTableActions class="ely-btn ely-btn--sm" routerLink="/stock/demandes" [queryParams]="{ stage: 'TO_PREPARE' }">Tout voir</a>
            <table class="ely-table">
              <thead><tr><th>Demande</th><th>Commercial</th><th>Activité</th><th class="ely-num">Lignes</th><th>État</th></tr></thead>
              <tbody>
                @for (r of toServeRows(); track r.id) {
                  <tr>
                    <td><a [routerLink]="['/stock/demandes', r.id, 'preparation']"><code>{{ r.reference }}</code></a></td>
                    <td>{{ r.commercialUsername }}</td>
                    <td>{{ r.activityType === 'TONTINE' ? 'Tontine' : 'Crédit' }}</td>
                    <td class="ely-num">{{ r.lineCount }}</td>
                    <td><ely-pill [tone]="r.stage === 'READY' ? 'accent' : 'info'">{{ stageLabel(r.stage) }}</ely-pill></td>
                  </tr>
                } @empty {
                  <tr><td colspan="5" class="stock-v2-muted">Aucune demande à préparer ou à remettre.</td></tr>
                }
              </tbody>
            </table>
          </ely-data-table>

          <section class="stock-v2-card" aria-label="Où est le stock">
            <h3>Où est le stock (unités)</h3>
            <div class="dash-stack" role="img" aria-label="Répartition du stock">
              @for (s of stack(); track s.label) {
                <span class="dash-seg" [class]="'dash-seg dash-seg--' + s.key" [style.width.%]="s.pct" [title]="s.label + ' : ' + s.value"></span>
              }
            </div>
            <table class="ely-table">
              <tbody>
                @for (s of stack(); track s.label) {
                  <tr><td><i [class]="'dash-dot dash-dot--' + s.key"></i>{{ s.label }}</td><td class="ely-num">{{ s.value | number }}</td></tr>
                }
                <tr><td>Valeur en transit</td><td class="ely-num">{{ money(d.location.inTransitValue) }}</td></tr>
              </tbody>
            </table>
          </section>
        </div>

        @if (d.agencies.length) {
          <ely-data-table title="Comparaison des agences" [subtitle]="d.agencies.length + ' agence(s)'">
            <table class="ely-table">
              <thead>
                <tr><th>Agence</th><th class="ely-num">Valeur magasin</th><th class="ely-num">Articles</th><th class="ely-num">Ruptures</th>
                  <th class="ely-num">Sous le seuil</th><th class="ely-num">Quarantaine</th><th>Clôture de {{ monthName(d.attention.previousMonth) }}</th></tr>
              </thead>
              <tbody>
                @for (a of d.agencies; track a.agencyId) {
                  <tr>
                    <td><button type="button" class="dash-link" (click)="setAgency(a.agencyId)">{{ a.agencyName }}</button></td>
                    <td class="ely-num">{{ a.warehouseValue | number: '1.0-0' }}</td>
                    <td class="ely-num">{{ a.articles }}</td>
                    <td class="ely-num">{{ a.outOfStock }}</td>
                    <td class="ely-num">{{ a.reorder }}</td>
                    <td class="ely-num">{{ a.quarantine }}</td>
                    <td><ely-pill [tone]="a.previousMonthClosed ? 'ok' : 'late'">{{ a.previousMonthClosed ? 'Close' : 'En retard' }}</ely-pill></td>
                  </tr>
                }
              </tbody>
            </table>
          </ely-data-table>
        }
      }
    </div>
  `,
  styles: [
    STOCK_V2_PAGE_STYLES,
    `
      .dash-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; }
      @media (max-width: 1000px) { .dash-grid { grid-template-columns: minmax(0, 1fr); } }
      .dash-attention { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; padding: 6px 0;
        border-bottom: 1px solid var(--ely-border); text-decoration: none; color: inherit; }
      .dash-attention:last-child { border-bottom: 0; }
      .dash-legend { display: flex; gap: 16px; font-size: 12px; color: var(--ely-text-muted); }
      .dash-dot { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 6px; vertical-align: middle; }
      .dash-dot--in, .dash-bar--in, .dash-seg--available { background: var(--ely-color-primary); }
      .dash-dot--out, .dash-bar--out, .dash-seg--reserved { background: var(--ely-color-accent); }
      .dash-seg--transit, .dash-dot--transit { background: var(--ely-status-info); }
      .dash-seg--quarantine, .dash-dot--quarantine { background: var(--ely-status-warn); }
      .dash-dot--available { background: var(--ely-color-primary); }
      .dash-dot--reserved { background: var(--ely-color-accent); }
      .dash-bars { display: flex; align-items: flex-end; gap: 12px; height: 160px; padding-top: 8px; }
      .dash-month { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; height: 100%; }
      .dash-pair { flex: 1; width: 100%; display: flex; align-items: flex-end; justify-content: center; gap: 3px; }
      .dash-bar { width: 40%; min-height: 1px; border-radius: 2px 2px 0 0; }
      .dash-month-label { font-size: 11px; color: var(--ely-text-muted); }
      .dash-stack { display: flex; height: 14px; border-radius: var(--ely-radius-pill); overflow: hidden; background: var(--ely-border); }
      .dash-seg { height: 100%; }
      .dash-link { border: 0; background: none; padding: 0; color: var(--ely-color-primary); font-weight: 600; cursor: pointer; }
    `,
  ],
})
export class StockDashboardPageComponent implements OnInit {
  private readonly api = inject(StockDashboardService);
  private readonly requests = inject(StockPreparationService);
  private readonly returns = inject(StockReturnControlService);
  private readonly v2 = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly periods = Object.keys(PERIOD_LABELS) as DashboardPeriod[];
  readonly period = signal<DashboardPeriod>('MONTH');
  readonly agencyId = signal<number | null>(null);
  readonly agencies = signal<StockAgency[]>([]);
  readonly dash = signal<StockDashboard | null>(null);
  readonly requestCounters = signal<Partial<Record<RequestStage, number>>>({});
  readonly returnCounters = signal<Partial<Record<ReturnStage, number>>>({});
  readonly requestKpis = signal<RequestKpis | null>(null);
  readonly toServeRows = signal<RequestBoardRow[]>([]);

  readonly toServe = computed(() => {
    const c = this.requestCounters();
    return (c.TO_PREPARE ?? 0) + (c.READY ?? 0) + (c.BACKORDER ?? 0);
  });
  readonly attention = computed(() => {
    const d = this.dash();
    return d ? attentionItems(d, this.requestCounters(), this.returnCounters()) : [];
  });
  readonly bars = computed(() => flowBars(this.dash()?.months ?? []));
  readonly stack = computed(() => {
    const l = this.dash()?.location;
    if (!l) {
      return [];
    }
    const parts = [
      { key: 'available', label: 'Disponible magasin', value: l.available },
      { key: 'reserved', label: 'Réservé (demandes, comptant)', value: l.reserved },
      { key: 'transit', label: 'En transit', value: l.inTransit },
      { key: 'quarantine', label: 'Quarantaine', value: l.quarantine },
    ];
    const total = Math.max(1, parts.reduce((s, p) => s + p.value, 0));
    return parts.map((p) => ({ ...p, pct: (p.value / total) * 100 }));
  });

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const p = qp.get('period') as DashboardPeriod | null;
    if (p && p in PERIOD_LABELS) {
      this.period.set(p);
    }
    const agency = Number(qp.get('agencyId'));
    this.agencyId.set(agency > 0 ? agency : null);
    this.v2.getAgencies().subscribe({ next: (a) => this.agencies.set(a), error: () => this.agencies.set([]) });
    this.load();
  }

  load(): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { period: this.period() !== 'MONTH' ? this.period() : null, agencyId: this.agencyId() },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    this.api.dashboard(this.period(), this.agencyId()).subscribe({
      next: (d) => this.dash.set(d),
      error: () => this.alert.showError('Le tableau de bord n’a pas pu être chargé.'),
    });
    this.requests.counters().subscribe({ next: (c) => this.requestCounters.set(c), error: () => this.requestCounters.set({}) });
    this.requests.kpis().subscribe({ next: (k) => this.requestKpis.set(k), error: () => this.requestKpis.set(null) });
    this.returns.counters().subscribe({ next: (c) => this.returnCounters.set(c), error: () => this.returnCounters.set({}) });
    this.requests.board({ stage: 'TO_PREPARE', size: 5 }).subscribe({
      next: (page) => {
        const prepare = page.content;
        this.requests.board({ stage: 'READY', size: 5 }).subscribe({
          next: (ready) => this.toServeRows.set([...ready.content, ...prepare].slice(0, 6)),
          error: () => this.toServeRows.set(prepare),
        });
      },
      error: () => this.toServeRows.set([]),
    });
  }

  setPeriod(p: DashboardPeriod): void {
    this.period.set(p);
    this.load();
  }

  setAgency(id: number | null): void {
    this.agencyId.set(id);
    this.load();
  }

  periodLabel(p: DashboardPeriod): string {
    return PERIOD_LABELS[p];
  }

  stageLabel(s: RequestStage): string {
    return REQUEST_STAGE_LABELS[s] ?? s;
  }

  money(v: number): string {
    return compactMoney(v);
  }

  monthName(iso: string): string {
    return monthLabel(iso);
  }

  shortMonth(iso: string): string {
    const [y, m] = iso.split('-').map(Number);
    return new Date(y, m - 1, 1).toLocaleDateString('fr-FR', { month: 'short' });
  }

  monthTitle(i: number): string {
    const m = this.dash()?.months[i];
    return m ? `${monthLabel(m.month)} : entrées ${compactMoney(m.entries)}, sorties ${compactMoney(m.releases)}` : '';
  }

  awaitedSubtext(): string {
    const orders = this.dash()?.attention.nextOrders ?? [];
    return orders.length ? orders.map((o) => o.reference + (o.supplierName ? ` (${o.supplierName})` : '')).join(' · ') : 'aucun bon de commande en attente';
  }
}
