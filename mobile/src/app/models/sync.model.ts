// Modèles pour la synchronisation des données

export interface SyncProgress {
  currentPhase: 'localities' | 'cash-check' | 'clients' | 'updated-clients' | 'updated-photo-clients' | 'updated-photo-url-clients' | 'accounts' | 'distributions' | 'recoveries' | 'reliquats' | 'orders' | 'tontine-members' | 'tontine-collections' | 'tontine-deliveries' | 'updates' | 'completed';
  currentStep: string;
  totalItems: number;
  processedItems: number;
  percentage: number;
  errors: SyncError[];
  isActive: boolean;
  canCancel: boolean;
}

export interface SyncError {
  id: string;
  entityType: 'locality' | 'client' | 'distribution' | 'recovery' | 'account' | 'order' | 'tontine-member' | 'tontine-collection' | 'tontine-delivery' | 'rm-close' | 'rm-contact' | 'rm-field-control' | 'rm-tontine-field-control' | 'rm-carnet' | 'rm-credit-carnet' | 'rm-assign';
  entityId: string;
  entityDisplayName: string;
  operation: 'CREATE' | 'UPDATE' | 'DELETE' | 'UPDATE_LOCATION' | 'UPDATE_PHOTO' | 'UPDATE_PHOTO_URL' | 'SKIP';
  errorMessage: string;
  errorCode?: string;
  syncDate: Date;
  retryCount: number;
  canRetry: boolean;
  entityDetails: any;
  requestData?: any;
  responseData?: any;
}

export interface SyncResult {
  success: boolean;
  totalProcessed: number;
  successCount: number;
  errorCount: number;
  errors: SyncError[];
  duration: number;
}

export interface SyncBatchResult {
  localitiesSync: { success: number; errors: number };
  clientsSync: { success: number; errors: number };
  updatedClientsSync: { success: number; errors: number };
  updatedPhotoClientsSync: { success: number; errors: number };
  updatedPhotoUrlClientsSync: { success: number; errors: number };
  distributionsSync: { success: number; errors: number };
  recoveriesSync: { success: number; errors: number };
  accountsSync: { success: number; errors: number };
  ordersSync: { success: number; errors: number };
  tontineMembersSync: { success: number; errors: number };
  tontineCollectionsSync: { success: number; errors: number };
  tontineDeliveriesSync: { success: number; errors: number };
  reliquatsSync?: { success: number; errors: number };
}

export interface IdMapping {
  localId: string;
  serverId: string;
  entityType: 'client' | 'distribution' | 'recovery' | 'account' | 'order' | 'tontine-member' | 'tontine-collection' | 'tontine-delivery';
  syncDate: Date;
}

export interface SyncableEntity {
  id: string;
  isSync: boolean;
  syncDate?: Date;
  serverId?: string;
  isLocal: boolean;
}

export interface SyncStep {
  id: string;
  name: string;
  description: string;
  status: 'pending' | 'active' | 'completed' | 'error';
  progress: number;
  errorMessage?: string;
}

// Interfaces pour les APIs de synchronisation

export interface CashDeskStatus {
  isOpened: boolean;
  id?: number;
  systemBalance?: number;
  realBalance?: number;
  status?: string;
  balanceDifference?: number;
  collector?: string;
  accountingDate?: string;
  ticketingJson?: string;
}

export interface ClientInfoUpdateRequest {
  id: number;
  firstname?: string;
  lastname?: string;
  address: string;
  phone: string;
  cardID: string;
  cardType: string;
  dateOfBirth: string;
  contactPersonName?: string;
  contactPersonPhone?: string;
  contactPersonAddress?: string;
  quarter: string;
  occupation: string;
  latitude?: number;
  longitude?: number;
  mll?: string;
  allowNameUpdate?: boolean;
  phoneVerifiedWithClient?: boolean;
  renew?: boolean;
  capturedAt?: string;
  source?: 'MOBILE' | 'WEB' | 'CUSTOMER_SPACE' | 'AUTOMATIC';
}

