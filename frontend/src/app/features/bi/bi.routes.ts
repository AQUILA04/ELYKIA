import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

/** Le module `/bi` est ouvert aux profils des synthèses ; les tableaux de bord restent réservés au reporting. */
const reportOnly = {
  permissions: { only: ['ROLE_REPORT'], redirectTo: '/home' },
};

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
    canActivate: [NgxPermissionsGuard],
    data: { title: 'Dashboard BI', ...reportOnly },
  },
  {
    path: 'sales',
    loadComponent: () =>
      import('./pages/bi-sales-dashboard/bi-sales-dashboard.component').then(
        (m) => m.BiSalesDashboardComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: { title: 'Analyse des Ventes', ...reportOnly },
  },
  {
    path: 'collections',
    loadComponent: () =>
      import('./pages/bi-collections-dashboard/bi-collections-dashboard.component').then(
        (m) => m.BiCollectionsDashboardComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: { title: 'Analyse des Recouvrements', ...reportOnly },
  },
  {
    path: 'stock',
    loadComponent: () =>
      import('./pages/bi-stock-dashboard/bi-stock-dashboard.component').then(
        (m) => m.BiStockDashboardComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: { title: 'Analyse du Stock', ...reportOnly },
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
