/** Taxonomie des événements journalisés sur l'application mobile terrain (Commercial & Chef de recouvrement). */

export type MobileActivityCategory =
  | 'AUTH'
  | 'NAVIGATION'
  | 'SYNC'
  | 'BUSINESS'
  | 'RM_ACTION'
  | 'ERROR';

export type MobileActivityEventType =
  // AUTH
  | 'APP_OPEN'
  | 'LOGIN_ATTEMPT'
  | 'LOGIN_SUCCESS'
  | 'LOGIN_FAILED'
  | 'TOKEN_REFRESH_FAILED'
  | 'SESSION_EXPIRED'
  | 'SESSION_EXPIRED_KEPT_DATA'
  | 'DEVICE_NOT_AUTHORIZED'
  | 'LOGOUT'
  | 'DAILY_CONSENT_ACCEPTED'
  // NAVIGATION
  | 'SCREEN_VIEW'
  // SYNC
  | 'SYNC_BOOTSTRAP_STARTED'
  | 'SYNC_BOOTSTRAP_SUCCESS'
  | 'SYNC_BOOTSTRAP_FAILED'
  | 'SYNC_PULL_SUCCESS'
  | 'SYNC_PULL_FAILED'
  | 'SYNC_PUSH_STARTED'
  | 'SYNC_PUSH_SUCCESS'
  | 'SYNC_PUSH_PARTIAL_ERROR'
  | 'SYNC_PUSH_FAILED'
  | 'SYNC_RETRY_TRIGGERED'
  | 'RM_SYNC_SUCCESS'
  | 'RM_SYNC_FAILED'
  | 'DATA_BACKUP_CREATED'
  | 'DATA_RESTORE_TRIGGERED'
  | 'LOCAL_DATA_CLEANUP_EXECUTED'
  // BUSINESS (Commercial)
  | 'LOCALITY_CREATED'
  | 'CLIENT_CREATED'
  | 'CLIENT_UPDATED'
  | 'CLIENT_RENEWED'
  | 'DISTRIBUTION_CREATED'
  | 'DISTRIBUTION_UPDATED'
  | 'DISTRIBUTION_CANCELLED'
  | 'RECOVERY_RECORDED'
  | 'RELIQUAT_UPDATED'
  | 'ORDER_CREATED'
  | 'ORDER_SOLD'
  | 'TONTINE_ENROLMENT_CREATED'
  | 'TONTINE_COLLECTION_RECORDED'
  | 'TONTINE_DELIVERY_CREATED'
  | 'TONTINE_SOCIETY_SHARE_ADJUSTED'
  | 'STOCK_REQUEST_CREATED'
  | 'STOCK_REQUEST_CANCELLED'
  | 'STOCK_RETURN_CREATED'
  | 'STOCK_RETURN_CANCELLED'
  | 'RECEIPT_PRINTED'
  | 'RECEIPT_PDF_SHARED'
  | 'PAYROLL_DISPUTE_SUBMITTED'
  | 'PAYROLL_ADVANCE_REQUESTED'
  // RM_ACTION (Chef de recouvrement)
  | 'RM_FIELD_VISIT_RECORDED'
  | 'RM_PAYMENT_PROMISE_RECORDED'
  | 'RM_CREDIT_FIELD_CONTROL'
  | 'RM_TONTINE_FIELD_CONTROL'
  | 'RM_CREDIT_CARNET_VERIFIED'
  | 'RM_TONTINE_CARNET_VERIFIED'
  | 'RM_SOCIETY_SHARE_ADJUSTED'
  | 'RM_CLOSE_CREDIT'
  | 'RM_CASH_REMITTANCE_CREATED'
  | 'RM_COLLECTOR_ASSIGNED'
  | 'RM_CLIENT_CONTACT_UPDATED'
  | 'RM_TONTINE_ENROLLED'
  | 'RM_CARNET_GAP_ESCALATED'
  | 'RM_OPERATION_CANCEL_REQUESTED'
  // ERROR
  | 'HTTP_ERROR'
  | 'SQLITE_ERROR'
  | 'APP_ERROR'
  | 'UNHANDLED_REJECTION';

export interface MobileActivityProps {
  entityType?: string | null;
  entityUid?: string | null;
  message?: string | null;
  httpStatus?: number | null;
  screen?: string | null;
  offline?: boolean;
  [key: string]: string | number | boolean | null | undefined;
}

export interface MobileQueuedActivityEvent {
  eventId: string;
  occurredAt: string;
  category: MobileActivityCategory;
  eventType: MobileActivityEventType;
  entityType?: string | null;
  entityUid?: string | null;
  offline: boolean;
  deviceId: string;
  sessionId: string;
  platform: string;
  appVersion: string;
  screen?: string | null;
  httpStatus?: number | null;
  message?: string | null;
  metadata?: Record<string, unknown> | null;
}

export const ANONYMOUS_PRE_AUTH_EVENTS: ReadonlySet<MobileActivityEventType> = new Set<MobileActivityEventType>([
  'APP_OPEN',
  'LOGIN_ATTEMPT',
  'LOGIN_FAILED',
  'DEVICE_NOT_AUTHORIZED',
]);
