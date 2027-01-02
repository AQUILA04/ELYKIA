import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

export const REPORT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./report/report.component').then((m) => m.ReportComponent),
  },
  {
    path: 'daily',
    loadComponent: () =>
      import('./pages/report-cockpit/report-cockpit.component').then(
        (m) => m.ReportCockpitComponent,
      ),
  },
  { path: 'daily/classic', redirectTo: '/finance/days' },
  {
    path: 'daily/commercials/:username',
    loadComponent: () =>
      import('./pages/commercial-sheet/commercial-sheet.component').then(
        (m) => m.CommercialSheetComponent,
      ),
  },
  { path: 'daily/deposits', redirectTo: '/finance/deposits' },
  { path: 'daily/journal', redirectTo: '/finance/treasury' },
  { path: 'daily/remittance', redirectTo: '/finance/remittances' },
  {
    path: 'daily/recovery',
    loadComponent: () =>
      import('./pages/report-recovery/report-recovery.component').then(
        (m) => m.ReportRecoveryComponent,
      ),
  },
  {
    path: 'monthly',
    loadComponent: () =>
      import('./pages/monthly-reports/monthly-reports.component').then(
        (m) => m.MonthlyReportsComponent,
      ),
    canActivate: [NgxPermissionsGuard],
    data: {
      permissions: {
        only: ['ROLE_REPORT'],
        redirectTo: '/home',
      },
    },
  },
];
