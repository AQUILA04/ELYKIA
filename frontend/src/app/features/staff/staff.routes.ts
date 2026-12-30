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
      import('./pages/staff-contracts/staff-contracts.component').then((m) => m.StaffContractsComponent),
  },
  {
    path: 'remuneration/scales',
    loadComponent: () =>
      import('./pages/payroll-scales/payroll-scales.component').then((m) => m.PayrollScalesComponent),
  },
  {
    path: 'remuneration/daily',
    loadComponent: () =>
      import('./pages/payroll-daily/payroll-daily.component').then((m) => m.PayrollDailyComponent),
  },
  {
    path: 'remuneration/disputes',
    loadComponent: () =>
      import('./pages/payroll-disputes/payroll-disputes.component').then((m) => m.PayrollDisputesComponent),
  },
  {
    path: 'deductions',
    loadComponent: () =>
      import('./pages/payroll-deductions/payroll-deductions.component').then((m) => m.PayrollDeductionsComponent),
  },
  {
    path: 'payroll',
    loadComponent: () =>
      import('./pages/payroll-runs/payroll-runs.component').then((m) => m.PayrollRunsComponent),
  },
  {
    path: 'exit/:contractId',
    loadComponent: () =>
      import('./pages/staff-exit/staff-exit.component').then((m) => m.StaffExitComponent),
  },
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'personnel',
  },
];
