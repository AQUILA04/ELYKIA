import { Routes } from '@angular/router';

export const ACCOUNT_ROUTES: Routes = [
  {
    path: 'list',
    loadComponent: () =>
      import('./accountlist/accountlist.component').then((m) => m.AccountListComponent),
  },
  {
    path: 'add',
    loadComponent: () =>
      import('./accountadd/accountadd.component').then((m) => m.AccountAddComponent),
  },
  {
    path: 'add/:id',
    loadComponent: () =>
      import('./accountadd/accountadd.component').then((m) => m.AccountAddComponent),
  },
  {
    path: 'details/:id',
    loadComponent: () =>
      import('./accountdetails/accountdetails.component').then((m) => m.AccountdetailsComponent),
  },
  { path: '', redirectTo: 'list', pathMatch: 'full' },
];
