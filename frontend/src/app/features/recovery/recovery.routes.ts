import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

const rmOrManager = {
  permissions: {
    only: ['ROLE_RECOVERY_MANAGER', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN', 'ROLE_REPORT'],
    redirectTo: '/recovery/remittances',
  },
};

const cashReaders = {
  permissions: {
    only: [
      'ROLE_RECOVERY_MANAGER',
      'ROLE_GESTIONNAIRE',
      'ROLE_ADMIN',
      'ROLE_REPORT',
      'ROLE_FINANCE_DEPOSIT_RECEIVE',
      'ROLE_FINANCE_REMITTANCE_RECEIVE',
      'ROLE_FINANCE_VIEW',
    ],
    redirectTo: '/home',
  },
};

export const RECOVERY_ROUTES: Routes = [
  {
    path: '',
    canActivate: [NgxPermissionsGuard],
    data: rmOrManager,
    loadComponent: () =>
      import('./pages/recovery-cockpit/recovery-cockpit.component').then(
        (m) => m.RecoveryCockpitComponent,
      ),
  },
  {
    path: 'tours',
    canActivate: [NgxPermissionsGuard],
    data: rmOrManager,
    loadComponent: () =>
      import('./pages/recovery-tours/recovery-tours.component').then(
        (m) => m.RecoveryToursComponent,
      ),
  },
  {
    path: 'promises',
    canActivate: [NgxPermissionsGuard],
    data: rmOrManager,
    loadComponent: () =>
      import('./pages/recovery-promises/recovery-promises.component').then(
        (m) => m.RecoveryPromisesComponent,
      ),
  },
  {
    path: 'cases',
    canActivate: [NgxPermissionsGuard],
    data: rmOrManager,
    loadComponent: () =>
      import('./pages/recovery-cases/recovery-cases.component').then(
        (m) => m.RecoveryCasesComponent,
      ),
  },
  {
    path: 'remittances',
    canActivate: [NgxPermissionsGuard],
    data: cashReaders,
    loadComponent: () =>
      import('./pages/recovery-remittances/recovery-remittances.component').then(
        (m) => m.RecoveryRemittancesComponent,
      ),
  },
];
