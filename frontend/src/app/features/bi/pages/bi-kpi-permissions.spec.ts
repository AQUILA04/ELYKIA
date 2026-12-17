import { NO_ERRORS_SCHEMA, Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NgxPermissionsModule, NgxPermissionsService } from 'ngx-permissions';
import { NEVER } from 'rxjs';
import { BiCollectionsService } from '../services/bi-collections.service';
import { BiSalesService } from '../services/bi-sales.service';
import { BiStockService } from '../services/bi-stock.service';
import { BiService } from '../services/bi.service';
import { BiCollectionsDashboardComponent } from './bi-collections-dashboard/bi-collections-dashboard.component';
import { BiDashboardComponent } from './bi-dashboard/bi-dashboard.component';
import { BiSalesDashboardComponent } from './bi-sales-dashboard/bi-sales-dashboard.component';
import { BiStockDashboardComponent } from './bi-stock-dashboard/bi-stock-dashboard.component';

interface KpiScreen {
  name: string;
  component: Type<{ loading: boolean; error: unknown }>;
  services: Type<unknown>[];
  permission: string;
  selector: string;
  /** Données minimales à poser sur l'écran pour que la section s'affiche. */
  seed?: Record<string, unknown>;
}

const zeros = new Proxy({}, { get: () => 0 });

const screens: KpiScreen[] = [
  {
    name: 'BiDashboardComponent',
    component: BiDashboardComponent,
    services: [BiService],
    permission: 'ROLE_KPI_FINANCIER_BI_DASHBOARD',
    selector: '.bi-dashboard__kpi-section',
    seed: { overview: { sales: zeros, stock: zeros, portfolio: zeros, collections: zeros } },
  },
  {
    name: 'BiSalesDashboardComponent',
    component: BiSalesDashboardComponent,
    services: [BiService, BiSalesService],
    permission: 'ROLE_KPI_FINANCIER_BI_VENTES',
    selector: '.sales-dashboard__kpis',
  },
  {
    name: 'BiStockDashboardComponent',
    component: BiStockDashboardComponent,
    services: [BiService, BiStockService],
    permission: 'ROLE_KPI_FINANCIER_BI_STOCK',
    selector: '.stock-dashboard__kpis',
  },
  {
    name: 'BiCollectionsDashboardComponent',
    component: BiCollectionsDashboardComponent,
    services: [BiService, BiCollectionsService],
    permission: 'ROLE_KPI_FINANCIER_BI_RECOUVREMENT',
    selector: '.collections-dashboard__kpis',
  },
];

describe.each(screens)('$name — indicateurs financiers', (screen) => {
  // Tous les appels restent en attente : seul l'affichage par permission est testé.
  const pending = new Proxy({}, {
    get: (_target, key) => (key === 'then' ? undefined : () => NEVER),
  });

  async function render(permissions: string[]): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [screen.component, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        ...screen.services.map((service) => ({ provide: service, useValue: pending })),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    }).compileComponents();
    TestBed.inject(NgxPermissionsService).loadPermissions(permissions);
    const fixture = TestBed.createComponent(screen.component);
    fixture.detectChanges();
    Object.assign(fixture.componentInstance, { loading: false, error: null }, screen.seed);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('affiche les indicateurs avec la permission', async () => {
    const element = await render([screen.permission]);
    expect(element.querySelector(screen.selector)).not.toBeNull();
  });

  it('les masque sans la permission', async () => {
    const element = await render([]);
    expect(element.querySelector(screen.selector)).toBeNull();
  });
});
