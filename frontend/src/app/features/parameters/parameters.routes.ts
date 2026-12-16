import { Routes } from '@angular/router';
import { AuthGuard } from '@features/auth/guards/auth.guard';

export const PARAMETERS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./parameter-list/parameter-list.component').then(
        (m) => m.ParameterListComponent,
      ),
    canActivate: [AuthGuard],
  },
];
