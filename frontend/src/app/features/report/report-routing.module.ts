import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';
import { FeatureFlagGuard } from '@shared/guards/feature-flag.guard';
import { FeatureFlags } from '@shared/service/feature-flag.service';
import { ReportComponent } from './report/report.component';
import { MonthlyReportsComponent } from './pages/monthly-reports/monthly-reports.component';
import { ReportCockpitComponent } from './pages/report-cockpit/report-cockpit.component';
import { CommercialSheetComponent } from './pages/commercial-sheet/commercial-sheet.component';
import { ReportRecoveryComponent } from './pages/report-recovery/report-recovery.component';

const routes: Routes = [
  { path: '', component: ReportComponent },
  // Le cockpit reste ici. Les pages d'argent (classique, versements, journal, remise) ouvrent Finance et caisse.
  { path: 'daily', component: ReportCockpitComponent },
  { path: 'daily/classic', redirectTo: '/finance/days' },
  { path: 'daily/commercials/:username', component: CommercialSheetComponent },
  { path: 'daily/deposits', redirectTo: '/finance/deposits' },
  { path: 'daily/journal', redirectTo: '/finance/treasury' },
  { path: 'daily/remittance', redirectTo: '/finance/remittances' },
  // Recouvrement terrain : chef de recouvrement et gestionnaire (la page renvoie les autres profils vers le cockpit).
  { path: 'daily/recovery', component: ReportRecoveryComponent },
  {
    path: 'monthly',
    component: MonthlyReportsComponent,
    canActivate: [NgxPermissionsGuard, FeatureFlagGuard],
    data: {
      featureFlag: FeatureFlags.MonthlyReports,
      permissions: {
        only: ['ROLE_REPORT'],
        redirectTo: '/home',
      },
    },
  },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ReportRoutingModule {}
