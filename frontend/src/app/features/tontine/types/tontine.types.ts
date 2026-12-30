// Types TypeScript pour le module Tontine Management
// Basé sur la spécification UX et l'API backend

export interface TontineSession {
  readonly id: number;
  readonly name?: string;
  readonly code?: string;
  readonly kind?: 'ANNUAL' | 'EXTRA';
  readonly year: number;
  readonly startDate: string;
  readonly endDate: string;
  readonly status: TontineSessionStatus;
  readonly createdBy?: string;
  readonly createdDate?: string;
  readonly lastModifiedBy?: string;
  readonly lastModifiedDate?: string;
  readonly memberCount?: number;
  readonly totalCollected?: number;
  readonly totalRevenue?: number;
  /** Réajustement de la part société : MANDATORY (obligatoire), OPTIONAL (facultatif), DISABLED (aucun). */
  readonly societyShareAdjustmentMode?: TontineSocietyShareAdjustmentMode;
}

export type TontineSocietyShareAdjustmentMode = 'MANDATORY' | 'OPTIONAL' | 'DISABLED';

export interface TontineMember {
  readonly id: number;
  readonly tontineSession?: TontineSession;
  readonly client: TontineClient;
  readonly totalContribution: number;
  readonly deliveryStatus: TontineMemberDeliveryStatus;
  readonly registrationDate: string;
  readonly delivery?: TontineDelivery;
  readonly createdBy?: string;
  readonly createdDate?: string;
  readonly frequency?: 'DAILY' | 'WEEKLY' | 'MONTHLY';
  readonly amount?: number;
  readonly notes?: string;
  readonly societyShare?: number;
  readonly availableContribution?: number;
  /** Solde net estimé en fin de session. Plafond de la commande. */
  readonly projectedBalance?: number;
  readonly validatedMonths?: number;
  readonly currentMonthDays?: number;
  readonly totalDeliveryCollections?: number;
  readonly clientId?: number; // Added for compatibility
  readonly operationConsentCode?: string;
  readonly syncConsentCode?: string;
  readonly carnetVerified?: boolean;
  readonly carnetVerifiedAt?: string | null;
  readonly carnetVerifiedBy?: string | null;
  /** Vrai lorsqu'un contrôle de carnet terrain a déjà été enregistré. */
  readonly fieldControlled?: boolean;
  /** STAFF | CUSTOMER_SPACE — origine d'inscription du membre */
  readonly registrationSource?: 'STAFF' | 'CUSTOMER_SPACE';
  readonly selfRegistered?: boolean;
  /** Part société saisie (réajustement) ; null = calcul automatique. */
  readonly societyShareOverride?: number | null;
  /** AUTO | CONFIRMED (saisie conforme) | ADJUSTED (saisie différente) */
  readonly societyShareStatus?: TontineSocietyShareStatus;
  /** Validée ou corrigée par le chef de recouvrement : le commercial ne peut plus la changer. */
  readonly societyShareLocked?: boolean;
  /** Part calculée par le système, avant toute saisie. */
  readonly societyShareComputed?: number | null;
}

export type TontineSocietyShareStatus = 'AUTO' | 'CONFIRMED' | 'ADJUSTED';
export type TontineSocietyShareAdjustmentOutcome = 'ADJUSTED' | 'VALIDATED' | 'REJECTED' | 'RESET';
export type TontineSocietyShareAdjustmentSource =
  'WEB_MEMBER' | 'MOBILE_MEMBER' | 'DELIVERY_CREATION' | 'RM_CONTROL' | 'ADMIN_RESET';

export interface AdjustTontineSocietyShareRequest {
  readonly reference?: string;
  readonly declaredSocietyShare: number;
  readonly comment?: string | null;
  readonly source?: TontineSocietyShareAdjustmentSource;
}

/** Une saisie de part société (historique) ; en réponse à une saisie, porte aussi l'état du membre après. */
export interface TontineSocietyShareAdjustment {
  readonly id?: number;
  readonly tontineMemberId: number;
  readonly reference?: string | null;
  readonly deliveryReference?: string | null;
  readonly source: TontineSocietyShareAdjustmentSource;
  readonly outcome: TontineSocietyShareAdjustmentOutcome;
  readonly supervisor?: boolean;
  readonly regularContribution?: number;
  readonly computedSocietyShare?: number;
  readonly previousSocietyShare?: number;
  readonly declaredSocietyShare?: number | null;
  readonly newSocietyShare?: number;
  readonly delta?: number;
  readonly previousAvailable?: number;
  readonly newAvailable?: number;
  readonly comment?: string | null;
  readonly adjustedBy?: string | null;
  readonly adjustedAt?: string;
  readonly memberSocietyShareStatus?: TontineSocietyShareStatus;
  readonly memberSocietyShareLocked?: boolean;
  readonly memberSocietyShare?: number;
  readonly memberAvailableContribution?: number;
  readonly memberProjectedBalance?: number;
  readonly message?: string;
}

