import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

export const CLIENT_ROUTES: Routes = [
  {
    path: 'list',
    loadComponent: () =>
      import('./client-list/client-list.component').then((m) => m.ClientListComponent),
  },
  {
    path: 'add',
    loadComponent: () =>
      import('./client-add/client-add.component').then((m) => m.ClientAddComponent),
  },
  {
    path: 'add/:id',
    loadComponent: () =>
      import('./client-add/client-add.component').then((m) => m.ClientAddComponent),
  },
  {
    path: 'renew/:id',
    loadComponent: () =>
      import('./client-add/client-add.component').then((m) => m.ClientAddComponent),
    data: { mode: 'renew' },
  },
  {
    path: 'details/:id',
    loadComponent: () =>
      import('./client-details/client-details.component').then((m) => m.ClientDetailsComponent),
  },
  {
    path: 'view/:id',
    loadComponent: () =>
      import('./client-view/client-view.component').then((m) => m.ClientViewComponent),
  },
  {
    path: 'validation-settings',
    loadComponent: () =>
      import('./client-validation-settings/client-validation-settings.component').then(
        (m) => m.ClientValidationSettingsComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: {
      permissions: {
        only: ['ROLE_CLIENT_VALIDATION_SETTINGS', 'ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN'],
        redirectTo: '/client/list',
      },
    },
  },
  {
    path: 'archive',
    loadComponent: () =>
      import('./client-archive/client-archive.component').then((m) => m.ClientArchiveComponent),
    canActivate: [NgxPermissionsGuard],
    data: {
      permissions: {
        only: ['ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN'],
        redirectTo: '/client/list',
      },
    },
  },
  { path: '', redirectTo: 'list', pathMatch: 'full' },
];
