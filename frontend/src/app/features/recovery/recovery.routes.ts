import { Routes } from '@angular/router';

export const RECOVERY_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/recovery-cockpit/recovery-cockpit.component').then(
        (m) => m.RecoveryCockpitComponent,
      ),
  },
  {
    path: 'tours',
    loadComponent: () =>
      import('./pages/recovery-tours/recovery-tours.component').then(
        (m) => m.RecoveryToursComponent,
      ),
  },
  {
    path: 'promises',
    loadComponent: () =>
      import('./pages/recovery-promises/recovery-promises.component').then(
        (m) => m.RecoveryPromisesComponent,
      ),
  },
  {
    path: 'cases',
    loadComponent: () =>
      import('./pages/recovery-cases/recovery-cases.component').then(
        (m) => m.RecoveryCasesComponent,
      ),
  },
  {
    path: 'remittances',
    loadComponent: () =>
      import('./pages/recovery-remittances/recovery-remittances.component').then(
        (m) => m.RecoveryRemittancesComponent,
      ),
  },
];
