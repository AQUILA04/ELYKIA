import { Routes } from '@angular/router';

export const CLIENT_REGISTRATION_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/client-registrations-list/client-registrations-list.component').then(
        (m) => m.ClientRegistrationsListComponent,
      ),
  },
];
