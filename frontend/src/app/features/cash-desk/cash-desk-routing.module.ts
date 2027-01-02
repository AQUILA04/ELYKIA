import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DailyOperationComponent } from './daily-operation/daily-operation.component';
import { BilletageComponent } from './billetage/billetage.component';

const routes: Routes = [
  { path: 'open', redirectTo: '/finance/day-close' },
  { path: 'daily-operation', component: DailyOperationComponent },
  { path: 'billetage', component: BilletageComponent },
  { path: 'tfj', redirectTo: '/sales/collect' },
  { path: '', redirectTo: '/finance/day-close', pathMatch: 'full' }
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule]
})
export class CashDeskRoutingModule {}
