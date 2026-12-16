import { Routes } from '@angular/router';

export const SECURITY_ROUTES: Routes = [
  {
    path: 'profils',
    loadComponent: () =>
      import('./pages/profil-list/profil-list.component').then(
        (m) => m.ProfilListComponent,
      ),
  },
  {
    path: 'profils/add',
    loadComponent: () =>
      import('./pages/profil-form/profil-form.component').then(
        (m) => m.ProfilFormComponent,
      ),
  },
  {
    path: 'profils/edit/:id',
    loadComponent: () =>
      import('./pages/profil-form/profil-form.component').then(
        (m) => m.ProfilFormComponent,
      ),
  },
  {
    path: 'permissions',
    loadComponent: () =>
      import('./pages/permission-list/permission-list.component').then(
        (m) => m.PermissionListComponent,
      ),
  },
  {
    path: 'permissions/add',
    loadComponent: () =>
      import('./pages/permission-form/permission-form.component').then(
        (m) => m.PermissionFormComponent,
      ),
  },
  { path: '', redirectTo: 'profils', pathMatch: 'full' },
];
