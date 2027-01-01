import { Routes } from '@angular/router';

export const MOBILE_ACTIVITY_AUDIT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/mobile-activity-log-list/mobile-activity-log-list.component').then(
        (m) => m.MobileActivityLogListComponent,
      ),
  },
];