export interface TontineCollection {
  readonly id: number;
  readonly tontineMember: TontineMember;
  readonly amount: number;
  readonly collectionDate: string;
  readonly commercialUsername: string;
  readonly createdBy?: string;
  readonly createdDate?: string;
  readonly isDeliveryCollection?: boolean;
  readonly operationConsentCode?: string;
  readonly syncConsentCode?: string;
  readonly confirmedAmount?: number;
}

export interface TontineMemberContributionByCommercial {
  readonly commercialUsername: string;
  readonly collectionsCount: number;
  readonly totalAmount: number;
  readonly currentCollector: boolean;
}

export interface TontineMemberAmountHistory {
  readonly id: number;
  readonly amount: number;
  readonly startDate: string;
  readonly endDate?: string | null;
  readonly creationDate?: string;
  readonly notes?: string | null;
}

export interface TontineMemberAmountHistoryArchive {
  readonly id: number;
  readonly memberId?: number;
  readonly batchId: string;
  readonly amount: number;
  readonly startDate: string;
  readonly endDate?: string | null;
  readonly originalCreationDate?: string;
  readonly archivedAt: string;
  readonly archivedBy: string;
  readonly newAmount: number;
  readonly notes?: string | null;
}

export interface TontineClient {
  readonly id: number;
  readonly code?: string;
  readonly firstname: string;
  readonly lastname: string;
  readonly phone?: string;
  readonly address?: string;
  readonly fullName?: string;
  readonly tontineCollector?: string;
}

export interface TontineDelivery {
  readonly id: number;
  readonly reference?: string;
  readonly tontineMemberId?: number;
  readonly deliveryStatus: TontineMemberDeliveryStatus;
  readonly clientName?: string;
  readonly tontineMember?: TontineMember;
  readonly deliveryDate: string;
  /** Date de livraison prévue (AAAA-MM-JJ), facultative. */
  readonly plannedDeliveryDate?: string | null;
  readonly totalAmount: number;
  readonly remainingBalance: number;
  /** Surplus de pack remis en espèces (mise de 200 et plus). */
  readonly surplusCashAmount?: number | null;
  /** Solde net cotisé (à la remise pour une commande livrée). */
  readonly netContribution?: number;
  /** Reste à payer quand la commande dépasse le solde net. */
  readonly amountDue?: number;
  /** Reliquat à restituer quand la commande est inférieure au solde net. */
  readonly refundableBalance?: number;
  readonly commercialUsername: string;
  readonly items: readonly TontineDeliveryItem[];
  readonly createdBy?: string;
  readonly createdDate?: string;
  readonly overdueSettlementActive?: boolean;
}

export interface TontineDeliveryItem {
  readonly id: number;
  readonly deliveryId: number;
  readonly articleId: number;
  readonly articleName: string;
  readonly articleCode?: string;
  readonly quantity: number;
  readonly unitPrice: number;
  readonly totalPrice: number;
  /** Conditionnement vendu : sert à reprendre la ligne quand on modifie la commande. */
  readonly salePackMode?: 'UNIT' | 'WHOLESALE' | 'HALF_WHOLESALE' | 'CUSTOM' | null;
  readonly packLabel?: string | null;
  readonly packCount?: number | null;
  readonly unitsPerPack?: number | null;
  readonly packPrice?: number | null;
}

export interface Article {
  readonly id: number;
  readonly code: string;
  readonly name: string;
  readonly sellingPrice: number;
  readonly active: boolean;
}

// Enums
export enum TontineSessionStatus {
  ACTIVE = 'ACTIVE',
  CLOSED = 'CLOSED',
  ENDED = 'ENDED'
}

export enum TontineMemberDeliveryStatus {
  SESSION_INPROGRESS = 'SESSION_INPROGRESS',
  PENDING = 'PENDING',
  ORDER_AWAITING = 'ORDER_AWAITING',
  READY = 'READY',
  VALIDATED = 'VALIDATED',
  DELIVERED = 'DELIVERED',
  SETTLED_NO_DELIVERY = 'SETTLED_NO_DELIVERY'
}

// DTOs pour les API calls
export interface CreateTontineMemberDto {
  readonly clientId: number;
  readonly sessionId?: number;
  readonly frequency?: 'DAILY' | 'WEEKLY' | 'MONTHLY';
  readonly amount?: number;
  readonly notes?: string;
  readonly updateScope?: 'GLOBAL' | 'CURRENT_AND_FUTURE' | 'FUTURE_ONLY';
}

