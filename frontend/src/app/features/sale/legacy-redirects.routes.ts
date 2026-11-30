import { Routes } from '@angular/router';

/**
 * Anciennes adresses du module « crédit » et des commandes, redirigées vers le module Ventes.
 * Les écrans `features/credit` et `features/orders` sont dépréciés et supprimés à l'itération de nettoyage.
 */
export const CREDIT_REDIRECT_ROUTES: Routes = [
  { path: '', redirectTo: '/sales/list', pathMatch: 'full' },
  { path: 'list', redirectTo: '/sales/list' },
  { path: 'add', redirectTo: '/sales/new' },
  { path: 'add/:id', redirectTo: '/sales/:id' },
  { path: 'distribute/:id', redirectTo: '/sales/new' },
  { path: 'details/:id', redirectTo: '/sales/:id' },
  { path: 'view/:id/:clientType', redirectTo: '/sales/:id' },
  { path: 'view/:id', redirectTo: '/sales/list' },
  { path: 'late', redirectTo: '/sales/portfolio' },
  { path: 'echeance', redirectTo: '/sales/closing' },
  { path: 'recouvrements', redirectTo: '/sales/recoveries' },
  { path: 'transferts-commerciaux', redirectTo: '/sales/transfers' },
  { path: 'change-daily-stake/:id', redirectTo: '/sales/:id' },
  { path: 'articles-vendus', redirectTo: '/sales/sold-articles' },
  { path: 'annulation', redirectTo: '/sales/bulk-cancel' },
  { path: 'ancien-portefeuille', redirectTo: '/sales/former-portfolio' },
  { path: 'ancien-portefeuille/:kind/:id', redirectTo: '/sales/former-portfolio' },
  { path: 'create-tontine', redirectTo: '/tontine' },
  { path: '**', redirectTo: '/sales/list' },
];

export const ORDER_REDIRECT_ROUTES: Routes = [
  { path: '', redirectTo: '/sales/orders', pathMatch: 'full' },
  { path: 'dashboard', redirectTo: '/sales/orders' },
  { path: 'online', redirectTo: '/sales/orders?source=CUSTOMER_SPACE' },
  { path: 'create', redirectTo: '/sales/orders' },
  { path: 'edit/:id', redirectTo: '/sales/orders' },
  { path: 'details/:id', redirectTo: '/sales/orders' },
  { path: 'online/details/:id', redirectTo: '/sales/orders?source=CUSTOMER_SPACE' },
  { path: '**', redirectTo: '/sales/orders' },
];
