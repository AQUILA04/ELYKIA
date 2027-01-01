import { Routes } from '@angular/router';
import { CustomerAuthGuard } from './shared/guards/customer-auth.guard';

/** Routes principales — Espace Client ELYKIA. */
export const routes: Routes = [
  {
    path: '',
    redirectTo: 'auth',
    pathMatch: 'full',
  },
  {
    path: 'auth',
    loadComponent: () => import('./features/auth/auth.page').then(m => m.AuthPage),
  },
  {
    path: 'confidentialite',
    loadComponent: () => import('./features/privacy/privacy.page').then(m => m.PrivacyPage),
  },
  {
    path: 'suppression-compte',
    loadComponent: () =>
      import('./features/account-deletion/account-deletion.page').then(m => m.AccountDeletionPage),
  },
  {
    path: 'home',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/home/home.page').then(m => m.HomePage),
  },
  {
    path: 'dashboard',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/dashboard/dashboard.page').then(m => m.DashboardPage),
  },
  {
    path: 'adhesions',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/adhesions/adhesions.page').then(m => m.AdhesionsPage),
  },
  {
    path: 'purchases',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/purchases/purchases.page').then(m => m.PurchasesPage),
  },
  {
    path: 'purchases/:id',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/purchase-detail/purchase-detail.page').then(m => m.PurchaseDetailPage),
  },
  {
    path: 'purchases/:id/timeline',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/recovery-timeline/recovery-timeline.page').then(m => m.RecoveryTimelinePage),
  },
  {
    path: 'tontines',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/tontines/tontines.page').then(m => m.TontinesPage),
  },
  {
    path: 'tontines/join',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/tontine-join/tontine-join.page').then(m => m.TontineJoinPage),
  },
  {
    path: 'tontines/:id',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/tontine-detail/tontine-detail.page').then(m => m.TontineDetailPage),
  },
  {
    path: 'tontines/:id/timeline',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/tontine-timeline/tontine-timeline.page').then(m => m.TontineTimelinePage),
  },
  {
    path: 'tontines/:id/payment',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/tontine-payment/tontine-payment.page').then(m => m.TontinePaymentPage),
  },
  {
    path: 'payment/:id',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/payment/payment.page').then(m => m.PaymentPage),
  },
  {
    path: 'catalog',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/catalog/catalog.page').then(m => m.CatalogPage),
  },
  {
    path: 'cart',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/cart/cart.page').then(m => m.CartPage),
  },
  {
    path: 'order-confirmation',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/order-confirmation/order-confirmation.page').then(m => m.OrderConfirmationPage),
  },
  {
    path: 'orders',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/orders/orders.page').then(m => m.OrdersPage),
  },
  {
    path: 'orders/:id',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/order-tracking/order-tracking.page').then(m => m.OrderTrackingPage),
  },
  {
    path: 'profile',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/profile/profile.page').then(m => m.ProfilePage),
  },
  {
    path: 'support',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/support/support.page').then(m => m.SupportPage),
  },
  {
    path: 'onboarding',
    canActivate: [CustomerAuthGuard],
    loadComponent: () => import('./features/onboarding/onboarding.page').then(m => m.OnboardingPage),
  },
  {
    path: 'notifications',
    canActivate: [CustomerAuthGuard],
    loadComponent: () =>
      import('./features/notifications/notifications.page').then(m => m.NotificationsPage),
  },
  {
    path: '**',
    redirectTo: 'auth',
  },
];
