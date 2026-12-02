import { Routes } from '@angular/router';

/**
 * Anciennes adresses de caisse, redirigées vers Finance et caisse.
 * Les écrans d'origine restent dans le dépôt et sont retirés au lot de nettoyage.
 */
export const ACCOUNTING_DAY_REDIRECT_ROUTES: Routes = [
  { path: '**', redirectTo: '/finance/day-close' },
];

export const EXPENSE_REDIRECT_ROUTES: Routes = [
  { path: '**', redirectTo: '/finance/expenses' },
];

export const DEPOSIT_REDIRECT_ROUTES: Routes = [
  { path: '**', redirectTo: '/finance/treasury' },
];

export const OPERATION_REDIRECT_ROUTES: Routes = [
  { path: '**', redirectTo: '/finance/treasury' },
];