export interface CreateTontineCollectionDto {
  readonly memberId: number;
  readonly amount: number;
  readonly reference?: string;
  readonly catchupDailyStake?: number;
  /** Date métier (YYYY-MM-DD) pour une collecte de rattrapage */
  readonly collectionDate?: string;
  readonly notes?: string;
}

export interface UpdateSessionDto {
  readonly name?: string;
  readonly startDate: string;
  readonly endDate: string;
}

export interface CreateTontineSessionDto {
  readonly name: string;
  readonly code?: string;
  readonly startDate: string;
  readonly endDate: string;
  readonly societyShareAdjustmentMode?: TontineSocietyShareAdjustmentMode;
}

export interface CreateDeliveryDto {
  readonly tontineMemberId: number;
  readonly items: DeliveryItemDto[];
  /** Date de livraison prévue (AAAA-MM-JJ), facultative. */
  readonly plannedDeliveryDate?: string;
  /**
   * Part société réelle saisie pendant la commande (facultatif).
   * Appliquée avant le contrôle du plafond, dans la même requête.
   */
  readonly societyShareAdjustment?: AdjustTontineSocietyShareRequest | null;
}

export interface DeliveryItemDto {
  readonly articleId: number;
  readonly quantity: number;
  readonly unitPrice: number;
  readonly salePackMode?: 'UNIT' | 'WHOLESALE' | 'HALF_WHOLESALE' | 'CUSTOM';
  readonly packCount?: number;
  readonly unitsPerPack?: number;
  readonly substitutedFromArticleId?: number | null;
}

// Interfaces pour les filtres
export interface TontineFilters {
  year?: number;
  sessionId?: number;
  commercial?: string;
  deliveryStatus?: TontineMemberDeliveryStatus;
  searchTerm?: string;
}

// Statistiques de session
export interface SessionStats {
  readonly sessionId: number;
  readonly year: number;
  readonly totalMembers: number;
  readonly totalCollected: number;
  readonly averageContribution: number;
  readonly deliveredCount: number;
  readonly pendingCount: number;
  readonly deliveryRate: number;
  readonly totalRevenue: number; // Added totalRevenue
  readonly totalDeliveryCollections: number;
  readonly topCommercials?: readonly TopCommercial[];
}

export interface TontineCatchupPreview {
  readonly collectionDate: string;
  readonly monthStart: string;
  readonly monthEnd: string;
  readonly applicableDailyStake: number;
  readonly monthLocked: boolean;
  readonly existingCollectionsCount: number;
}

export interface TopCommercial {
  readonly username: string;
  readonly memberCount: number;
  readonly totalCollected: number;
}

export interface SessionComparison {
  readonly sessions: readonly SessionStats[];
  readonly comparisonMetrics: ComparisonMetrics;
}

export interface ComparisonMetrics {
  readonly memberGrowth: number;
  readonly collectionGrowth: number;
  readonly bestYear: number;
  readonly worstYear: number;
}

// Interfaces pour la pagination
export interface ApiResponse<T> {
  readonly status: string;
  readonly statusCode: number;
  readonly message: string;
  readonly service: string;
  readonly data: T | null;
}

export interface PaginatedResponse<T> {
  readonly content: readonly T[];
  readonly totalElements?: number;
  readonly totalPages?: number;
  readonly size?: number;
  readonly number?: number;
  readonly page?: {
    readonly size: number;
    readonly number: number;
    readonly totalElements: number;
    readonly totalPages: number;
  };
}

// Interface for query parameters to send to the backend
export interface TontineMemberQueryParams {
  page?: number;
  size?: number;
  sort?: string; // e.g., "client.lastname,asc" or ["client.lastname,asc", "id,desc"]
  search?: string;
  deliveryStatus?: TontineMemberDeliveryStatus;
  commercial?: string;
  carnetVerified?: boolean;
  registrationSource?: 'STAFF' | 'CUSTOMER_SPACE';
  sessionId?: number;
}

// Interface for parameters emitted by the filter bar component
export interface TontineFilterBarParams {
  search?: string;
  deliveryStatus?: TontineMemberDeliveryStatus | 'ALL';
  commercial?: string;
  carnetVerified?: boolean;
  registrationSource?: 'STAFF' | 'CUSTOMER_SPACE';
}

// KPIs
export interface TontineKPI {
  readonly totalMembers: number;
  readonly totalCollected: number;
  readonly totalRevenue: number;
  readonly pendingDeliveries: number;
  readonly completedDeliveries: number;
  readonly averageContribution: number;
  readonly monthlyGrowth: number;
  readonly totalDeliveryCollections: number;
}

