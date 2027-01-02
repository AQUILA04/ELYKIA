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
    path: 'new',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_EDIT_CREDIT'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-new.component').then((m) => m.SalesNewComponent),
  },
  {
    path: 'orders',
    loadComponent: () => import('./pages/sale-orders.component').then((m) => m.SalesOrdersComponent),
  },
  {
    path: 'closing',
    loadComponent: () => import('./pages/sale-closing.component').then((m) => m.SalesClosingComponent),
  },
  {
    path: 'collect',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_CONSULT_CREDIT'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-collect.component').then((m) => m.SalesCollectComponent),
  },
  {
    path: 'recoveries',
    loadComponent: () => import('./pages/sale-recoveries.component').then((m) => m.SalesRecoveriesComponent),
  },
  {
    path: 'sold-articles',
    loadComponent: () => import('./pages/sale-sold-articles.component').then((m) => m.SalesSoldArticlesComponent),
  },
  {
    path: 'transfers',
    loadComponent: () => import('./pages/sale-transfers.component').then((m) => m.SalesTransfersComponent),
  },
  {
    path: 'former-portfolio',
    loadComponent: () => import('./pages/sale-former-portfolio.component').then((m) => m.SalesFormerPortfolioComponent),
  },
  {
    path: 'bulk-cancel',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-bulk-cancel.component').then((m) => m.SalesBulkCancelComponent),
  },
  {
    path: 'deliveries',
    canActivate: [NgxPermissionsGuard],
    data: {
      permissions: {
        only: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_STOCK_MANAGEMENT', 'ROLE_ADMIN'],
        redirectTo: '/home',
      },
    },
    loadComponent: () => import('./pages/sale-deliveries.component').then((m) => m.SalesDeliveriesComponent),
  },
  {
    path: 'settings',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_SALE_SETTINGS', 'ROLE_ADMIN'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-settings.component').then((m) => m.SalesSettingsComponent),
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
    path: 'day-close',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_SALE_DAY_CLOSE'], redirectTo: '/home' } },
    loadComponent: () => import('./pages/sale-day-close.component').then((m) => m.SalesDayCloseComponent),
  },
  {
    path: ':id',
    loadComponent: () => import('./pages/sale-sheet.component').then((m) => m.SalesSheetComponent),
  },
];
