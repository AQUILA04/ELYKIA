// Types TypeScript pour le module Order Management
// Basé sur la spécification UX et les besoins fonctionnels

export interface OrderClientDetail extends OrderClient {
  readonly fullName?: string;
  readonly collector?: string;
  readonly tontineCollector?: string;
  readonly agencyCollector?: string;
  readonly recoveryCollector?: string | null;
  readonly clientType?: string;
  readonly accountId?: number;
}

export interface Order {
  readonly id: number;
  readonly client: OrderClientDetail;
  readonly orderDate: string; // Format ISO: "2025-10-09T01:48:14.127181"
  readonly totalAmount: number;
  readonly totalPurchasePrice?: number;
  readonly status: OrderStatus;
  readonly source?: OrderSource;
  readonly items?: readonly OrderItem[];
  readonly operationConsentCode?: string | null;
  readonly confirmedAmount?: number;
  readonly syncConsentCode?: string | null;
  readonly createdAt?: string;
  readonly updatedAt?: string;
  readonly createdBy?: string;
  readonly commercial?: string;
  readonly activeStockRequest?: ActiveStockRequestInfo | null;
}

export interface PendingStockArticleLine {
  readonly name: string;
  readonly quantity: number;
}

export interface PendingStockRequestGroup {
  readonly collector: string;
  readonly orderIds: number[];
  readonly articles: PendingStockArticleLine[];
}

export interface PendingStockRequestPreview {
  readonly orderCount: number;
  readonly groups: PendingStockRequestGroup[];
}

export interface ActiveStockRequestInfo {
  readonly id: number;
  readonly reference: string;
  readonly status: string;
}

export interface OrderItem {
  readonly id: number;
  readonly article: OrderArticle;
  readonly quantity: number;
  readonly unitPrice: number;
}

export interface OrderStatusHistory {
  readonly id: number;
  readonly orderId: number;
  readonly oldStatus: OrderStatus;
  readonly newStatus: OrderStatus;
  readonly changeTimestamp: string;
  readonly changedBy: string;
  readonly notes?: string;
}

export interface OrderKPI {
  readonly pendingOrders: number;
  readonly potentialValue: number;
  readonly acceptanceRate: number;
  readonly acceptedPipelineValue: number;
  readonly potentialProfit: number;
  readonly totalOrders: number;
  readonly monthlyGrowth: number;
}

export interface OrderClient {
  readonly id: number;
  readonly code?: string;
  readonly firstname: string;
  readonly lastname: string;
  readonly phone?: string;
  readonly address?: string;
  readonly cardID?: string;
  readonly cardType?: string;
  readonly occupation?: string;
  readonly quarter?: string;
  readonly isActive?: boolean;
  readonly creditInProgress?: boolean;
}

export interface OrderArticle {
  readonly id: number;
  readonly code?: string;
  readonly name: string;
  readonly commercialName?: string;
  readonly marque?: string;
  readonly model?: string;
  readonly type?: string;
  readonly description?: string;
  readonly unitPrice?: number;
  readonly purchasePrice?: number;
  readonly sellingPrice?: number;
  readonly creditSalePrice?: number;
  readonly stockQuantity?: number;
  readonly status?: string;
  readonly isActive?: boolean;
  readonly category?: string;
}

// Enums
export enum OrderStatus {
  PENDING = 'PENDING',
  ACCEPTED = 'ACCEPTED',
  /** Prête : la marchandise est dans le stock du commercial. */
  READY = 'READY',
  DENIED = 'DENIED',
  CANCEL = 'CANCEL',
  SOLD = 'SOLD'
}

export enum OrderSource {
  STAFF = 'STAFF',
  CUSTOMER_SPACE = 'CUSTOMER_SPACE'
}

export enum OrderAction {
  VIEW = 'view',
  EDIT = 'edit',
  DELETE = 'delete',
  ACCEPT = 'accept',
  DENY = 'deny',
  SELL = 'sell',
  MARK_READY = 'mark_ready',
  CANCEL = 'cancel',
  STOCK_REQUEST = 'stock_request'
}

