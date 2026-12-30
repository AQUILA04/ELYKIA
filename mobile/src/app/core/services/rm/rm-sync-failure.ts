import { SyncErrorService } from '../sync-error.service';

export const RM_SYNC_ENTITY = {
  close: 'rm-close',
  contact: 'rm-contact',
  fieldControl: 'rm-field-control',
  tontineFieldControl: 'rm-tontine-field-control',
  carnet: 'rm-carnet',
  creditCarnet: 'rm-credit-carnet',
  assign: 'rm-assign',
  societyShare: 'rm-society-share'
} as const;

export type RmSyncEntityType = typeof RM_SYNC_ENTITY[keyof typeof RM_SYNC_ENTITY];

const RM_SYNC_ENTITY_LABELS: Record<string, string> = {
  [RM_SYNC_ENTITY.close]: 'Clôture',
  [RM_SYNC_ENTITY.contact]: 'Contact',
  [RM_SYNC_ENTITY.fieldControl]: 'Contrôle crédit',
  [RM_SYNC_ENTITY.tontineFieldControl]: 'Contrôle tontine',
  [RM_SYNC_ENTITY.carnet]: 'Vérification carnet tontine',
  [RM_SYNC_ENTITY.creditCarnet]: 'Vérification carnet crédit',
  [RM_SYNC_ENTITY.assign]: 'Transfert de commercial',
  [RM_SYNC_ENTITY.societyShare]: 'Part société tontine',
  RM_COLLECTOR_ASSIGN: 'Transfert de commercial',
  RM_CLIENT_CONTACT: 'Contact client (RM)',
  RM_CREDIT_FIELD_CONTROL: 'Contrôle crédit (RM)',
  RM_TONTINE_FIELD_CONTROL: 'Contrôle tontine (RM)',
  RM_TONTINE_CARNET_VERIFICATION: 'Vérification carnet tontine (RM)',
  RM_CREDIT_CARNET_VERIFICATION: 'Vérification carnet crédit (RM)',
  RM_SOCIETY_SHARE: 'Part société tontine (RM)',
  RM_CLOSE_CREDIT: 'Clôture crédit (RM)',
  RM_FIELD_VISIT: 'Visite terrain (RM)',
  RM_PAYMENT_PROMISE: 'Promesse de paiement (RM)',
  RM_CASH_REMITTANCE: 'Bordereau de remise (RM)',
  RM_TONTINE_ENROL: 'Inscription tontine (RM)'
};

export function syncEntityLabel(entityType: string | null | undefined): string {
  if (!entityType) {
    return '';
  }
  return RM_SYNC_ENTITY_LABELS[entityType] || entityType;
}

export async function logRmSyncFailure(
  syncErrors: SyncErrorService,
  entityType: RmSyncEntityType,
  op: { localId: string },
  displayName: string,
  error: unknown
): Promise<string | null> {
  return syncErrors.logSyncError(
    entityType,
    op.localId,
    'CREATE',
    error,
    op,
    displayName,
    op
  );
}

export async function resolveRmSyncSuccess(
  syncErrors: SyncErrorService,
  op: { syncErrorId?: string | null }
): Promise<void> {
  await syncErrors.resolveSyncError(op.syncErrorId);
}
