export type SyncEntityType =
  | 'PARAMETER'
  | 'ARTICLE'
  | 'LOCALITY'
  | 'COMMERCIAL_STOCK'
  | 'CLIENT'
  | 'ACCOUNT'
  | 'DISTRIBUTION'
  | 'RECOVERY'
  | 'ORDER'
  | 'RELIQUAT'
  | 'TONTINE_SESSION'
  | 'TONTINE_PACK'
  | 'TONTINE_MEMBER'
  | 'TONTINE_AMOUNT_HISTORY'
  | 'TONTINE_COLLECTION'
  | 'TONTINE_COLLECTION_CANCEL_REQUEST'
  | 'TONTINE_DELIVERY'
  | 'RM_COLLECTOR_ASSIGN'
  | 'RM_CLIENT_CONTACT'
  | 'RM_CREDIT_FIELD_CONTROL'
  | 'RM_TONTINE_FIELD_CONTROL'
  | 'RM_TONTINE_CARNET_VERIFICATION'
  | 'RM_CREDIT_CARNET_VERIFICATION'
  | 'RM_SOCIETY_SHARE'
  | 'RM_CLOSE_CREDIT'
  | 'RM_FIELD_VISIT'
  | 'RM_PAYMENT_PROMISE'
  | 'RM_CASH_REMITTANCE'
  | 'RM_TONTINE_ENROL';

export type LocalSyncState = 'SYNCED' | 'DIRTY_CREATE' | 'DIRTY_UPDATE' | 'CONFLICT' | 'REFUSED';

export type OutboxStatus =
  | 'PENDING'
  | 'IN_FLIGHT'
  | 'ACKED'
  | 'FAILED_RETRYABLE'
  | 'FAILED_PERMANENT'
  | 'BLOCKED_BY_PARENT'
  | 'CONFLICT';

export interface SyncCapabilitiesResponse {
  protocolVersion: number;
  retentionDays: number;
  historyWindowDays: number;
  maxBatchSize: number;
  latestCursor: number;
  serverTimeUtc: string;
  bootstrapOrder: SyncEntityType[];
}

export interface SyncRecord {
  entityType: SyncEntityType;
  uid: string;
  serverId: number | null;
  serverSeq: number;
  payload: Record<string, any>;
}

export interface SyncDelete {
  entityType: SyncEntityType;
  uid: string;
  serverId: number | null;
  serverSeq: number;
}

export interface BootstrapResponse {
  entityType: SyncEntityType;
  snapshotCursor: number;
  items: SyncRecord[];
  nextAfterId: number | null;
  hasMore: boolean;
  serverTimeUtc: string;
}

export interface PullResponse {
  nextCursor: number;
  hasMore: boolean;
  upserts: SyncRecord[];
  deletes: SyncDelete[];
  serverTimeUtc: string;
}

export interface PushMutationPayload {
  mutationId: string;
  aggregateType: SyncEntityType;
  aggregateUid: string;
  operation: string;
  payload: Record<string, any>;
  dirtyFields?: string[];
  baseServerSeq?: number;
  operationConsentCode?: string | null;
}

export interface PushRequest {
  syncConsentCode?: string | null;
  deviceId?: string | null;
  mutations: PushMutationPayload[];
}

export interface PushMutationResult {
  mutationId: string;
  status: 'APPLIED' | 'REJECTED' | 'CONFLICT';
  uid: string;
  serverId: number | null;
  serverSeq: number | null;
  canonicalEntity: SyncRecord | null;
  errorCode: string | null;
  errorMessage: string | null;
  existingEntityUid: string | null;
  mergedFields: string[];
  serverOverriddenFields: string[];
}

export interface PushResponse {
  serverTimeUtc: string;
  latestCursor: number;
  results: PushMutationResult[];
}

