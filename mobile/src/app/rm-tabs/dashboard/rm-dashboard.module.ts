import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { IonButton, IonChip, IonContent, IonIcon, IonInfiniteScroll, IonInfiniteScrollContent, IonSpinner } from '@ionic/angular';
import { RmDashboardPageRoutingModule } from './rm-dashboard-routing.module';
import { RmDashboardPage } from './rm-dashboard.page';
import { RmCloseSheetModule } from '../../features/rm/close/rm-close-sheet.module';
import { RmFieldControlSheetModule } from '../../features/rm/field-control/rm-field-control-sheet.module';
import { RmSessionBarModule } from '../../features/rm/session-bar/rm-session-bar.module';
import { StatusFrPipe } from '../../shared/pipes/status-fr.pipe';

@NgModule({
  imports: [
    StatusFrPipe,
    CommonModule,
    FormsModule,
    IonButton, IonChip, IonContent, IonIcon, IonInfiniteScroll, IonInfiniteScrollContent, IonSpinner,
    RmDashboardPageRoutingModule,
    RmCloseSheetModule,
    RmFieldControlSheetModule,
    RmSessionBarModule
  ],
  declarations: [RmDashboardPage]
})
export class RmDashboardPageModule {}
