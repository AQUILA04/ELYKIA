import { Routes } from '@angular/router';

export const MODULE_HOME_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/portal-home/portal-home.component').then((m) => m.PortalHomeComponent),
  },
  {
    path: ':moduleId',
    loadComponent: () =>
      import('./pages/module-dashboard/module-dashboard.component').then(
        (m) => m.ModuleDashboardComponent,
      ),
  },
];
