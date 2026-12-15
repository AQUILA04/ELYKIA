import { Routes } from '@angular/router';

export const CUSTOMER_PAYMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/customer-payments-list/customer-payments-list.component').then(
        (m) => m.CustomerPaymentsListComponent,
      ),
  },
];
