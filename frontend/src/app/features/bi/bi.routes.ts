import { Routes } from '@angular/router';

export const BI_ROUTES: Routes = [
  {
    path: '',
    redirectTo: 'dashboard',
    pathMatch: 'full',
  },
  {
    path: 'dashboard',
    loadComponent: () =>
      import('./pages/bi-dashboard/bi-dashboard.component').then(
        (m) => m.BiDashboardComponent,
      ),
    data: { title: 'Dashboard BI' },
  },
  {
    path: 'sales',
    loadComponent: () =>
      import('./pages/bi-sales-dashboard/bi-sales-dashboard.component').then(
        (m) => m.BiSalesDashboardComponent,
      ),
    data: { title: 'Analyse des Ventes' },
  },
  {
    path: 'collections',
    loadComponent: () =>
      import('./pages/bi-collections-dashboard/bi-collections-dashboard.component').then(
        (m) => m.BiCollectionsDashboardComponent,
      ),
    data: { title: 'Analyse des Recouvrements' },
  },
  {
    path: 'stock',
    loadComponent: () =>
      import('./pages/bi-stock-dashboard/bi-stock-dashboard.component').then(
        (m) => m.BiStockDashboardComponent,
      ),
    data: { title: 'Analyse du Stock' },
  },
  {
    path: 'insights',
    loadComponent: () =>
      import('./pages/bi-insights-dashboard/bi-insights-dashboard.component').then(
        (m) => m.BiInsightsDashboardComponent,
      ),
    data: { title: 'Synthèses Pilotage 2027' },
  },
];
