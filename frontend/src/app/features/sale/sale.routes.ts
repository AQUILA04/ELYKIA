import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

export const SALE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/sale-dashboard.component').then((m) => m.SalesDashboardComponent),
  },
  {
    path: 'list',
    loadComponent: () => import('./pages/sale-list.component').then((m) => m.SalesListComponent),
  },
  {
    path: 'pos/sessions',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_CASH_REGISTER_MANAGE'], redirectTo: '/home' } },
    loadComponent: () =>
      import('./pages/sale-sessions.component').then((m) => m.SalesSessionsComponent),
  },
  {
    path: 'pos',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_CASH_REGISTER_SALE'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-pos.component').then((m) => m.SalesPosComponent),
  },
  {
    path: 'inbox',
    loadComponent: () => import('./pages/sale-inbox.component').then((m) => m.SalesInboxComponent),
  },
  {
    path: 'portfolio',
    loadComponent: () => import('./pages/sale-portfolio.component').then((m) => m.SalesPortfolioComponent),
  },
  {
    path: ':id',
    loadComponent: () => import('./pages/sale-sheet.component').then((m) => m.SalesSheetComponent),
  },
];
