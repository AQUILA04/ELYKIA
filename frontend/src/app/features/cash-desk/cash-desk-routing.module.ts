import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DailyOperationComponent } from './daily-operation/daily-operation.component';
import { BilletageComponent } from './billetage/billetage.component';
import { TFJComponent } from './tfj/tfj.component';

const routes: Routes = [
  { path: 'open', redirectTo: '/finance/day-close' },
  { path: 'daily-operation', component: DailyOperationComponent },
  { path: 'billetage', component: BilletageComponent },
  { path: 'tfj', component: TFJComponent },
  { path: '', redirectTo: '/finance/day-close', pathMatch: 'full' }
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule]
})
export class CashDeskRoutingModule {}