// DTOs pour les API calls
export interface CreateOrderDto {
  readonly clientId: number;
  readonly items: readonly CreateOrderItemDto[];
}

export interface CreateOrderItemDto {
  readonly articleId: number;
  readonly quantity: number;
  readonly substitutedFromArticleId?: number | null;
}

export interface UpdateOrderDto {
  readonly clientId?: number;
  readonly items?: readonly CreateOrderItemDto[];
}

export interface UpdateOrderStatusDto {
  readonly orderIds: readonly number[];
  readonly newStatus: OrderStatus;
}

// Interfaces pour les filtres et la recherche
export interface OrderFilters {
  status?: OrderStatus;
  statuses?: OrderStatus[];
  source?: OrderSource;
  clientName?: string;
  commercial?: string;
  dateFrom?: string;
  dateTo?: string;
  minAmount?: number;
  maxAmount?: number;
  searchTerm?: string;
}

export interface OrderActionContext {
  onlineMode?: boolean;
  username?: string | null;
  canDelete?: boolean;
  canDeny?: boolean;
  canRequestStock?: boolean;
}

export interface OrderTableColumn {
  readonly key: keyof Order | 'actions' | 'selection' | 'clientName';
  readonly label: string;
  readonly sortable: boolean;
  readonly type: 'text' | 'currency' | 'date' | 'status' | 'actions' | 'checkbox';
  readonly width?: string;
}

