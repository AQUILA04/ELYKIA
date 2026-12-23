import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

export const CLIENT_REGISTRATION_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/client-registrations-list/client-registrations-list.component').then(
        (m) => m.ClientRegistrationsListComponent,
      ),
  },
  {
    path: 'verify',
    loadComponent: () =>
      import('./pages/client-verification-queue/client-verification-queue.component').then(
        (m) => m.ClientVerificationQueueComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: {
      permissions: {
        only: ['ROLE_VERIFY_CLIENT'],
        redirectTo: '/home',
      },
    },
  },
];
