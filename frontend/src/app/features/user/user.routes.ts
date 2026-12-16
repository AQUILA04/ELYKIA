import { Routes } from '@angular/router';

export const USER_ROUTES: Routes = [
  {
    path: 'list',
    loadComponent: () =>
      import('./user-list/user-list.component').then((m) => m.UserListComponent),
  },
  {
    path: 'add',
    loadComponent: () =>
      import('./user-add/user-add.component').then((m) => m.UserAddComponent),
  },
  {
    path: 'add/:id',
    loadComponent: () =>
      import('./user-add/user-add.component').then((m) => m.UserAddComponent),
  },
  {
    path: 'details/:id',
    loadComponent: () =>
      import('./user-details/user-details.component').then(
        (m) => m.UserDetailsComponent,
      ),
  },
  {
    path: 'change-password',
    loadComponent: () =>
      import('./change-password/change-password.component').then(
        (m) => m.ChangePasswordComponent,
      ),
  },
  { path: '', redirectTo: 'list', pathMatch: 'full' },
];