// Interface pour la pagination
export interface OrderPaginationConfig {
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

// Interface pour le tri
export interface OrderSortConfig {
  readonly field: string;
  readonly direction: 'asc' | 'desc';
}

// Réponses API
export interface ApiResponse<T> {
  readonly status: string;
  readonly statusCode: number;
  readonly message: string;
  readonly service: string;
  readonly data: T | null;
}

export interface PaginatedResponse<T> {
  readonly content: readonly T[];
  readonly totalElements: number;
  readonly totalPages: number;
  readonly size: number;
  readonly number: number;
  readonly first: boolean;
  readonly last: boolean;
}

// Configuration des KPIs
export interface KPICardConfig {
  readonly title: string;
  readonly value: string | number;
  readonly icon: string;
  readonly color: 'primary' | 'success' | 'warning' | 'info' | 'danger';
  readonly trend?: {
    readonly value: number;
    readonly direction: 'up' | 'down';
    readonly label: string;
  };
  readonly subtitle?: string;
}

// Configuration des onglets de statut
export interface StatusTabConfig {
  readonly status: OrderStatus | 'ALL';
  readonly label: string;
  readonly icon: string;
  readonly color: string;
  readonly count?: number;
}

// État de l'application Order
export interface OrderState {
  readonly orders: readonly Order[];
  readonly filteredOrders: readonly Order[];
  readonly filters: OrderFilters;
  readonly pagination: OrderPaginationConfig;
  readonly sort: OrderSortConfig;
  readonly loading: boolean;
  readonly error: string | null;
  readonly kpis: OrderKPI | null;
  readonly selectedOrders: readonly number[];
  readonly currentTab: OrderStatus | 'ALL';
}

// Constantes
export const ORDER_CONSTANTS = {
  DEFAULT_PAGE_SIZE: 10,
  MAX_PAGE_SIZE: 100,
  MIN_ORDER_AMOUNT: 1000, // 1000 XOF minimum
  MAX_ORDER_AMOUNT: 10000000, // 10M XOF maximum
  CURRENCY_CODE: 'XOF',
  DATE_FORMAT: 'dd/MM/yyyy',
  DATETIME_FORMAT: 'dd/MM/yyyy HH:mm'
} as const;

// Messages de validation
export const ORDER_VALIDATION_MESSAGES = {
  CLIENT_REQUIRED: 'Veuillez sélectionner un client',
  ITEMS_REQUIRED: 'Veuillez ajouter au moins un article',
  QUANTITY_MIN: 'La quantité doit être supérieure à 0',
  QUANTITY_MAX: 'Quantité maximale dépassée',
  AMOUNT_INVALID: 'Montant invalide',
  AMOUNT_MIN: `Le montant minimum est de ${ORDER_CONSTANTS.MIN_ORDER_AMOUNT} ${ORDER_CONSTANTS.CURRENCY_CODE}`,
  AMOUNT_MAX: `Le montant maximum est de ${ORDER_CONSTANTS.MAX_ORDER_AMOUNT} ${ORDER_CONSTANTS.CURRENCY_CODE}`,
  STATUS_TRANSITION_INVALID: 'Changement de statut non autorisé',
  SELECTION_REQUIRED: 'Veuillez sélectionner au moins une commande',
  ORDER_NOT_FOUND: 'Commande non trouvée',
  ORDER_CANNOT_BE_MODIFIED: 'Cette commande ne peut pas être modifiée dans son état actuel'
} as const;

// Labels des statuts
export const ORDER_STATUS_LABELS = {
  [OrderStatus.PENDING]: 'En Attente',
  [OrderStatus.ACCEPTED]: 'Validée',
  [OrderStatus.READY]: 'Prête',
  [OrderStatus.DENIED]: 'Refusée',
  [OrderStatus.CANCEL]: 'Annulée',
  [OrderStatus.SOLD]: 'Livrée'
} as const;

// Couleurs des statuts
export const ORDER_STATUS_COLORS = {
  [OrderStatus.PENDING]: 'warning',
  [OrderStatus.ACCEPTED]: 'primary',
  [OrderStatus.READY]: 'info',
  [OrderStatus.DENIED]: 'danger',
  [OrderStatus.CANCEL]: 'secondary',
  [OrderStatus.SOLD]: 'success'
} as const;

// Configuration des onglets par défaut
export const DEFAULT_STATUS_TABS: StatusTabConfig[] = [
  {
    status: OrderStatus.PENDING,
    label: 'En Attente',
    icon: 'schedule',
    color: 'warning'
  },
  {
    status: OrderStatus.ACCEPTED,
    label: 'Validées',
    icon: 'check_circle',
    color: 'primary'
  },
  {
    status: OrderStatus.READY,
    label: 'Prêtes',
    icon: 'inventory',
    color: 'info'
  },
  {
    status: OrderStatus.SOLD,
    label: 'Livrées',
    icon: 'local_shipping',
    color: 'success'
  },
  {
    status: 'ALL' as OrderStatus,
    label: 'Autres',
    icon: 'more_horiz',
    color: 'secondary'
  }
];

// Type guards pour la validation runtime
export const isOrder = (obj: any): obj is Order => {
  return obj &&
    typeof obj.id === 'number' &&
    typeof obj.clientId === 'number' &&
    typeof obj.clientName === 'string' &&
    typeof obj.commercial === 'string' &&
    typeof obj.totalAmount === 'number' &&
    Object.values(OrderStatus).includes(obj.status);
};

export const isOrderItem = (obj: any): obj is OrderItem => {
  return obj &&
    typeof obj.id === 'number' &&
    typeof obj.quantity === 'number' &&
    typeof obj.unitPrice === 'number' &&
    obj.article &&
    typeof obj.article.id === 'number' &&
    typeof obj.article.name === 'string';
};

// Utilitaires de validation
export const validateOrderAmount = (amount: number): boolean => {
  return amount >= ORDER_CONSTANTS.MIN_ORDER_AMOUNT && 
         amount <= ORDER_CONSTANTS.MAX_ORDER_AMOUNT;
};

export const validateQuantity = (quantity: number): boolean => {
  return quantity > 0 && Number.isInteger(quantity);
};

export const canModifyOrder = (status: OrderStatus): boolean => {
  return status === OrderStatus.PENDING;
};

export const canDeleteOrder = (status: OrderStatus): boolean => {
  return status === OrderStatus.PENDING || status === OrderStatus.DENIED;
};

export const canAcceptOrder = (status: OrderStatus): boolean => {
  return status === OrderStatus.PENDING;
};

export const canSellOrder = (status: OrderStatus): boolean => {
  return status === OrderStatus.ACCEPTED || status === OrderStatus.READY;
};

/** Une commande acceptée passe « prête » quand le stock du commercial la couvre. */
export const canMarkReady = (status: OrderStatus): boolean => {
  return status === OrderStatus.ACCEPTED;
};

export const canCreateStockRequest = (order: { status: OrderStatus; activeStockRequest?: ActiveStockRequestInfo | null }): boolean => {
  return (order.status === OrderStatus.PENDING || order.status === OrderStatus.ACCEPTED)
    && !order.activeStockRequest;
};

export const canUserCancelOrder = (order: Order, username?: string | null): boolean => {
  const me = username?.trim().toLowerCase();
  if (!me) {
    return false;
  }
  const author = order.createdBy?.trim().toLowerCase();
  const collector = order.client?.collector?.trim().toLowerCase();
  return me === author || me === collector;
};

export const getAvailableActions = (
  order: Order,
  context: OrderActionContext = {}
): OrderAction[] => {
  const status = order.status;
  const actions: OrderAction[] = [OrderAction.VIEW];
  const onlineMode = context.onlineMode === true;

  if (canModifyOrder(status) && !onlineMode) {
    actions.push(OrderAction.EDIT);
  }

  if (context.canDelete && canDeleteOrder(status)) {
    actions.push(OrderAction.DELETE);
  }

  if (canAcceptOrder(status)) {
    actions.push(OrderAction.ACCEPT);
    if (context.canDeny) {
      actions.push(OrderAction.DENY);
    }
  }

  if (context.canRequestStock && canCreateStockRequest(order)) {
    actions.push(OrderAction.STOCK_REQUEST);
  }

  if (canMarkReady(status) && !onlineMode) {
    actions.push(OrderAction.MARK_READY);
  }

  if (canSellOrder(status)) {
    actions.push(OrderAction.SELL);
  }

  if (canUserCancelOrder(order, context.username)
      && status !== OrderStatus.CANCEL
      && status !== OrderStatus.SOLD
      && status !== OrderStatus.ACCEPTED
      && status !== OrderStatus.READY) {
    actions.push(OrderAction.CANCEL);
  }

  return actions;
};

export const formatCurrency = (amount: number): string => {
  return new Intl.NumberFormat('fr-FR', {
    style: 'currency',
    currency: ORDER_CONSTANTS.CURRENCY_CODE,
    minimumFractionDigits: 0,
    maximumFractionDigits: 0
  }).format(amount);
};

export const formatDate = (dateString: string): string => {
  return new Intl.DateTimeFormat('fr-FR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(new Date(dateString));
};

export const formatDateTime = (dateString: string): string => {
  return new Intl.DateTimeFormat('fr-FR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  }).format(new Date(dateString));
};

export const getOrderStatusLabel = (status: OrderStatus): string => {
  return ORDER_STATUS_LABELS[status] || status;
};

export const getOrderStatusColor = (status: OrderStatus): string => {
  return ORDER_STATUS_COLORS[status] || 'secondary';
};

export const calculateItemTotal = (quantity: number, unitPrice: number): number => {
  return quantity * unitPrice;
};

export const getOrderItemTotal = (item: OrderItem): number => {
  return calculateItemTotal(item.quantity, item.unitPrice);
};

export const getOrderItemArticleName = (item: OrderItem): string => {
  return item.article?.commercialName || item.article?.name || '—';
};

export const getOrderItemArticleSubtitle = (item: OrderItem): string | null => {
  const article = item.article;
  if (!article) {
    return null;
  }
  if (article.name && article.commercialName && article.name !== article.commercialName) {
    return article.name;
  }
  const parts = [article.marque, article.model, article.type].filter(Boolean);
  return parts.length > 0 ? parts.join(' · ') : null;
};

export const getOrderClientName = (order: Order): string => {
  const client = order.client;
  if (!client) {
    return 'Client inconnu';
  }
  return client.fullName?.trim()
    || `${client.firstname || ''} ${client.lastname || ''}`.trim()
    || 'Client inconnu';
};

export const getOrderCommercial = (order: Order): string => {
  return order.commercial || order.client?.collector || '—';
};

export const calculateOrderTotal = (items: OrderItem[]): number => {
  return items.reduce((total, item) => total + getOrderItemTotal(item), 0);
};