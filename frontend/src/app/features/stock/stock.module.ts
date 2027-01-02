import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';

import { StockRoutingModule } from './stock-routing.module';
import { StockRequestListComponent } from './pages/stock-request-list/stock-request-list.component';
import { StockRequestCreateComponent } from './pages/stock-request-create/stock-request-create.component';
import { MyStockDashboardComponent } from './pages/my-stock-dashboard/my-stock-dashboard.component';
import { StockTeamComponent } from './pages/stock-team/stock-team.component';
import { StockSheetComponent } from './pages/stock-sheet/stock-sheet.component';
import { StockRegularisationComponent } from './pages/stock-regularisation/stock-regularisation.component';
import { StockTontineTeamComponent } from './components/stock-tontine-team/stock-tontine-team.component';
import { StockArticlePanelComponent } from './components/stock-article-panel/stock-article-panel.component';
import { StockLinkedSalesPanelComponent } from './components/stock-linked-sales-panel/stock-linked-sales-panel.component';
import { ReportUiModule } from '@shared/report-ui/report-ui.module';
import { StockReturnListComponent } from './pages/stock-return-list/stock-return-list.component';
import { StockReturnCreateComponent } from './pages/stock-return-create/stock-return-create.component';
import { SharedModule } from '@shared/shared.module';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { SharedComponentsModule } from '@shared/components/shared-components.module';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatTooltipModule } from '@angular/material/tooltip';
import { NgxSpinnerModule } from 'ngx-spinner';
import { MatFormFieldModule } from '@angular/material/form-field';
import { NgSelectModule } from '@ng-select/ng-select';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatPaginatorModule } from '@angular/material/paginator';
import { SalesDetailsDialogComponent } from './components/sales-details-dialog/sales-details-dialog.component';
import { StockSoldSalesDialogComponent } from './components/stock-sold-sales-dialog/stock-sold-sales-dialog.component';
import { StockMovementDialogComponent } from './components/stock-movement-dialog/stock-movement-dialog.component';
import { MatDialogModule } from '@angular/material/dialog';
import { MatTableModule } from '@angular/material/table';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { StockReceptionListComponent } from './pages/stock-reception-list/stock-reception-list.component';
import { StockReceptionDetailComponent } from './pages/stock-reception-detail/stock-reception-detail.component';
import { StockReceptionValidateDialogComponent } from './components/stock-reception-validate-dialog/stock-reception-validate-dialog.component';
import { RattrapageCreditAddComponent } from './rattrapage/rattrapage-credit-add.component';
import { AlerteFinMoisComponent } from './components/alerte-fin-mois/alerte-fin-mois.component';
import { OptionMoisProchainComponent } from './components/option-mois-prochain/option-mois-prochain.component';
import { StockReturnHistoriqueComponent } from './stock-return-historique/stock-return-historique.component';
import { StockChannelSegmentComponent } from './components/stock-channel-segment/stock-channel-segment.component';
import { MyTontineStockDashboardComponent } from '@features/stock-tontine/pages/my-tontine-stock-dashboard/my-tontine-stock-dashboard.component';
import { TontineStockMovementDialogComponent } from '@features/stock-tontine/components/tontine-stock-movement-dialog/tontine-stock-movement-dialog.component';
import { TontineDeliveryDetailsDialogComponent } from '@features/stock-tontine/components/tontine-delivery-details-dialog/tontine-delivery-details-dialog.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';


@NgModule({
  declarations: [
    StockRequestListComponent,
    StockRequestCreateComponent,
    MyStockDashboardComponent,
    StockTeamComponent,
    StockSheetComponent,
    StockRegularisationComponent,
    StockTontineTeamComponent,
    StockArticlePanelComponent,
    StockLinkedSalesPanelComponent,
    StockReturnListComponent,
    StockReturnCreateComponent,
    SalesDetailsDialogComponent,
    StockSoldSalesDialogComponent,
    StockMovementDialogComponent,
    StockReceptionListComponent,
    StockReceptionDetailComponent,
    StockReceptionValidateDialogComponent,
    RattrapageCreditAddComponent,
    AlerteFinMoisComponent,
    OptionMoisProchainComponent,
    StockReturnHistoriqueComponent,
    StockChannelSegmentComponent,
    MyTontineStockDashboardComponent,
    TontineStockMovementDialogComponent,
    TontineDeliveryDetailsDialogComponent
  ],
  imports: [
    StatusFrPipe,
    CommonModule,
    StockRoutingModule,
    SharedModule,
    FormsModule,
    ReactiveFormsModule,
    SharedComponentsModule,
    ReportUiModule,
    MatIconModule,
    MatButtonModule,
    MatTooltipModule,
    NgxSpinnerModule,
    MatFormFieldModule,
    NgSelectModule,
    MatExpansionModule,
    MatPaginatorModule,
    MatDialogModule,
    MatTableModule,
    MatProgressSpinnerModule
  ]
})
export class StockModule { }
