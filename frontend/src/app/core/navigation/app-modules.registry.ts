export type AppModuleId =
  | 'sale'
  | 'tontine'
  | 'clients'
  | 'stock'
  | 'finance'
  | 'equipe'
  | 'pilotage'
  | 'admin';

export interface AppFeatureLink {
  id: string;
  label: string;
  icon: string;
  route: string;
  permissions: readonly string[];
  badgeKey?: string;
  hidden?: boolean;
}

export interface AppModuleSection {
  title: string;
  items: readonly AppFeatureLink[];
}

export interface AppModule {
  id: AppModuleId;
  label: string;
  shortLabel: string;
  icon: string;
  description: string;
  routePrefixes: readonly string[];
  sections: readonly AppModuleSection[];
}

/**
 * Explicit list of application routes that intentionally live outside the 8 business modules
 * (authentication, portal home, global notifications, Elykia IA, personal account security, module dashboards).
 */
export const NON_MODULE_ROUTE_PREFIXES: readonly string[] = [
  '/login',
  '/auth/callback',
  '/license',
  '/home',
  '/chart',
  '/notifications',
  '/ai-chat',
  '/user/change-password',
  '/modules',
  '/my-profile',
  '/my-remuneration',
];

/**
 * Single source of truth for ELYKIA admin navigation:
 * 8 business modules, sections, features, existing URLs, and ROLE_* permissions.
 */