// Configuration des KPIs
export interface KPICardConfig {
  readonly title: string;
  readonly value: string | number;
  readonly icon: string;
  readonly color: 'primary' | 'success' | 'warning' | 'info' | 'danger' | 'accent';
  readonly subtitle?: string;
}

// État de l'application Tontine
export interface TontineState {
  readonly members: readonly TontineMember[];
  readonly filteredMembers: readonly TontineMember[];
  readonly filters: TontineFilters;
  // readonly pagination: TontinePaginationConfig; // Removed
  readonly loading: boolean;
  readonly error: string | null;
  readonly kpis: TontineKPI | null;
  readonly currentSession: TontineSession | null;
}

// Constantes
export const TONTINE_CONSTANTS = {
  DEFAULT_PAGE_SIZE: 20,
  MAX_PAGE_SIZE: 100,
  MIN_COLLECTION_AMOUNT: 100,
  MAX_COLLECTION_AMOUNT: 1000000,
  CURRENCY_CODE: 'XOF',
  DATE_FORMAT: 'dd/MM/yyyy',
  DATETIME_FORMAT: 'dd/MM/yyyy HH:mm'
} as const;

// Messages de validation
export const TONTINE_VALIDATION_MESSAGES = {
  CLIENT_REQUIRED: 'Veuillez sélectionner un client',
  AMOUNT_REQUIRED: 'Veuillez saisir un montant',
  AMOUNT_MIN: `Le montant minimum est de ${TONTINE_CONSTANTS.MIN_COLLECTION_AMOUNT} ${TONTINE_CONSTANTS.CURRENCY_CODE}`,
  AMOUNT_MAX: `Le montant maximum est de ${TONTINE_CONSTANTS.MAX_COLLECTION_AMOUNT} ${TONTINE_CONSTANTS.CURRENCY_CODE}`,
  MEMBER_ALREADY_EXISTS: 'Ce client est déjà inscrit à la session en cours',
  MEMBER_NOT_FOUND: 'Membre non trouvé',
  SESSION_NOT_FOUND: 'Session non trouvée',
  DATE_INVALID: 'Date invalide'
} as const;



// Labels des statuts de livraison
export const TONTINE_DELIVERY_STATUS_LABELS = {
  [TontineMemberDeliveryStatus.SESSION_INPROGRESS]: 'Session en cours',
  [TontineMemberDeliveryStatus.PENDING]: 'En attente',
  [TontineMemberDeliveryStatus.ORDER_AWAITING]: 'Commande en attente',
  [TontineMemberDeliveryStatus.READY]: 'Prête',
  [TontineMemberDeliveryStatus.VALIDATED]: 'Validée',
  [TontineMemberDeliveryStatus.DELIVERED]: 'Livrée',
  [TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY]: 'Soldé sans livraison'
} as const;

// Couleurs des statuts de livraison
export const TONTINE_DELIVERY_STATUS_COLORS = {
  [TontineMemberDeliveryStatus.SESSION_INPROGRESS]: 'info',
  [TontineMemberDeliveryStatus.PENDING]: 'warning',
  [TontineMemberDeliveryStatus.ORDER_AWAITING]: 'warning',
  [TontineMemberDeliveryStatus.READY]: 'accent',
  [TontineMemberDeliveryStatus.VALIDATED]: 'accent',
  [TontineMemberDeliveryStatus.DELIVERED]: 'success',
  [TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY]: 'success'
} as const;

// Utilitaires
export const formatCurrency = (amount: number): string => {
  return new Intl.NumberFormat('fr-FR', {
    style: 'currency',
    currency: TONTINE_CONSTANTS.CURRENCY_CODE,
    minimumFractionDigits: 0,
    maximumFractionDigits: 0
  }).format(amount);
};

export const formatDate = (dateString: string): string => {
  if (!dateString) {
    return '';
  }
  return new Intl.DateTimeFormat('fr-FR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(new Date(dateString));
};

export const formatDateTime = (dateString: string): string => {
  if (!dateString) {
    return '';
  }
  return new Intl.DateTimeFormat('fr-FR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  }).format(new Date(dateString));
};

export const getDeliveryStatusLabel = (status: TontineMemberDeliveryStatus): string => {
  return TONTINE_DELIVERY_STATUS_LABELS[status] || status;
};

export const getDeliveryStatusColor = (status: TontineMemberDeliveryStatus): string => {
  return TONTINE_DELIVERY_STATUS_COLORS[status] || 'secondary';
};

export const validateCollectionAmount = (amount: number): boolean => {
  return amount >= TONTINE_CONSTANTS.MIN_COLLECTION_AMOUNT &&
    amount <= TONTINE_CONSTANTS.MAX_COLLECTION_AMOUNT;
};

export const getClientFullName = (client: TontineClient): string => {
  return `${client.firstname} ${client.lastname}`.trim();
};