export interface ClientSyncRequest {
  address: string;
  cardID: string;
  cardType: string;
  collector: string;
  dateOfBirth: string;
  firstname: string;
  lastname: string;
  occupation: string;
  phone: string;
  quarter: string;
  id: number | null;
  contactPersonName?: string;
  contactPersonPhone?: string;
  contactPersonAddress?: string;
  clientType?: 'CLIENT';
  iddoc?: string;
  profilPhoto?: string;
  longitude?: number;
  latitude?: number;
  mll?: string;
  code?: string;
  profilPhotoUrl?: string;
  cardPhotoUrl?: string;
  profilPhotoThumbUrl?: string;
  cardPhotoThumbUrl?: string;
  city?: string;
  status?: string;
  nic?: string;
  profession?: string;
  tontineCollector?: string;
  agencyCollector?: string;
  profilePicture?: string;
  cardPicture?: string;
  capturedAt?: string;
  phoneVerifiedWithClient?: boolean;
  source?: 'MOBILE' | 'WEB' | 'CUSTOMER_SPACE' | 'AUTOMATIC';
}

export interface AccountSyncRequest {
  id: null; // Toujours null pour création
  accountNumber: string;
  clientId: number; // ID serveur du client
  accountBalance: number;
  status?: string;
}

export interface AccountUpdateRequest {
  id: number;
  accountNumber: string;
  clientId: number;
  accountBalance: number;
  status: string;
}

export interface DistributionSyncRequest {
  articles: {
    articleEntries: Array<{
      articleId: number;
      quantity: number;
      substitutedFromArticleId?: number | null;
    }>;
  };
  clientId: number; // ID serveur du client
  creditId: number; // ID de la sortie (parent)
  advance: number;
  dailyStake: number;
  startDate: string;
  endDate: string;
  totalAmount: number;
  totalAmountPaid: number;
  totalAmountRemaining: number;
  mobile: boolean;
  reference?: string;
  confirmedAmount?: number | null;
  operationConsentCode?: string | null;
  syncConsentCode?: string | null;
  creditPurpose?: 'PERSONAL' | 'BUSINESS' | 'EVENT';
}

export interface OrderSyncRequest {
  clientId: number;
  items: Array<{
    articleId: number;
    quantity: number;
    substitutedFromArticleId?: number | null;
  }>;
  operationConsentCode?: string | null;
  confirmedAmount?: number | null;
  syncConsentCode?: string | null;
}