export const APP_MODULES: readonly AppModule[] = [
  {
    id: 'sale',
    label: 'Ventes & Recouvrement',
    shortLabel: 'Ventes',
    icon: 'receipt_long',
    description: 'Crédits, commandes, caisse, échéances, retards, recouvrements, dettes et écarts de carnet.',
    routePrefixes: [
      '/sales',
      '/orders',
      '/stock/credit/rattrapage',
      '/credit',
      '/debts',
      '/carnet-ecarts',
      '/recovery',
    ],
    sections: [
      {
        title: 'Ventes',
        items: [
          {
            id: 'sale.overview',
            label: 'Vue d\'ensemble',
            icon: 'dashboard',
            route: '/sales',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.register',
            label: 'Registre des ventes',
            icon: 'receipt_long',
            route: '/sales/list',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.pos',
            label: 'Point de vente',
            icon: 'point_of_sale',
            route: '/sales/pos',
            permissions: ['ROLE_CASH_REGISTER_SALE'],
          },
          {
            id: 'sale.sessions',
            label: 'Sessions de caisse',
            icon: 'account_balance_wallet',
            route: '/sales/pos/sessions',
            permissions: ['ROLE_CASH_REGISTER_MANAGE'],
          },
          {
            id: 'sale.deliveries',
            label: 'Remises magasin',
            icon: 'local_shipping',
            route: '/sales/deliveries',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_STOCK_MANAGEMENT', 'ROLE_ADMIN'],
          },
          {
            id: 'clients.commandes',
            label: 'Commandes',
            icon: 'shopping_cart',
            route: '/sales/orders',
            permissions: ['ROLE_CONSULT_ORDER', 'ROLE_EDIT_ORDER', 'ROLE_ADMIN'],
            badgeKey: 'clients.commandes',
          },
          {
            id: 'sale.inbox',
            label: 'À traiter',
            icon: 'inbox',
            route: '/sales/inbox',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.day-close',
            label: 'Clôture du jour',
            icon: 'event_available',
            route: '/sales/day-close',
            permissions: ['ROLE_SALE_DAY_CLOSE'],
          },
          {
            id: 'sale.settings',
            label: 'Paramètres des ventes',
            icon: 'tune',
            route: '/sales/settings',
            permissions: ['ROLE_SALE_SETTINGS', 'ROLE_ADMIN'],
          },
          {
            id: 'sale.new',
            label: 'Nouvelle vente à crédit',
            icon: 'add_shopping_cart',
            route: '/sales/new',
            permissions: ['ROLE_EDIT_CREDIT'],
          },
          {
            id: 'sale.articles',
            label: 'Articles vendus',
            icon: 'shopping_bag',
            route: '/sales/sold-articles',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.cancellation',
            label: 'Annulation en masse',
            icon: 'cancel',
            route: '/sales/bulk-cancel',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
          },
        ],
      },
      {
        title: 'Recouvrement',
        items: [
          {
            id: 'sale.late',
            label: 'Portefeuille et retards',
            icon: 'schedule',
            route: '/sales/portfolio',
            permissions: ['ROLE_CONSULT_CREDIT'],
            badgeKey: 'sale.late',
          },
          {
            id: 'sale.due-dates',
            label: 'Échéances',
            icon: 'event',
            route: '/sales/closing',
            permissions: ['ROLE_CONSULT_CREDIT'],
            badgeKey: 'sale.due-dates',
          },
          {
            id: 'sale.collect',
            label: 'Saisir des encaissements',
            icon: 'point_of_sale',
            route: '/sales/collect',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.recoveries',
            label: 'Recouvrements',
            icon: 'payments',
            route: '/sales/recoveries',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.catch-up',
            label: 'Rattrapages',
            icon: 'history',
            route: '/stock/credit/rattrapage',
            permissions: ['ROLE_RATTRAPAGE'],
          },
        ],
      },
      {
        title: 'Recouvrement terrain',
        items: [
          {
            id: 'sale.recovery-cockpit',
            label: 'Cockpit Recouvrement',
            icon: 'dashboard',
            route: '/recovery',
            permissions: ['ROLE_RECOVERY_MANAGER', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN', 'ROLE_REPORT'],
          },
          {
            id: 'sale.recovery-tours',
            label: 'Tournées & Plans du jour',
            icon: 'map',
            route: '/recovery/tours',
            permissions: ['ROLE_RECOVERY_MANAGER', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN'],
          },
          {
            id: 'sale.recovery-promises',
            label: 'Promesses & Relances',
            icon: 'event_note',
            route: '/recovery/promises',
            permissions: ['ROLE_RECOVERY_MANAGER', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN'],
          },
          {
            id: 'sale.recovery-cases',
            label: 'Dossiers & Contentieux',
            icon: 'gavel',
            route: '/recovery/cases',
            permissions: ['ROLE_RECOVERY_MANAGER', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN'],
          },
          {
            id: 'sale.recovery-remittances',
            label: 'Caisse & Remises RM',
            icon: 'point_of_sale',
            route: '/recovery/remittances',
            permissions: ['ROLE_RECOVERY_MANAGER', 'ROLE_FINANCE_REMITTANCE_RECEIVE', 'ROLE_FINANCE_DEPOSIT_RECEIVE', 'ROLE_FINANCE_VIEW', 'ROLE_GESTIONNAIRE', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Contrôle & Portefeuille',
        items: [
          {
            id: 'sale.ledger-gaps',
            label: 'Écarts de carnet',
            icon: 'fact_check',
            route: '/carnet-ecarts',
            permissions: ['ROLE_CONSULT_CREDIT', 'ROLE_ADMIN', 'ROLE_GESTIONNAIRE', 'ROLE_RECOVERY_MANAGER'],
            badgeKey: 'sale.ledger-gaps',
          },
          {
            id: 'sale.debts',
            label: 'Dettes',
            icon: 'account_balance',
            route: '/debts',
            permissions: ['ROLE_DEBT_MANAGEMENT', 'ROLE_ADMIN', 'ROLE_PROMOTER', 'ROLE_STOREKEEPER'],
            badgeKey: 'sale.debts',
          },
          {
            id: 'sale.transfers',
            label: 'Transfert ventes',
            icon: 'swap_horiz',
            route: '/sales/transfers',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
          {
            id: 'sale.former-portfolio',
            label: 'Ancien portefeuille',
            icon: 'archive',
            route: '/sales/former-portfolio',
            permissions: ['ROLE_CONSULT_CREDIT'],
          },
        ],
      },
    ],
  },
  {
    id: 'tontine',
    label: 'Tontine',
    shortLabel: 'Tontine',
    icon: 'savings',
    description: 'Pilotage tontine, sessions par agence, membres, collectes deux dates, part société V3, commandes, remises et clôture automatique.',
    routePrefixes: ['/tontine'],
    sections: [
      {
        title: 'Pilotage',
        items: [
          {
            id: 'tontine.overview',
            label: "Vue d'ensemble",
            icon: 'dashboard',
            route: '/tontine',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Sessions & Membres',
        items: [
          {
            id: 'tontine.sessions',
            label: 'Sessions',
            icon: 'event_repeat',
            route: '/tontine/sessions',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_SESSION_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.members',
            label: 'Membres',
            icon: 'groups',
            route: '/tontine/members',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.enroll',
            label: 'Nouvelle adhésion',
            icon: 'person_add',
            route: '/tontine/enroll',
            permissions: ['ROLE_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_TONTINE_RM_ENROL', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.enrolments',
            label: 'Prises en charge',
            icon: 'how_to_reg',
            route: '/tontine/enrolments',
            permissions: ['ROLE_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_TONTINE_RM_ENROL', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Packs prédéfinis',
        items: [
          {
            id: 'tontine.packs',
            label: "Packs de l'édition",
            icon: 'inventory_2',
            route: '/tontine/packs',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.packs-tracking',
            label: 'Suivi collecte packs',
            icon: 'trending_up',
            route: '/tontine/packs/tracking',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.packs-needs',
            label: 'Besoins en articles',
            icon: 'fact_check',
            route: '/tontine/packs/needs',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.packs-dashboard',
            label: 'Bilan packs',
            icon: 'analytics',
            route: '/tontine/packs/dashboard',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.packs-approvals',
            label: 'Validations packs',
            icon: 'rule',
            route: '/tontine/packs/approvals',
            permissions: ['ROLE_TONTINE_PACK_CHANGE_APPROVE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.packs-control',
            label: 'Inscriptions au contrôle',
            icon: 'fact_check',
            route: '/tontine/packs/control',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Cotisations',
        items: [
          {
            id: 'tontine.collections',
            label: 'Collectes',
            icon: 'savings',
            route: '/tontine/collections',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.collection-new',
            label: 'Saisir une collecte',
            icon: 'add_card',
            route: '/tontine/collections/new',
            permissions: ['ROLE_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_TONTINE_COLLECT', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.carnets',
            label: 'Contrôle de carnet',
            icon: 'fact_check',
            route: '/tontine/carnets',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_CARNET_VERIFY', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.society-share',
            label: 'Part société',
            icon: 'percent',
            route: '/tontine/society-share',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_EDIT_TONTINE', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Commandes & Remises',
        items: [
          {
            id: 'tontine.orders',
            label: 'Commandes',
            icon: 'shopping_bag',
            route: '/tontine/orders',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_ORDER_CREATE', 'ROLE_TONTINE_ORDER_VALIDATE', 'ROLE_ADMIN'],
            badgeKey: 'tontine.livraisons',
          },
          {
            id: 'tontine.handovers',
            label: 'Remises',
            icon: 'local_shipping',
            route: '/tontine/handovers',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_DELIVER', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.delivery-board',
            label: 'Pilotage des livraisons',
            icon: 'dashboard',
            route: '/tontine/delivery-board',
            permissions: ['ROLE_TONTINE_DELIVERY_BOARD', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.warehouse-gap',
            label: 'Manques magasin',
            icon: 'inventory_2',
            route: '/tontine/warehouse-gap',
            permissions: ['ROLE_TONTINE_WAREHOUSE_GAP', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'À traiter & Contrôle',
        items: [
          {
            id: 'tontine.inbox',
            label: 'Demandes et rejets',
            icon: 'inbox',
            route: '/tontine/inbox',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_COLLECTION_CANCEL', 'ROLE_DEL_TONTINE', 'ROLE_ADMIN'],
            badgeKey: 'tontine.inbox',
          },
          {
            id: 'tontine.closure',
            label: 'Clôture de session',
            icon: 'event_available',
            route: '/tontine/closure',
            permissions: ['ROLE_TONTINE', 'ROLE_CONSULT_TONTINE', 'ROLE_TONTINE_SESSION_CLOSE', 'ROLE_TONTINE_SESSION_MANAGE', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Réglages',
        items: [
          {
            id: 'tontine.settings',
            label: 'Paramètres',
            icon: 'settings',
            route: '/tontine/settings',
            permissions: ['ROLE_TONTINE_SETTINGS', 'ROLE_TONTINE_SESSION_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'tontine.admin-tools',
            label: "Outils d'administration",
            icon: 'build',
            route: '/tontine/admin-tools',
            permissions: ['ROLE_CONSULT_TONTINE_COLLECTION_RESET', 'ROLE_RESET_TONTINE_COLLECTIONS', 'ROLE_ADMIN'],
          },
        ],
      },
    ],
  },
  {
    id: 'clients',
    label: 'Clients & Services en ligne',
    shortLabel: 'Clients',
    icon: 'groups',
    description: 'Fichier clients, comptes, inscriptions en ligne et paiements Mobile Money.',
    routePrefixes: [
      '/client-registrations',
      '/client',
      '/account',
      '/customer-payments',
      '/configuration/mobile-money',
    ],
    sections: [
      {
        title: 'Clients & Comptes',
        items: [
          {
            id: 'clients.liste',
            label: 'Clients',
            icon: 'person',
            route: '/client/list',
            permissions: ['ROLE_CONSULT_CLIENT', 'ROLE_EDIT_CLIENT'],
          },
          {
            id: 'clients.comptes',
            label: 'Comptes',
            icon: 'badge',
            route: '/account/list',
            permissions: ['ROLE_ACCOUNT', 'ROLE_EDIT_ACCOUNT'],
          },
          {
            id: 'clients.validation-settings',
            label: 'Validation & Bascule',
            icon: 'verified_user',
            route: '/client/validation-settings',
            permissions: ['ROLE_CLIENT_VALIDATION_SETTINGS', 'ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN'],
          },
          {
            id: 'clients.archive',
            label: 'Archivage des dormants',
            icon: 'archive',
            route: '/client/archive',
            permissions: ['ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Commandes & Services en ligne',
        items: [
          {
            id: 'clients.verification',
            label: 'Clients à vérifier',
            icon: 'verified_user',
            route: '/client-registrations/verify',
            permissions: ['ROLE_VERIFY_CLIENT'],
          },
          {
            id: 'clients.inscriptions',
            label: 'Inscriptions',
            icon: 'how_to_reg',
            route: '/client-registrations',
            permissions: ['ROLE_VALIDATE_CLIENT_REGISTRATION', 'ROLE_CONSULT_CLIENT', 'ROLE_EDIT_CLIENT', 'ROLE_ADMIN'],
            badgeKey: 'clients.inscriptions',
          },
          {
            id: 'clients.paiements',
            label: 'Paiements en ligne',
            icon: 'smartphone',
            route: '/customer-payments',
            permissions: ['ROLE_CONSULT_CLIENT', 'ROLE_EDIT_CLIENT', 'ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
            badgeKey: 'clients.paiements',
          },
          {
            id: 'clients.mobile-money',
            label: 'Configuration Mobile Money',
            icon: 'settings_cell',
            route: '/configuration/mobile-money',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
          },
        ],
      },
    ],
  },
  {
    id: 'stock',
    label: 'Stock & Logistique',
    shortLabel: 'Stock',
    icon: 'inventory_2',
    description: 'Catalogue articles, stock magasin multi-agences, stock commercial, lots FIFO et transferts.',
    routePrefixes: [
      '/article-type',
      '/article',
      '/stock-tontine',
      '/stock',
      '/stock/packs',
      '/inventory',
      '/out',
      '/history',
    ],
    sections: [
      {
        title: 'Magasin',
        items: [
          {
            id: 'stock.tableau-de-bord',
            label: 'Tableau de bord',
            icon: 'dashboard',
            route: '/stock/tableau-de-bord',
            permissions: ['ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.magasin',
            label: 'Stock magasin',
            icon: 'inventory_2',
            route: '/stock/magasin',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.journal',
            label: 'Journal des mouvements',
            icon: 'receipt_long',
            route: '/stock/journal',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.lots',
            label: 'Traçabilité des lots',
            icon: 'qr_code_2',
            route: '/stock/lot-traceability',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Entrées',
        items: [
          {
            id: 'stock.reappro',
            label: 'Réapprovisionnement',
            icon: 'shopping_cart',
            route: '/stock/reappro',
            permissions: ['ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.receptions',
            label: 'Réceptions',
            icon: 'move_to_inbox',
            route: '/stock/receptions',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT'],
          },
        ],
      },
      {
        title: 'Sorties & Commerciaux',
        items: [
          {
            id: 'stock.demandes',
            label: 'Demandes de sortie',
            icon: 'outbox',
            route: '/stock/demandes',
            permissions: ['ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_REPORT'],
            badgeKey: 'stock.demandes',
          },
          {
            id: 'stock.preparation',
            label: 'Préparation et remise',
            icon: 'inventory',
            route: '/stock/demandes',
            permissions: ['ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT'],
          },
          {
            id: 'stock.retours',
            label: 'Retours',
            icon: 'assignment_return',
            route: '/stock/retours',
            permissions: ['ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_REPORT'],
            badgeKey: 'stock.retours',
          },
          {
            id: 'stock.commercial',
            label: 'Stock commercial',
            icon: 'warehouse',
            route: '/stock/my-stock',
            permissions: ['ROLE_STOCK_MANAGEMENT', 'ROLE_STOREKEEPER', 'ROLE_REPORT'],
          },
          {
            id: 'stock.transferts',
            label: 'Transferts inter-agences',
            icon: 'sync_alt',
            route: '/stock/transfers',
            permissions: ['ROLE_STOREKEEPER_MANAGER', 'ROLE_INTER_AGENCY_STOCK_TRANSFER', 'ROLE_ADMIN'],
            badgeKey: 'stock.transferts',
          },
        ],
      },
      {
        title: 'Contrôle',
        items: [
          {
            id: 'stock.inventaires-v2',
            label: 'Campagnes d’inventaire',
            icon: 'fact_check',
            route: '/stock/inventaires',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.inventaires',
            label: 'Inventaires (historique)',
            icon: 'history',
            route: '/inventory/list',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_REPORT'],
          },
          {
            id: 'stock.ajustements',
            label: 'Ajustements',
            icon: 'tune',
            route: '/stock/ajustements',
            permissions: ['ROLE_STOREKEEPER', 'ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.clotures',
            label: 'Clôtures mensuelles',
            icon: 'lock_clock',
            route: '/stock/clotures',
            permissions: ['ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Catalogue & Réglages',
        items: [
          {
            id: 'stock.articles',
            label: 'Articles',
            icon: 'category',
            route: '/article/list',
            permissions: ['ROLE_EDIT_ARTICLE', 'ROLE_STOREKEEPER'],
          },
          {
            id: 'stock.packs',
            label: 'Packs',
            icon: 'inventory_2',
            route: '/stock/packs',
            permissions: ['ROLE_CATALOG_PACK_DRAFT', 'ROLE_CATALOG_PACK_ACTIVATE', 'ROLE_TONTINE_PACK_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'stock.types-articles',
            label: 'Types d’article',
            icon: 'label',
            route: '/article-type',
            permissions: ['ROLE_EDIT_ARTICLE', 'ROLE_STOREKEEPER'],
          },
          {
            id: 'stock.parametres',
            label: 'Paramètres du stock',
            icon: 'settings',
            route: '/stock/parametres',
            permissions: ['ROLE_STOREKEEPER_MANAGER', 'ROLE_REPORT', 'ROLE_ADMIN'],
          },
        ],
      },
    ],
  },
  {
    id: 'finance',
    label: 'Finance & Caisse',
    shortLabel: 'Finance',
    icon: 'account_balance_wallet',
    description: 'Caisse, opérations journalières, dépenses, versements agence et frais de retrait.',
    routePrefixes: [
      '/finance',
      '/configuration/mobile-money/frais-retrait',
      '/cash-desk',
      '/accounting-day',
      '/expense',
      '/operation',
      '/deposit',
    ],
    sections: [
      {
        title: 'Versements',
        items: [
          {
            id: 'finance.vue',
            label: "Vue d'ensemble",
            icon: 'dashboard',
            route: '/finance',
            permissions: ['ROLE_FINANCE_VIEW'],
          },
          {
            id: 'finance.journees',
            label: 'Journées des commerciaux',
            icon: 'calendar_today',
            route: '/finance/days',
            permissions: ['ROLE_FINANCE_VIEW'],
          },
          {
            id: 'finance.guichet',
            label: 'Guichet',
            icon: 'payments',
            route: '/finance/counter',
            permissions: ['ROLE_FINANCE_DEPOSIT_RECEIVE'],
          },
          {
            id: 'finance.versements',
            label: 'Versements',
            icon: 'savings',
            route: '/finance/deposits',
            permissions: ['ROLE_FINANCE_VIEW'],
          },
          {
            id: 'finance.tresorerie',
            label: 'Trésorerie',
            icon: 'account_balance',
            route: '/finance/treasury',
            permissions: ['ROLE_FINANCE_VIEW'],
          },
          {
            id: 'finance.remises',
            label: 'Remises',
            icon: 'swap_horiz',
            route: '/finance/remittances',
            permissions: [
              'ROLE_FINANCE_REMITTANCE_SUBMIT',
              'ROLE_FINANCE_REMITTANCE_RECEIVE',
              'ROLE_FINANCE_SESSION_REMITTANCE_RECEIVE',
            ],
          },
          {
            id: 'finance.remises-rm',
            label: 'Remises Chefs de recouvrement',
            icon: 'account_balance_wallet',
            route: '/recovery/remittances',
            permissions: [
              'ROLE_FINANCE_REMITTANCE_RECEIVE',
              'ROLE_FINANCE_DEPOSIT_RECEIVE',
              'ROLE_FINANCE_VIEW',
            ],
          },
          {
            id: 'finance.arrete',
            label: 'Arrêté de caisse',
            icon: 'event_available',
            route: '/finance/day-close',
            permissions: ['ROLE_FINANCE_VIEW', 'ROLE_FINANCE_CASH_COUNT', 'ROLE_FINANCE_DAY_CLOSE'],
          },
          {
            id: 'finance.cloture-mois',
            label: 'Clôture du mois',
            icon: 'event_busy',
            route: '/finance/month-close',
            permissions: ['ROLE_FINANCE_VIEW', 'ROLE_FINANCE_MONTH_CLOSE'],
          },
          {
            id: 'finance.ecarts',
            label: 'Écarts et avoirs',
            icon: 'balance',
            route: '/finance/gaps',
            permissions: ['ROLE_FINANCE_VIEW', 'ROLE_FINANCE_GAP_DECIDE'],
          },
          {
            id: 'finance.depenses',
            label: 'Dépenses',
            icon: 'payments',
            route: '/finance/expenses',
            permissions: ['ROLE_FINANCE_VIEW', 'ROLE_FINANCE_EXPENSE_PAY'],
          },
        ],
      },
      {
        title: 'Exercice',
        items: [
          {
            id: 'finance.exercice',
            label: 'Clôture de l’exercice',
            icon: 'event_available',
            route: '/finance/year-end',
            permissions: ['ROLE_FINANCE_VIEW'],
          },
          {
            id: 'finance.exercice-parametres',
            label: 'Calendrier de l’exercice',
            icon: 'edit_calendar',
            route: '/finance/year-end/settings',
            permissions: ['ROLE_YEAR_CLOSE'],
          },
        ],
      },
      {
        title: 'Caisse & Journée',
        items: [
          {
            id: 'finance.caisse-ouverture',
            label: 'Ouverture / Fermeture',
            icon: 'point_of_sale',
            route: '/finance/day-close',
            permissions: ['ROLE_OPEN_CASH_DESK', 'ROLE_CLOSE_CASH_DESK'],
          },
          {
            id: 'finance.caisse-operations',
            label: 'Opération journalière',
            icon: 'receipt',
            route: '/cash-desk/daily-operation',
            permissions: ['ROLE_OPEN_CASH_DESK', 'ROLE_CLOSE_CASH_DESK', 'ROLE_CASH_REGISTER_SALE', 'ROLE_CASH_REGISTER_MANAGE'],
          },
          {
            id: 'finance.journee-comptable',
            label: 'Journée comptable',
            icon: 'today',
            route: '/finance/day-close',
            permissions: ['ROLE_OPEN_ACCOUNTING_DAY', 'ROLE_CLOSE_ACCOUNTING_DAY'],
            hidden: true,
          },
        ],
      },
      {
        title: 'Dépenses & Trésorerie',
        items: [
          {
            id: 'finance.depenses-historique',
            label: 'Dépenses',
            icon: 'money_off',
            route: '/finance/expenses',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE', 'ROLE_REPORT', 'ROLE_OPEN_CASH_DESK'],
            hidden: true,
          },
          {
            id: 'finance.types-depense',
            label: 'Types de dépense',
            icon: 'category',
            route: '/finance/expenses',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
          },
          {
            id: 'finance.operations-agence',
            label: 'Opérations agence',
            icon: 'account_balance',
            route: '/finance/treasury',
            permissions: ['ROLE_CONSULT_AGENCY_REPORT', 'ROLE_EDIT_AGENCY_REPORT'],
          },
          {
            id: 'finance.depots',
            label: 'Dépôts agence',
            icon: 'savings',
            route: '/finance/treasury',
            permissions: ['ROLE_CONSULT_AGENCY_DEPOSIT', 'ROLE_EDIT_AGENCY_DEPOSIT'],
          },
          {
            id: 'finance.frais-retrait',
            label: 'Frais de retrait',
            icon: 'percent',
            route: '/configuration/mobile-money/frais-retrait',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
          },
        ],
      },
    ],
  },
  {
    id: 'equipe',
    label: 'Organisation & Équipe',
    shortLabel: 'Équipe',
    icon: 'apartment',
    description: 'Comptes commerciaux, personnel, agences, localités et recrutement.',
    routePrefixes: [
      '/commercial',
      '/gestion',
      '/locality',
      '/recruitment',
      '/equipe',
    ],
    sections: [
      {
        title: 'Commerciaux & Territoire',
        items: [
          {
            id: 'equipe.comptes-commerciaux',
            label: 'Comptes commerciaux',
            icon: 'manage_accounts',
            route: '/commercial/accounts',
            permissions: ['ROLE_MANAGE_COMMERCIAL_STAFF'],
          },
          {
            id: 'equipe.personnel',
            label: 'Personnel commercial',
            icon: 'badge',
            route: '/commercial/staff',
            permissions: ['ROLE_MANAGE_COMMERCIAL_STAFF'],
          },
          {
            id: 'equipe.agences',
            label: 'Agences',
            icon: 'store',
            route: '/gestion/list',
            permissions: ['ROLE_CONSULT_AGENCY_DEPOSIT', 'ROLE_EDIT_AGENCY_DEPOSIT', 'ROLE_ADMIN'],
          },
          {
            id: 'equipe.localites',
            label: 'Localités',
            icon: 'location_on',
            route: '/locality/list',
            permissions: ['ROLE_LOCALITY', 'ROLE_EDIT_LOCALITY'],
          },
        ],
      },
      {
        title: 'Ressources humaines & Paie',
        items: [
          {
            id: 'equipe.annuaire-personnel',
            label: 'Annuaire Personnel & Contrats',
            icon: 'groups',
            route: '/equipe/personnel',
            permissions: ['ROLE_STAFF_VIEW', 'ROLE_STAFF_MANAGE', 'ROLE_ADMIN'],
          },
          {
            id: 'equipe.baremes-paie',
            label: 'Barèmes de commissions',
            icon: 'tune',
            route: '/equipe/remuneration/scales',
            permissions: ['ROLE_PAYROLL_SETTINGS', 'ROLE_PAYROLL_AUDIT', 'ROLE_ADMIN'],
          },
          {
            id: 'equipe.contestations-paie',
            label: 'Contestations de gains',
            icon: 'gavel',
            route: '/equipe/remuneration/disputes',
            permissions: ['ROLE_PAYROLL_VALIDATE', 'ROLE_PAYROLL_PREPARE', 'ROLE_PAYROLL_AUDIT', 'ROLE_ADMIN'],
          },
          {
            id: 'equipe.campagnes-paie',
            label: 'Campagnes de paie',
            icon: 'payments',
            route: '/equipe/payroll',
            permissions: ['ROLE_PAYROLL_PREPARE', 'ROLE_PAYROLL_VALIDATE', 'ROLE_PAYROLL_PAY', 'ROLE_ADMIN'],
          },
          {
            id: 'equipe.recrutement',
            label: 'Recrutement',
            icon: 'work',
            route: '/recruitment/offers',
            permissions: ['ROLE_ADMIN', 'ROLE_RECRUITMENT'],
          },
        ],
      },
    ],
  },
  {
    id: 'pilotage',
    label: 'Pilotage & Rapports',
    shortLabel: 'Pilotage',
    icon: 'monitoring',
    description: 'Pilotage des commerciaux, tableaux de bord BI et rapports mensuels.',
    routePrefixes: ['/report', '/bi'],
    sections: [
      {
        title: 'Rapports & Analytique',
        items: [
          {
            id: 'pilotage.rapport-journalier',
            label: 'Pilotage des commerciaux',
            icon: 'today',
            route: '/report/daily',
            permissions: ['ROLE_REPORT', 'ROLE_ADMIN', 'ROLE_GESTIONNAIRE', 'ROLE_RECOVERY_MANAGER'],
          },
          {
            id: 'pilotage.bi',
            label: 'Tableau de bord BI',
            icon: 'insights',
            route: '/bi',
            permissions: ['ROLE_REPORT'],
          },
          {
            id: 'pilotage.insights',
            label: 'Synthèses 2027 & Rentabilité',
            icon: 'leaderboard',
            route: '/bi/insights',
            permissions: ['ROLE_REPORT', 'ROLE_ADMIN', 'ROLE_GESTIONNAIRE', 'ROLE_PAYROLL_AUDIT'],
          },
          {
            id: 'pilotage.rapports-mensuels',
            label: 'Rapports mensuels',
            icon: 'calendar_month',
            route: '/report/monthly',
            permissions: ['ROLE_REPORT'],
          },
        ],
      },
    ],
  },
  {
    id: 'admin',
    label: 'Administration',
    shortLabel: 'Admin',
    icon: 'admin_panel_settings',
    description: 'Entreprise & Charte, utilisateurs, profils, permissions, audit et paramètres généraux.',
    routePrefixes: [
      '/administration/entreprise',
      '/user',
      '/security',
      '/audit',
      '/parameters',
      '/admin/allocation-migration',
    ],
    sections: [
      {
        title: 'Identité & Configuration',
        items: [
          {
            id: 'admin.entreprise',
            label: 'Entreprise & Charte',
            icon: 'palette',
            route: '/administration/entreprise',
            permissions: ['ROLE_ADMIN'],
          },
          {
            id: 'admin.parametres',
            label: 'Paramètres généraux',
            icon: 'tune',
            route: '/parameters',
            permissions: ['ROLE_ADMIN', 'ROLE_GESTIONNAIRE'],
          },
          {
            id: 'admin.recalcul-parts-societe',
            label: 'Recalcul parts société',
            icon: 'sync_alt',
            route: '/admin/allocation-migration',
            permissions: ['ROLE_ADMIN'],
          },
        ],
      },
      {
        title: 'Accès & Audit',
        items: [
          {
            id: 'admin.utilisateurs',
            label: 'Utilisateurs',
            icon: 'people',
            route: '/user/list',
            permissions: ['ROLE_EDIT_USER', 'ROLE_DEL_USER'],
          },
          {
            id: 'admin.profils',
            label: 'Profils',
            icon: 'shield_person',
            route: '/security/profils',
            permissions: ['ROLE_EDIT_USER'],
          },
          {
            id: 'admin.permissions',
            label: 'Permissions',
            icon: 'key',
            route: '/security/permissions',
            permissions: ['ROLE_EDIT_USER'],
          },
          {
            id: 'admin.audit',
            label: 'Audit espace client',
            icon: 'policy',
            route: '/audit',
            permissions: ['ROLE_AUDIT'],
          },
          {
            id: 'admin.audit-mobile',
            label: 'Audit mobile terrain',
            icon: 'smartphone',
            route: '/audit/mobile',
            permissions: ['ROLE_AUDIT'],
          },
        ],
      },
    ],
  },
];

export function normalizeUrlPath(url: string): string {
  const clean = (url || '/').split('?')[0].split('#')[0];
  return clean.startsWith('/') ? clean : `/${clean}`;
}

/**
 * Resolves the business module owning the given URL (supports `/modules/:moduleId`
 * and every existing feature route using longest-prefix matching).
 */
export function findModuleByUrl(
  url: string,
  modules: readonly AppModule[] = APP_MODULES,
): AppModule | null {
  const path = normalizeUrlPath(url);

  if (path.startsWith('/modules/')) {
    const segment = path.slice('/modules/'.length).split('/')[0];
    return modules.find((m) => m.id === segment) ?? null;
  }

  let bestMatch: { module: AppModule; prefixLen: number } | null = null;
  for (const mod of modules) {
    for (const prefix of mod.routePrefixes) {
      if (path === prefix || path.startsWith(`${prefix}/`)) {
        if (!bestMatch || prefix.length > bestMatch.prefixLen) {
          bestMatch = { module: mod, prefixLen: prefix.length };
        }
      }
    }
  }
  return bestMatch?.module ?? null;
}

export function findFeatureByUrl(
  url: string,
  modules: readonly AppModule[] = APP_MODULES,
): { module: AppModule; feature: AppFeatureLink } | null {
  const path = normalizeUrlPath(url);
  let best: { module: AppModule; feature: AppFeatureLink; len: number } | null = null;

  for (const mod of modules) {
    for (const section of mod.sections) {
      for (const item of section.items) {
        if (path === item.route || path.startsWith(`${item.route}/`)) {
          if (!best || item.route.length > best.len) {
            best = { module: mod, feature: item, len: item.route.length };
          }
        }
      }
    }
  }
  return best ? { module: best.module, feature: best.feature } : null;
}
