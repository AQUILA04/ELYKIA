import { Routes } from '@angular/router';
import { NgxPermissionsGuard } from 'ngx-permissions';
import { MainLayoutComponent } from '@layout/shell/main-layout.component';
import { FeatureFlagGuard } from '@shared/guards/feature-flag.guard';
import { FeatureFlags } from '@shared/service/feature-flag.service';
import { AuthGuard } from '@features/auth/guards/auth.guard';
import { AiChatGuard } from '@features/ai-chat/guards/ai-chat.guard';

export const APP_ROUTES: Routes = [
  // Routes publiques plein écran (hors shell header/sidebar)
  {
    path: 'login',
    loadComponent: () =>
      import('@features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'auth/callback',
    loadComponent: () =>
      import('@features/auth/callback/oauth2-callback.component').then(
        (m) => m.OAuth2CallbackComponent,
      ),
  },
  {
    path: 'license',
    loadComponent: () =>
      import('@features/license/reactivate-license/reactivate-license.component').then(
        (m) => m.ReactivateLicenseComponent,
      ),
  },

  // === ROUTES PROTÉGÉES (Shell applicatif authentifié) ===
  {
    path: '',
    component: MainLayoutComponent,
    canActivate: [AuthGuard],
    children: [
      { path: '', redirectTo: 'home', pathMatch: 'full' },

      // Dashboard
      {
        path: 'home',
        loadChildren: () =>
          import('@features/dashboard/dashboard.module').then((m) => m.DashboardModule),
      },
      {
        path: 'chart',
        loadComponent: () =>
          import('@features/dashboard-chart/dashboard-chart.component').then(
            (m) => m.DashboardChartComponent,
          ),
      },

      // Portail des modules & Tableaux de bord par module
      {
        path: 'modules',
        loadChildren: () =>
          import('@features/module-home/module-home.routes').then(
            (m) => m.MODULE_HOME_ROUTES,
          ),
      },

      // Commandes (Order Management)
      {
        path: 'orders',
        loadChildren: () =>
          import('@features/sale/legacy-redirects.routes').then((m) => m.ORDER_REDIRECT_ROUTES),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_CONSULT_CREDIT', 'ROLE_EDIT_CREDIT'],
            redirectTo: '/home',
          },
        },
      },

      // Services en ligne (Espace Client)
      {
        path: 'customer-payments',
        loadChildren: () =>
          import('@features/customer-payments/customer-payments.routes').then(
            (m) => m.CUSTOMER_PAYMENT_ROUTES,
          ),
      },
      {
        path: 'client-registrations',
        loadChildren: () =>
          import('@features/client-registrations/client-registrations.routes').then(
            (m) => m.CLIENT_REGISTRATION_ROUTES,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: [
              'ROLE_VALIDATE_CLIENT_REGISTRATION',
              'ROLE_VERIFY_CLIENT',
              'ROLE_CONSULT_CLIENT',
              'ROLE_EDIT_CLIENT',
              'ROLE_ADMIN',
            ],
            redirectTo: '/home',
          },
        },
      },
      // Recalcul des parts société (suivi des runs, reprise des échecs)
      {
        path: 'admin/allocation-migration',
        loadComponent: () =>
          import('@features/tontine-allocation-admin/allocation-migration-admin.component').then(
            (m) => m.AllocationMigrationAdminComponent,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_ADMIN'],
            redirectTo: '/home',
          },
        },
      },
      {
        path: 'audit/mobile',
        loadChildren: () =>
          import('@features/mobile-activity-audit/mobile-activity-audit.routes').then(
            (m) => m.MOBILE_ACTIVITY_AUDIT_ROUTES,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_AUDIT'],
            redirectTo: '/home',
          },
        },
      },
      {
        path: 'audit',
        loadChildren: () =>
          import('@features/customer-activity-audit/customer-activity-audit.routes').then(
            (m) => m.CUSTOMER_ACTIVITY_AUDIT_ROUTES,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_AUDIT'],
            redirectTo: '/home',
          },
        },
      },
      {
        path: 'notifications',
        loadChildren: () =>
          import('@features/notifications/notifications.module').then(
            (m) => m.NotificationsModule,
          ),
      },

      // BI Dashboard
      {
        path: 'bi',
        loadChildren: () => import('@features/bi/bi.routes').then((m) => m.BI_ROUTES),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_REPORT', 'ROLE_ADMIN', 'ROLE_GESTIONNAIRE', 'ROLE_PAYROLL_AUDIT'],
            redirectTo: '/home',
          },
        },
      },

      // Hub Recouvrement terrain (100% standalone, Lot 4)
      {
        path: 'recovery',
        loadChildren: () =>
          import('@features/recovery/recovery.routes').then((m) => m.RECOVERY_ROUTES),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: [
              'ROLE_RECOVERY_MANAGER',
              'ROLE_GESTIONNAIRE',
              'ROLE_ADMIN',
              'ROLE_REPORT',
              'ROLE_FINANCE_DEPOSIT_RECEIVE',
              'ROLE_FINANCE_REMITTANCE_RECEIVE',
              'ROLE_FINANCE_VIEW',
            ],
            redirectTo: '/home',
          },
        },
      },

      // Elykia IA (100% standalone)
      {
        path: 'ai-chat',
        loadChildren: () =>
          import('@features/ai-chat/ai-chat.routes').then((m) => m.AI_CHAT_ROUTES),
        canActivate: [NgxPermissionsGuard, AiChatGuard],
        data: {
          permissions: {
            only: ['ROLE_AI_CHAT'],
            redirectTo: '/home',
          },
        },
      },

      // Tontine (Lot 6 : 100% standalone, 15 écrans v2 + redirections legacy)
      {
        path: 'tontine',
        loadChildren: () =>
          import('@features/tontine/tontine.routes').then((m) => m.TONTINE_ROUTES),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: [
              'ROLE_TONTINE',
              'ROLE_EDIT_TONTINE',
              'ROLE_CONSULT_TONTINE',
              'ROLE_TONTINE_COLLECT',
              'ROLE_TONTINE_ORDER_CREATE',
              'ROLE_TONTINE_ORDER_VALIDATE',
              'ROLE_TONTINE_DELIVER',
              'ROLE_TONTINE_SESSION_MANAGE',
              'ROLE_TONTINE_SESSION_CLOSE',
              'ROLE_TONTINE_SESSION_REOPEN',
              'ROLE_TONTINE_COLLECTION_CANCEL',
              'ROLE_TONTINE_SETTLE_MEMBER',
              'ROLE_TONTINE_SETTINGS',
              'ROLE_ADMIN',
            ],
            redirectTo: '/home',
          },
        },
      },

      // Stock Commercial & redirection legacy Stock Tontine
      {
        path: 'stock',
        loadChildren: () =>
          import('@features/stock/stock.module').then((m) => m.StockModule),
      },
      {
        path: 'stock-tontine',
        loadChildren: () =>
          import('@features/stock/stock-legacy-redirect.module').then(
            (m) => m.StockLegacyRedirectModule,
          ),
      },

      // Catalogue & Référentiels
      {
        path: 'article',
        loadChildren: () =>
          import('@features/article/article.module').then((m) => m.ArticleModule),
      },
      {
        path: 'article-type',
        loadChildren: () =>
          import('@features/article-type/article-type.module').then(
            (m) => m.ArticleTypeModule,
          ),
      },
      {
        path: 'locality',
        loadChildren: () =>
          import('@features/locality/locality.module').then((m) => m.LocalityModule),
      },

      {
        path: 'finance',
        loadChildren: () =>
          import('@features/finance/finance.routes').then((m) => m.FINANCE_ROUTES),
      },

      // Ventes, Crédits, Dettes, Écarts Carnet
      {
        path: 'sales',
        loadChildren: () =>
          import('@features/sale/sale.routes').then((m) => m.SALE_ROUTES),
      },
      {
        path: 'credit',
        loadChildren: () =>
          import('@features/sale/legacy-redirects.routes').then((m) => m.CREDIT_REDIRECT_ROUTES),
      },
      {
        path: 'debts',
        loadChildren: () =>
          import('@features/debt/debt.module').then((m) => m.DebtModule),
      },
      {
        path: 'carnet-ecarts',
        loadChildren: () =>
          import('@features/carnet-ecart/carnet-ecart.module').then(
            (m) => m.CarnetEcartModule,
          ),
      },

      // Clients, Comptes, Utilisateurs, Commerciaux
      {
        path: 'account',
        loadChildren: () =>
          import('@features/account/account.routes').then((m) => m.ACCOUNT_ROUTES),
      },
      {
        path: 'client',
        loadChildren: () =>
          import('@features/client/client.routes').then((m) => m.CLIENT_ROUTES),
      },
      {
        path: 'user',
        loadChildren: () =>
          import('@features/user/user.routes').then((m) => m.USER_ROUTES),
      },
      {
        path: 'commercial',
        loadChildren: () =>
          import('@features/commercial/commercial.module').then(
            (m) => m.CommercialModule,
          ),
      },

      // Finance, Caisse, Inventaire, Opérations, Rapports
      {
        path: 'accounting-day',
        loadChildren: () =>
          import('@features/finance/legacy-redirects.routes').then(
            (m) => m.ACCOUNTING_DAY_REDIRECT_ROUTES,
          ),
      },
      {
        path: 'cash-desk',
        loadChildren: () =>
          import('@features/cash-desk/cash-desk.module').then((m) => m.CashDeskModule),
      },
      {
        path: 'inventory',
        loadChildren: () =>
          import('@features/inventory/inventory.module').then((m) => m.InventoryModule),
      },
      {
        path: 'gestion',
        loadChildren: () =>
          import('@features/gestion/gestion.module').then((m) => m.GestionModule),
      },
      {
        path: 'operation',
        loadChildren: () =>
          import('@features/finance/legacy-redirects.routes').then((m) => m.OPERATION_REDIRECT_ROUTES),
      },
      {
        path: 'deposit',
        loadChildren: () =>
          import('@features/finance/legacy-redirects.routes').then((m) => m.DEPOSIT_REDIRECT_ROUTES),
      },
      {
        path: 'out',
        loadChildren: () => import('@features/out/out.module').then((m) => m.OutModule),
      },
      {
        path: 'history',
        loadChildren: () =>
          import('@features/history/history.module').then((m) => m.HistoryModule),
      },
      {
        path: 'report',
        loadChildren: () =>
          import('@features/report/report.routes').then((m) => m.REPORT_ROUTES),
      },
      {
        path: 'expense',
        loadChildren: () =>
          import('@features/finance/legacy-redirects.routes').then((m) => m.EXPENSE_REDIRECT_ROUTES),
      },

      // Administration — Entreprise & Charte graphique
      {
        path: 'administration/entreprise',
        loadChildren: () =>
          import('@features/company-settings/company-settings.routes').then(
            (m) => m.COMPANY_SETTINGS_ROUTES,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_ADMIN'],
            redirectTo: '/home',
          },
        },
      },

      // Sécurité, Paramètres & Configuration Mobile Money
      {
        path: 'security',
        loadChildren: () =>
          import('@features/security/security.routes').then((m) => m.SECURITY_ROUTES),
      },
      {
        path: 'parameters',
        loadChildren: () =>
          import('@features/parameters/parameters.routes').then(
            (m) => m.PARAMETERS_ROUTES,
          ),
      },
      {
        path: 'configuration/mobile-money/frais-retrait',
        loadComponent: () =>
          import(
            '@features/mobile-money-config/withdrawal-fee-grid/withdrawal-fee-grid.component'
          ).then((m) => m.WithdrawalFeeGridComponent),
      },
      {
        path: 'configuration/mobile-money',
        loadComponent: () =>
          import(
            '@features/mobile-money-config/mobile-money-config-list/mobile-money-config-list.component'
          ).then((m) => m.MobileMoneyConfigListComponent),
      },

      // Recrutement
      {
        path: 'recruitment',
        loadChildren: () =>
          import('@features/recruitment/recruitment.module').then(
            (m) => m.RecruitmentModule,
          ),
        canActivate: [NgxPermissionsGuard, FeatureFlagGuard],
        data: {
          featureFlag: FeatureFlags.Recruitment,
          permissions: {
            only: ['ROLE_ADMIN', 'ROLE_RECRUITMENT'],
            redirectTo: '/home',
          },
        },
      },

      // Personnel & Paie (Module Équipe — Étape 4)
      {
        path: 'equipe',
        loadChildren: () =>
          import('@features/staff/staff.routes').then((m) => m.STAFF_ROUTES),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: [
              'ROLE_STAFF_VIEW',
              'ROLE_STAFF_MANAGE',
              'ROLE_PAYROLL_SETTINGS',
              'ROLE_PAYROLL_PREPARE',
              'ROLE_PAYROLL_VALIDATE',
              'ROLE_PAYROLL_PAY',
              'ROLE_PAYROLL_AUDIT',
              'ROLE_ADMIN',
              'ROLE_ROOT',
            ],
            redirectTo: '/home',
          },
        },
      },
      {
        path: 'my-profile',
        loadComponent: () =>
          import('@features/staff/pages/my-profile/my-profile.component').then(
            (m) => m.MyProfileComponent,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_STAFF_SELF_VIEW', 'ROLE_STAFF_VIEW', 'ROLE_ADMIN', 'ROLE_ROOT'],
            redirectTo: '/home',
          },
        },
      },
      {
        path: 'my-remuneration',
        loadComponent: () =>
          import('@features/staff/pages/my-remuneration/my-remuneration.component').then(
            (m) => m.MyRemunerationComponent,
          ),
        canActivate: [NgxPermissionsGuard],
        data: {
          permissions: {
            only: ['ROLE_STAFF_SELF_VIEW', 'ROLE_STAFF_VIEW', 'ROLE_ADMIN', 'ROLE_ROOT'],
            redirectTo: '/home',
          },
        },
      },
    ],
  },
];
