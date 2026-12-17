import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

const view = { permissions: { only: ['ROLE_FINANCE_VIEW'], redirectTo: '/home' } };
const receive = { permissions: { only: ['ROLE_FINANCE_DEPOSIT_RECEIVE'], redirectTo: '/home' } };

export const FINANCE_ROUTES: Routes = [
  {
    path: '',
    pathMatch: 'full',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-overview.component').then((m) => m.FinanceOverviewComponent),
  },
  {
    path: 'days',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-days.component').then((m) => m.FinanceDaysComponent),
  },
  {
    path: 'days/:username/:date',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-day.component').then((m) => m.FinanceDayComponent),
  },
  {
    path: 'counter',
    canActivate: [NgxPermissionsGuard],
    data: receive,
    loadComponent: () => import('./pages/finance-counter.component').then((m) => m.FinanceCounterComponent),
  },
  {
    path: 'deposits',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-deposits.component').then((m) => m.FinanceDepositsComponent),
  },
  {
    path: 'deposits/:id',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-receipt.component').then((m) => m.FinanceReceiptComponent),
  },
  {
    path: 'treasury',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-treasury.component').then((m) => m.FinanceTreasuryComponent),
  },
  {
    path: 'remittances',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-remittances.component').then((m) => m.FinanceRemittancesComponent),
  },
  {
    path: 'day-close',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-day-close.component').then((m) => m.FinanceDayCloseComponent),
  },
  {
    path: 'gaps',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-gaps.component').then((m) => m.FinanceGapsComponent),
  },
  {
    path: 'expenses',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-expenses.component').then((m) => m.FinanceExpensesComponent),
  },
  {
    path: 'year-end',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-year-end.component').then((m) => m.FinanceYearEndComponent),
  },
  {
    path: 'year-end/settings',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-year-settings.component').then((m) => m.FinanceYearSettingsComponent),
  },
  {
    path: 'month-close',
    canActivate: [NgxPermissionsGuard],
    data: view,
    loadComponent: () => import('./pages/finance-month-close.component').then((m) => m.FinanceMonthCloseComponent),
  },
];
