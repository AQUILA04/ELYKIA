import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';

const TONTINE_VIEW_PERMISSIONS = [
  'ROLE_TONTINE',
  'ROLE_CONSULT_TONTINE',
  'ROLE_EDIT_TONTINE',
  'ROLE_TONTINE_COLLECT',
  'ROLE_TONTINE_ORDER_CREATE',
  'ROLE_TONTINE_ORDER_VALIDATE',
  'ROLE_TONTINE_DELIVER',
  'ROLE_TONTINE_SESSION_MANAGE',
  'ROLE_ADMIN',
];

const viewGuard = {
  permissions: { only: TONTINE_VIEW_PERMISSIONS, redirectTo: '/home' },
};

const collectGuard = {
  permissions: {
    only: ['ROLE_TONTINE_COLLECT', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE', 'ROLE_TONTINE_RM_ENROL', 'ROLE_ADMIN'],
    redirectTo: '/tontine',
  },
};

const settingsGuard = {
  permissions: {
    only: ['ROLE_TONTINE_SETTINGS', 'ROLE_TONTINE_SESSION_MANAGE', 'ROLE_ADMIN'],
    redirectTo: '/tontine',
  },
};

const adminToolsGuard = {
  permissions: {
    only: ['ROLE_CONSULT_TONTINE_COLLECTION_RESET', 'ROLE_RESET_TONTINE_COLLECTIONS', 'ROLE_ADMIN'],
    redirectTo: '/tontine',
  },
};

export const TONTINE_ROUTES: Routes = [
  {
    path: '',
    pathMatch: 'full',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-overview.component').then((m) => m.TontineOverviewComponent),
  },
  {
    path: 'packs',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-catalog.component').then((m) => m.TontinePacksCatalogComponent),
  },
  {
    path: 'packs/tracking',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-tracking.component').then((m) => m.TontinePacksTrackingComponent),
  },
  {
    path: 'packs/needs',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-needs.component').then((m) => m.TontinePacksNeedsComponent),
  },
  {
    path: 'packs/approvals',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-approvals.component').then((m) => m.TontinePacksApprovalsComponent),
  },
  {
    path: 'packs/control',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-control.component').then((m) => m.TontinePacksControlComponent),
  },
  {
    path: 'packs/dashboard',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-packs-dashboard.component').then((m) => m.TontinePacksDashboardComponent),
  },
  {
    path: 'sessions',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-sessions.component').then((m) => m.TontineSessionsComponent),
  },
  {
    path: 'members',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-members.component').then((m) => m.TontineMembersComponent),
  },
  {
    path: 'members/:id',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-member-detail.component').then((m) => m.TontineMemberDetailComponent),
  },
  {
    path: 'enroll',
    canActivate: [NgxPermissionsGuard],
    data: collectGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-enroll.component').then((m) => m.TontineEnrollComponent),
  },
  {
    path: 'collections',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-collections.component').then((m) => m.TontineCollectionsComponent),
  },
  {
    path: 'collections/new',
    canActivate: [NgxPermissionsGuard],
    data: collectGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-collection-form.component').then((m) => m.TontineCollectionFormComponent),
  },
  {
    path: 'carnets',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-carnets.component').then((m) => m.TontineCarnetsComponent),
  },
  {
    path: 'society-share',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-society-share.component').then((m) => m.TontineSocietyShareComponent),
  },
  {
    path: 'delivery-board',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_TONTINE_DELIVERY_BOARD', 'ROLE_ADMIN'], redirectTo: '/tontine' } },
    loadComponent: () =>
      import('./pages/v2/tontine-delivery-board.component').then((m) => m.TontineDeliveryBoardComponent),
  },
  {
    path: 'warehouse-gap',
    canActivate: [NgxPermissionsGuard],
    data: { permissions: { only: ['ROLE_TONTINE_WAREHOUSE_GAP', 'ROLE_ADMIN'], redirectTo: '/tontine' } },
    loadComponent: () =>
      import('./pages/v2/tontine-warehouse-gap.component').then((m) => m.TontineWarehouseGapComponent),
  },
  {
    path: 'orders',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-orders.component').then((m) => m.TontineOrdersComponent),
  },
  {
    path: 'handovers',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-handovers.component').then((m) => m.TontineHandoversComponent),
  },
  {
    path: 'enrolments',
    canActivate: [NgxPermissionsGuard],
    data: collectGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-enrolments.component').then((m) => m.TontineEnrolmentsComponent),
  },
  {
    path: 'inbox',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-inbox.component').then((m) => m.TontineInboxComponent),
  },
  {
    path: 'closure',
    canActivate: [NgxPermissionsGuard],
    data: viewGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-closure.component').then((m) => m.TontineClosureComponent),
  },
  {
    path: 'settings',
    canActivate: [NgxPermissionsGuard],
    data: settingsGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-settings.component').then((m) => m.TontineSettingsComponent),
  },
  {
    path: 'admin-tools',
    canActivate: [NgxPermissionsGuard],
    data: adminToolsGuard,
    loadComponent: () =>
      import('./pages/v2/tontine-admin-tools.component').then((m) => m.TontineAdminToolsComponent),
  },

  // Redirections depuis les anciennes routes (Lot 6 — conservées jusqu'au Lot 8)
  { path: 'collectes', redirectTo: 'collections', pathMatch: 'full' },
  { path: 'livraisons', redirectTo: 'orders', pathMatch: 'full' },
  { path: 'doublons', redirectTo: 'inbox', pathMatch: 'full' },
  { path: 'reset-collectes', redirectTo: 'admin-tools', pathMatch: 'full' },
  { path: 'member/:id', redirectTo: 'members/:id', pathMatch: 'full' },
  { path: 'compare', redirectTo: 'sessions', pathMatch: 'full' },
  { path: 'magasinier', redirectTo: 'handovers', pathMatch: 'full' },
];