export interface AccountSyncResponse {
  id: number;
  clientId: number;
  accountNumber: string;
  accountBalance: number;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface OrderSyncResponse {
  id: number;
  // Inclure d'autres champs si nécessaire, basés sur la réponse réelle de l'API
}

export interface DistributionSyncResponse {
  id: number;
  clientId: number;
  totalAmount: number;
  createdAt: string;
  updatedAt: string;
}


export interface DefaultDailyStakeRequest {
  collector: string;
  syncConsentCode?: string | null;
  stakeUnits: Array<{
    creditId: number;
    recoveryId: string;
    reliquatGeneratedAmount?: number;
    reliquatUsedAmount?: number;
    operationConsentCode?: string | null;
    confirmedAmount?: number | null;
    /** Moment réel de la mise sur le terrain (heure locale, sans fuseau). */
    operationDate?: string | null;
  }>;
}

export interface DefaultDailyStakeResponse {
  successRecoveryIds: string[];
  failedRecoveries: Array<{
    recoveryId: string;
    errorMessage: string;
  }>;
}

export interface SpecialDailyStakeRequest {
  collector: string;
  syncConsentCode?: string | null;
  stakeUnits: Array<{
    amount: number;
    creditId: number;
    clientId: number;
    recoveryId: string;
    reliquatGeneratedAmount?: number;
    reliquatUsedAmount?: number;
    operationConsentCode?: string | null;
    confirmedAmount?: number | null;
    /** Moment réel de la mise sur le terrain (heure locale, sans fuseau). */
    operationDate?: string | null;
  }>;
}

export interface SpecialDailyStakeResponse {
  successRecoveryIds: string[];
  failedRecoveries: Array<{
    recoveryId: string;
    errorMessage: string;
  }>;
}

export interface UnifiedRecoveryUnit {
  creditId: number;
  clientId?: number;
  amount: number;
  recoveryId: string;
  reliquatGeneratedAmount?: number;
  reliquatUsedAmount?: number;
  operationConsentCode?: string | null;
  confirmedAmount?: number | null;
  /** Moment réel de l'encaissement sur le terrain (heure locale, sans fuseau). */
  operationDate?: string | null;
}

export interface UnifiedRecoveryBatchRequest {
  collector: string;
  syncConsentCode?: string | null;
  source?: 'MOBILE_SYNC' | 'WEB_TFJ_BATCH';
  recoveries: UnifiedRecoveryUnit[];
}

export interface UnifiedRecoveryBatchResponse {
  successRecoveryIds: string[];
  failedRecoveries: Array<{
    recoveryId: string;
    errorMessage: string;
  }>;
}

// Reliquat Sync
export interface ReliquatSyncUnit {
  clientId: number;
  totalAmount: number;
  lastRecoveryId: string;
  lastAccountedDate: string;
  id: string; // local ID for tracking
}

export interface ReliquatSyncRequest {
  commercialId: string;
  reliquats: ReliquatSyncUnit[];
}

export interface ReliquatSyncResponse {
  successReliquatIds: string[];
}

// Types pour la synchronisation manuelle

export interface SyncSelection {
  entityType: 'client' | 'distribution' | 'recovery' | 'tontine-member' | 'tontine-collection' | 'tontine-delivery';
  selectedIds: string[];
  totalCount: number;
  isSelectAll: boolean;
}

export interface PaginationState {
  page: number;
  size: number;
  totalPages: number;
  totalElements: number;
  loading: boolean;
  hasMore: boolean;
}

export interface ParentSelectionState {
  clients: { data: any[], pagination: PaginationState, loading: boolean };
  distributions: { data: any[], pagination: PaginationState, loading: boolean };
  tontineMembers: { data: any[], pagination: PaginationState, loading: boolean };
  searchQuery: string;
}

export interface ManualSyncState {
  clients: SyncSelection;
  distributions: SyncSelection;
  recoveries: SyncSelection;
  tontineMembers: SyncSelection;
  tontineCollections: SyncSelection;
  tontineDeliveries: SyncSelection;
  isLoading: boolean;
  activeTab: 'clients' | 'distributions' | 'recoveries' | 'tontine-members' | 'tontine-collections' | 'tontine-deliveries' | 'all';
  pagination: {
    clients: PaginationState;
    distributions: PaginationState;
    recoveries: PaginationState;
    tontineMembers: PaginationState;
    tontineCollections: PaginationState;
    tontineDeliveries: PaginationState;
  };
}

// Énumérations

export enum SyncPhase {
  CASH_CHECK = 'cash-check',
  CLIENTS = 'clients',
  DISTRIBUTIONS = 'distributions',
  RECOVERIES = 'recoveries',
  UPDATES = 'updates',
  COMPLETED = 'completed'
}

export enum SyncStatus {
  IDLE = 'idle',
  RUNNING = 'running',
  COMPLETED = 'completed',
  ERROR = 'error',
  CANCELLED = 'cancelled'
}

export enum EntitySyncStatus {
  PENDING = 'pending',
  SYNCING = 'syncing',
  SYNCED = 'synced',
  ERROR = 'error'
}

// Interface pour les logs de synchronisation (base de données)
export interface SyncLogEntry {
  id: string;
  entityType: string;
  entityId: string;
  operation: string;
  status: 'SUCCESS' | 'ERROR' | 'PENDING' | 'RETRYING';
  errorMessage?: string;
  errorCode?: string;
  requestData?: string; // JSON stringifié
  responseData?: string; // JSON stringifié
  syncDate: string;
  retryCount: number;
  lastRetryDate?: string;
  resolvedDate?: string;
  entityDisplayName: string;
  entityDetails: string; // JSON stringifié
}

// ==================== TONTINE SYNC INTERFACES ====================

export interface TontineMemberSyncRequest {
  clientId: number;
  sessionId?: number;
  frequency?: 'DAILY' | 'WEEKLY' | 'MONTHLY';
  amount?: number;
  notes?: string;
  updateScope?: 'GLOBAL' | 'CURRENT_AND_FUTURE' | 'FUTURE_ONLY' | null;
  operationConsentCode?: string | null;
  syncConsentCode?: string | null;
}

export interface TontineCollectionSyncRequest {
  memberId: number;
  amount: number;
  isDeliveryCollection?: boolean;
  deliveryReference?: string | null;
  reference?: string;
  notes?: string;
  operationConsentCode?: string | null;
  confirmedAmount?: number | null;
  syncConsentCode?: string | null;
  collectionDate?: string;
  /** Moment réel de la collecte (heure locale, sans fuseau). Absent pour un rattrapage. */
  operationDate?: string;
  advanceToNextMonth?: boolean;
  catchupDailyStake?: number;
}

export interface TontineDeliverySyncRequest {
  tontineMemberId: number;
  reference?: string | null;
  authenticityCode?: string | null;
  requestDate: any;
  /** Date de livraison prévue (AAAA-MM-JJ), facultative. */
  plannedDeliveryDate?: string | null;
  items: TontineDeliveryItemSyncRequest[];
  operationConsentCode?: string | null;
  syncConsentCode?: string | null;
  /** Part société réelle saisie avec la commande. */
  societyShareAdjustment?: {
    reference: string;
    declaredSocietyShare: number;
    comment?: string | null;
    source: 'DELIVERY_CREATION';
  } | null;
}

export interface TontineDeliveryItemSyncRequest {
  articleId: number;
  quantity: number;
  unitPrice: number;
  salePackMode?: string;
  packCount?: number;
  unitsPerPack?: number;
  substitutedFromArticleId?: number | null;
}

export interface TontineMemberSyncResponse {
  id: number;
  clientId: number;
  tontineSessionId: number;
  totalContribution: number;
  deliveryStatus: string;
  registrationDate: string;
  societyShare?: number;
  availableContribution?: number;
  validatedMonths?: number;
  currentMonthDays?: number;
}

export interface TontineCollectionSyncResponse {
  id: number;
  memberId?: number;
  tontineMember?: { id: number };
  amount: number;
  collectionDate: string;
  reference?: string;
  societyShareAmount?: number;
  contributionMonth?: string;
  advanceToNextMonth?: boolean;
}

export interface TontineDeliverySyncResponse {
  id: number;
  tontineMemberId: number;
  reference?: string;
  authenticityCode?: string;
  totalAmount: number;
  status: string;
  deliveryStatus?: string;
  requestDate: string;
  deliveryDate?: string;
  /** Vrai quand le serveur a ajouté cette commande à celle déjà saisie sur un autre téléphone. */
  mergedIntoExisting?: boolean;
  /** Articles de la commande serveur complète (renvoyés lors d'une fusion). */
  items?: Array<{ articleId: number | string; quantity: number; unitPrice: number; totalPrice: number; articleName?: string }>;
  /** Résultat de la part société saisie avec la commande (validée, corrigée ou refusée). */
  societyShareAdjustment?: {
    outcome: 'ADJUSTED' | 'VALIDATED' | 'REJECTED' | 'RESET';
    message?: string;
    memberSocietyShare?: number;
    memberAvailableContribution?: number;
    memberSocietyShareStatus?: 'AUTO' | 'CONFIRMED' | 'ADJUSTED';
    memberSocietyShareLocked?: boolean;
  } | null;
}
