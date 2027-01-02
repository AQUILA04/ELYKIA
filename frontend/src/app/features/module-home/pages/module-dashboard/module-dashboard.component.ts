import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { NgxPermissionsService } from 'ngx-permissions';
import { Subject, switchMap } from 'rxjs';
import { APP_MODULES, AppModule, AppModuleId } from '@core/navigation/app-modules.registry';
import { NavigationService } from '@core/navigation/navigation.service';
import {
  ElyAttentionItem,
  ElyAttentionListComponent,
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPanelComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import {
  DashboardPeriod,
  ModuleDashboardData,
  ModuleDashboardKpi,
  ModuleDashboardService,
} from '../../data-access/module-dashboard.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-module-dashboard',
  standalone: true,
  imports: [StatusFrPipe, 
    RouterLink,
    ElyPageHeaderComponent,
    ElySegmentedComponent,
    ElyKpiCardComponent,
    ElyAttentionListComponent,
    ElyDataTableComponent,
    ElyPanelComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (moduleDef(); as mod) {
      <div class="ely-mod-dash" [attr.data-testid]="'e2e-module-dashboard-' + mod.id">
        <ely-page-header
          surtitle="Module"
          [title]="mod.label"
          [subtitle]="mod.description"
          [icon]="mod.icon"
          [lastUpdate]="lastUpdatedLabel()"
        >
          <button
            elyHeaderActions
            type="button"
            class="ely-btn-primary"
            [disabled]="loading()"
            (click)="loadDashboard()"
          >
            <span class="material-symbols-outlined" aria-hidden="true">refresh</span>
            Actualiser
          </button>
        </ely-page-header>

        <div class="ely-mod-dash__toolbar">
          <ely-segmented
            [options]="periodOptions"
            [value]="period()"
            ariaLabel="Période du tableau de bord"
            (valueChange)="onPeriodChange($event)"
          />
        </div>

        @if (loading() && !dashboard()) {
          <ely-empty-state [loading]="true" title="Chargement du tableau de bord…" />
        } @else {
          @if (visibleKpis().length > 0) {
            <div class="ely-mod-dash__kpis">
              @for (kpi of visibleKpis(); track kpi.id) {
                <ely-kpi-card
                  [label]="kpi.label"
                  [value]="kpi.value"
                  [subtext]="kpi.subtext ?? null"
                  [tone]="kpi.tone"
                />
              }
            </div>
          }

          <ely-attention-list [items]="mergedAttention()" />

          <div class="ely-mod-dash__body">
            <div class="ely-mod-dash__main">
              @if (dashboard(); as d) {
                <ely-data-table [title]="d.tableTitle">
                  @if (d.tableRows.length === 0) {
                    <ely-empty-state title="Aucune donnée sur la période" />
                  } @else {
                    <table class="ely-table">
                      <thead>
                        <tr>
                          @for (col of d.tableColumns; track col) {
                            <th>{{ col }}</th>
                          }
                          <th class="ely-num">Action</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (row of d.tableRows; track row.id) {
                          <tr>
                            <td>
                              <strong>{{ row.primary }}</strong>
                              @if (row.secondary) {
                                <div class="ely-mod-dash__row-sub">{{ row.secondary }}</div>
                              }
                            </td>
                            <td>{{ row.metric }}</td>
                            @if (row.status) {
                              <td>
                                <ely-pill [tone]="row.statusTone ?? 'primary'">{{ row.status | statusFr }}</ely-pill>
                              </td>
                            }
                            <td class="ely-num">
                              @if (row.route) {
                                <a class="ely-mod-dash__open-link" [routerLink]="row.route">Ouvrir</a>
                              }
                            </td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  }
                </ely-data-table>
              } @else {
                <ely-empty-state
                  icon="dashboard"
                  title="Tableau de bord indisponible"
                  subtitle="Utilisez le menu des fonctionnalités à droite pour accéder directement aux écrans du module."
                />
              }
            </div>

            @if (dashboard(); as d) {
              <div class="ely-mod-dash__side">
                <ely-panel [title]="d.panelTitle" [rows]="d.panelRows" />
              </div>
            }
          </div>
        }
      </div>
    } @else {
      <ely-empty-state
        icon="help_outline"
        title="Module introuvable"
        subtitle="Vérifiez l’adresse ou revenez à l’accueil des modules."
      >
        <a routerLink="/home" class="ely-btn-primary">Retour à l’accueil</a>
      </ely-empty-state>
    }
  `,
  styles: [
    `
      .ely-mod-dash {
        display: flex;
        flex-direction: column;
        gap: 16px;
        font-family: var(--ely-font-sans);
      }

      .ely-btn-primary {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        min-height: 40px;
        padding: 0 16px;
        border: none;
        border-radius: var(--ely-radius-sm);
        background: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
        font-family: var(--ely-font-sans);
        font-size: 13px;
        font-weight: 600;
        text-decoration: none;
        cursor: pointer;

        .material-symbols-outlined {
          font-size: 18px;
        }

        &:hover:not(:disabled) {
          background: var(--ely-color-primary-hover);
        }

        &:disabled {
          opacity: 0.6;
          cursor: not-allowed;
        }
      }

      .ely-mod-dash__toolbar {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 12px;
      }

      .ely-mod-dash__kpis {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
        gap: 14px;
      }

      .ely-mod-dash__body {
        display: grid;
        grid-template-columns: minmax(0, 2fr) minmax(260px, 1fr);
        gap: 16px;
        align-items: start;
      }

      .ely-mod-dash__row-sub {
        font-size: 12px;
        color: var(--ely-text-subtle);
      }

      .ely-mod-dash__open-link {
        color: var(--ely-color-primary);
        font-weight: 600;
        text-decoration: none;

        &:hover {
          text-decoration: underline;
        }
      }

      @media (max-width: 960px) {
        .ely-mod-dash__body {
          grid-template-columns: minmax(0, 1fr);
        }
      }
    `,
  ],
})
export class ModuleDashboardComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly dashboardService = inject(ModuleDashboardService);
  private readonly nav = inject(NavigationService);
  private readonly permissionsService = inject(NgxPermissionsService);
  private readonly destroyRef = inject(DestroyRef);

  readonly periodOptions: readonly ElySegmentedOption<DashboardPeriod>[] = [
    { value: 'DAY', label: 'Aujourd’hui' },
    { value: 'WEEK', label: 'Semaine' },
    { value: 'MONTH', label: 'Mois' },
  ];

  readonly moduleId = signal<AppModuleId | null>(null);
  readonly period = signal<DashboardPeriod>('MONTH');
  readonly loading = signal<boolean>(false);
  readonly dashboard = signal<ModuleDashboardData | null>(null);
  private readonly userPermissions = signal<ReadonlySet<string>>(new Set());
  private readonly loadRequests = new Subject<{ id: AppModuleId; period: DashboardPeriod }>();

  readonly moduleDef = computed<AppModule | null>(() => {
    const id = this.moduleId();
    if (!id) {
      return null;
    }
    return this.nav.visibleModules().find((m) => m.id === id)
      ?? APP_MODULES.find((m) => m.id === id)
      ?? null;
  });

  readonly visibleKpis = computed<readonly ModuleDashboardKpi[]>(() => {
    const d = this.dashboard();
    if (!d) {
      return [];
    }
    const perms = this.userPermissions();
    if (perms.size === 0) {
      return d.kpis;
    }
    return d.kpis.filter(
      (kpi) => !kpi.requiredPermission || perms.has(kpi.requiredPermission),
    );
  });

  readonly mergedAttention = computed<readonly ElyAttentionItem[]>(() => {
    const id = this.moduleId();
    const fromDashboard = this.dashboard()?.attentionPoints ?? [];
    const fromAggregator = id ? this.nav.getAttentionForModule(id) : [];
    const seen = new Set<string>();
    const combined: ElyAttentionItem[] = [];
    for (const item of [...fromDashboard, ...fromAggregator]) {
      if (!seen.has(item.id)) {
        seen.add(item.id);
        combined.push(item);
      }
    }
    return combined;
  });

  readonly lastUpdatedLabel = computed<string | null>(() => {
    const ts = this.dashboard()?.generatedAt;
    if (!ts) {
      return null;
    }
    const d = new Date(ts);
    if (Number.isNaN(d.getTime())) {
      return null;
    }
    return `Actualisé à ${d.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}`;
  });

  constructor() {
    this.permissionsService.permissions$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((permMap) => {
        this.userPermissions.set(new Set(Object.keys(permMap || {})));
      });

    // switchMap : seule la dernière demande (module ou période) est affichée, les précédentes sont annulées.
    this.loadRequests
      .pipe(
        switchMap(({ id, period }) => {
          this.loading.set(true);
          this.dashboard.set(null);
          return this.dashboardService.getDashboard(id, period);
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((data) => {
        this.dashboard.set(data);
        this.loading.set(false);
      });

    this.route.paramMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        const raw = params.get('moduleId');
        const known = APP_MODULES.find((m) => m.id === raw)?.id ?? null;
        this.moduleId.set(known);
        this.loadDashboard();
      });
  }

  onPeriodChange(next: DashboardPeriod): void {
    this.period.set(next);
    this.loadDashboard();
  }

  loadDashboard(): void {
    const id = this.moduleId();
    if (!id) {
      this.dashboard.set(null);
      this.loading.set(false);
      return;
    }
    this.loadRequests.next({ id, period: this.period() });
  }
}
