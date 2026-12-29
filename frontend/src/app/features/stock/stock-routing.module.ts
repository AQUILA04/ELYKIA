import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { StockRequestListComponent } from './pages/stock-request-list/stock-request-list.component';
import { StockRequestCreateComponent } from './pages/stock-request-create/stock-request-create.component';
import { MyStockDashboardComponent } from './pages/my-stock-dashboard/my-stock-dashboard.component';
import { StockTeamComponent } from './pages/stock-team/stock-team.component';
import { StockSheetComponent } from './pages/stock-sheet/stock-sheet.component';
import { StockRegularisationComponent } from './pages/stock-regularisation/stock-regularisation.component';
import { StockReturnListComponent } from './pages/stock-return-list/stock-return-list.component';
import { StockReturnCreateComponent } from './pages/stock-return-create/stock-return-create.component';
import { StockReceptionListComponent } from './pages/stock-reception-list/stock-reception-list.component';
import { StockReceptionDetailComponent } from './pages/stock-reception-detail/stock-reception-detail.component';
import { RattrapageCreditAddComponent } from './rattrapage/rattrapage-credit-add.component';
import { StockReturnHistoriqueComponent } from './stock-return-historique/stock-return-historique.component';

const routes: Routes = [
  {
    path: 'request',
    redirectTo: 'demandes',
    pathMatch: 'full'
  },
  {
    path: 'request/create',
    component: StockRequestCreateComponent
  },
  {
    path: 'request/edit/:id',
    component: StockRequestCreateComponent
  },
  // Nouveau stock commercial (ouvert par le menu). L'ancienne présentation reste sur /classic.
  {
    path: 'my-stock',
    component: StockTeamComponent
  },
  {
    path: 'my-stock/classic',
    component: MyStockDashboardComponent
  },
  {
    path: 'my-stock/:collector/:year/:month',
    component: StockSheetComponent
  },
  {
    path: 'my-stock/:collector/:year/:month/regularisation',
    component: StockRegularisationComponent,
    data: { title: 'Régularisation du stock' }
  },
  {
    path: 'return',
    redirectTo: 'retours',
    pathMatch: 'full'
  },
  {
    path: 'return/create',
    component: StockReturnCreateComponent
  },
  {
    path: 'receptions',
    loadComponent: () =>
      import('./pages/stock-reception-v2/stock-reception-v2-page.component').then(
        (m) => m.StockReceptionV2PageComponent
      ),
  },
  {
    path: 'receptions/classic',
    component: StockReceptionListComponent
  },
  {
    path: 'receptions/:id',
    component: StockReceptionDetailComponent
  },
  {
    path: 'credit/rattrapage',
    component: RattrapageCreditAddComponent,
    data: { title: 'Distribution de rattrapage' }
  },
  {
    path: 'return/historique',
    component: StockReturnHistoriqueComponent,
    data: { title: 'Retour en stock historique' }
  },
  {
    path: 'lot-traceability',
    loadComponent: () =>
      import('./pages/warehouse-lot-traceability/warehouse-lot-traceability.component').then(
        (m) => m.WarehouseLotTraceabilityComponent
      ),
    data: { title: 'Traçabilité & Liquidation des Lots' }
  },
  {
    path: 'tableau-de-bord',
    loadComponent: () =>
      import('./pages/stock-dashboard/stock-dashboard-page.component').then((m) => m.StockDashboardPageComponent),
  },
  {
    path: 'demandes',
    loadComponent: () =>
      import('./pages/stock-demandes/stock-demandes-page.component').then((m) => m.StockDemandesPageComponent),
  },
  {
    path: 'demandes/:id/preparation',
    loadComponent: () =>
      import('./pages/stock-preparation/stock-preparation-page.component').then((m) => m.StockPreparationPageComponent),
  },
  {
    path: 'retours',
    loadComponent: () =>
      import('./pages/stock-retours/stock-retours-page.component').then((m) => m.StockRetoursPageComponent),
  },
  {
    path: 'retours/:id',
    loadComponent: () =>
      import('./pages/stock-retour-controle/stock-retour-controle-page.component').then((m) => m.StockRetourControlePageComponent),
  },
  {
    path: 'transfers',
    loadComponent: () =>
      import('./pages/warehouse-transfer-list/warehouse-transfer-list.component').then(
        (m) => m.WarehouseTransferListComponent
      ),
    data: { title: 'Transferts de Stock Inter-Agences' }
  },
  {
    path: 'magasin',
    loadComponent: () =>
      import('./pages/warehouse-stock-list/warehouse-stock-list.component').then(
        (m) => m.WarehouseStockListComponent
      ),
    data: { title: 'Stock magasin' }
  },
  {
    path: 'magasin/:articleId',
    loadComponent: () =>
      import('./pages/article-stock-detail/article-stock-detail.component').then(
        (m) => m.ArticleStockDetailComponent
      ),
    data: { title: 'Fiche stock article' }
  },
  {
    path: 'journal',
    loadComponent: () =>
      import('./pages/stock-ledger/stock-ledger-page.component').then(
        (m) => m.StockLedgerPageComponent
      ),
    data: { title: 'Journal des mouvements' }
  },
  {
    path: 'reappro',
    loadComponent: () =>
      import('./pages/stock-replenishment/stock-replenishment-page.component').then(
        (m) => m.StockReplenishmentPageComponent
      ),
    data: { title: 'Réapprovisionnement' }
  },
  {
    path: 'inventaires',
    loadComponent: () =>
      import('./pages/stock-counts/stock-counts-page.component').then(
        (m) => m.StockCountsPageComponent
      ),
    data: { title: 'Campagnes d’inventaire' }
  },
  {
    path: 'ajustements',
    loadComponent: () =>
      import('./pages/stock-adjustments/stock-adjustments-page.component').then(
        (m) => m.StockAdjustmentsPageComponent
      ),
    data: { title: 'Ajustements motivés' }
  },
  {
    path: 'clotures',
    loadComponent: () =>
      import('./pages/stock-periods/stock-periods-page.component').then(
        (m) => m.StockPeriodsPageComponent
      ),
    data: { title: 'Clôtures mensuelles' }
  },
  {
    path: 'parametres',
    loadComponent: () =>
      import('./pages/stock-settings/stock-settings-page.component').then(
        (m) => m.StockSettingsPageComponent
      ),
    data: { title: 'Paramètres du stock' }
  },
  {
    path: 'packs',
    loadComponent: () =>
      import('./pages/catalog-packs/catalog-packs-page.component').then(
        (m) => m.CatalogPacksPageComponent
      ),
    data: { title: 'Packs' }
  }
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule]
})
export class StockRoutingModule { }