export interface OutboxMutation {
  mutationId: string;
  commercialUsername: string;
  aggregateType: SyncEntityType;
  aggregateUid: string;
  operation: string;
  payload: Record<string, any>;
  dirtyFields: string[];
  dependsOnUid: string | null;
  baseServerSeq: number;
  status: OutboxStatus;
  priority: number;
  retryCount: number;
  nextRetryAt: string | null;
  lastErrorCode: string | null;
  lastErrorMessage: string | null;
  existingEntityUid: string | null;
  operationConsentCode: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SyncCursorState {
  commercialUsername: string;
  scope: string;
  cursor: number;
  bootstrapState: 'NONE' | 'IN_PROGRESS' | 'DONE';
  bootstrapEntity: SyncEntityType | null;
  bootstrapAfterId: number;
  snapshotCursor: number;
  lastSyncedAt: string | null;
}

export interface SyncConflictRecord {
  conflictId: string;
  commercialUsername: string;
  entityType: SyncEntityType;
  entityUid: string;
  localSnapshot: Record<string, any> | null;
  serverSnapshot: Record<string, any> | null;
  overriddenFields: string[];
  resolution: 'AUTO_SERVER_WINS' | 'OPEN' | 'RESOLVED';
  createdAt: string;
}

export interface MediaOutboxItem {
  mediaId: string;
  commercialUsername: string;
  entityType: 'CLIENT';
  entityUid: string;
  fieldName: 'profilPhoto' | 'cardPhoto';
  localFilePath: string;
  cardType?: string | null;
  cardNumber?: string | null;
  status: 'PENDING' | 'ACKED' | 'FAILED';
  retryCount: number;
  lastError: string | null;
  createdAt: string;
}

export type SyncEnginePhase = 'IDLE' | 'BOOTSTRAPPING' | 'PUSHING' | 'PULLING' | 'MEDIA' | 'ERROR';

export interface SyncEngineProgress {
  phase: SyncEnginePhase;
  message: string;
  percentage: number;
  processedItems: number;
  totalItems: number;
  currentEntity?: SyncEntityType | null;
  lastSyncedAt?: string | null;
  lastError?: string | null;
}

export interface SyncCycleSummary {
  success: boolean;
  pushedApplied: number;
  pushedRejected: number;
  pulledUpserts: number;
  pulledDeletes: number;
  rebootstrapped: boolean;
  domainsChanged: SyncEntityType[];
  serverOverriddenNoticeCount: number;
  durationMs: number;
  errors: Array<{ mutationId?: string; entityType?: string; message: string }>;
}

/** Priorités canoniques du DAG d'envoi (parents et clôtures avant enfants). */
export const MUTATION_PRIORITIES: Record<string, number> = {
  'CLIENT:RENEW': 10,
  'LOCALITY:CREATE': 15,
  'CLIENT:CREATE': 20,
  'CLIENT:UPDATE_INFO': 25,
  'CLIENT:UPDATE_LOCATION': 26,
  'ACCOUNT:CREATE': 30,
  'ACCOUNT:UPDATE': 32,
  'ORDER:CREATE': 35,
  'RECOVERY:CREATE_CLOSING': 40,
  'DISTRIBUTION:CREATE': 50,
  'RECOVERY:CREATE': 60,
  'RELIQUAT:ADD_DELTA': 65,
  'RELIQUAT:CONSUME_DELTA': 66,
  'TONTINE_MEMBER:CREATE': 70,
  'TONTINE_MEMBER:UPDATE': 72,
  'TONTINE_COLLECTION:CREATE': 75,
  'TONTINE_COLLECTION_CANCEL_REQUEST:CREATE': 76,
  'TONTINE_MEMBER:ADJUST_SOCIETY_SHARE': 78,
  'TONTINE_DELIVERY:CREATE': 80,
  'TONTINE_DELIVERY:CREATE_AND_DELIVER': 80,
  'TONTINE_DELIVERY:REPLACE_ITEMS': 82,
  'TONTINE_DELIVERY:DELIVER': 85,
  'RM_COLLECTOR_ASSIGN:ASSIGN': 15,
  'RM_CLIENT_CONTACT:UPDATE': 20,
  'RM_CREDIT_FIELD_CONTROL:CREATE': 30,
  'RM_TONTINE_FIELD_CONTROL:CREATE': 35,
  'RM_TONTINE_CARNET_VERIFICATION:SET': 40,
  'RM_CREDIT_CARNET_VERIFICATION:SET': 45,
  'RM_SOCIETY_SHARE:ADJUST': 50,
  'RM_CLOSE_CREDIT:CLOSE': 60,
  'RM_FIELD_VISIT:CREATE': 55,
  'RM_PAYMENT_PROMISE:CREATE': 56,
  'RM_CASH_REMITTANCE:SUBMIT': 57,
  'RM_TONTINE_ENROL:CREATE': 58
};

export function resolveMutationPriority(aggregateType: SyncEntityType, operation: string): number {
  const key = `${aggregateType}:${operation.toUpperCase()}`;
  return MUTATION_PRIORITIES[key] ?? 50;
}
