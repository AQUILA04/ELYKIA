import {
  IonButton,
  IonChip,
  IonContent,
  IonIcon,
  IonItem,
  IonLabel,
  IonList,
  IonSpinner,
} from '@ionic/angular';
import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { DashboardPage } from './dashboard.page';
import { ExploreContainerComponentModule } from '../../explore-container/explore-container.module';

import { DashboardPageRoutingModule } from './dashboard-routing.module';
import { RouterModule } from '@angular/router';

@NgModule({
  imports: [
    IonButton, IonChip, IonContent, IonIcon, IonItem, IonLabel, IonList, IonSpinner,
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    ExploreContainerComponentModule,
    DashboardPageRoutingModule,
    RouterModule
  ],
  declarations: [DashboardPage]
})
export class DashboardPageModule {}