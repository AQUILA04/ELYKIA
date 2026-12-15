import { Routes } from '@angular/router';

export const STAFF_ROUTES: Routes = [
  {
    path: 'personnel',
    loadComponent: () =>
      import('./pages/staff-directory/staff-directory.component').then((m) => m.StaffDirectoryComponent),
  },
  {
    path: 'contracts',
    loadComponent: () =>
      import('./pages/staff-directory/staff-directory.component').then((m) => m.StaffDirectoryComponent),
  },
  {
    path: 'remuneration/scales',
    loadComponent: () =>
      import('./pages/payroll-scales/payroll-scales.component').then((m) => m.PayrollScalesComponent),
  },
  {
    path: 'remuneration/daily',
    loadComponent: () =>
      import('./pages/payroll-runs/payroll-runs.component').then((m) => m.PayrollRunsComponent),
  },
  {
    path: 'deductions',
    loadComponent: () =>
      import('./pages/payroll-runs/payroll-runs.component').then((m) => m.PayrollRunsComponent),
  },
  {
    path: 'payroll',
    loadComponent: () =>
      import('./pages/payroll-runs/payroll-runs.component').then((m) => m.PayrollRunsComponent),
  },
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'personnel',
  },
];
