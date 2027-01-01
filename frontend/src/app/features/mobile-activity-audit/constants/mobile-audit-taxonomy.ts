export type MobileAuditCategory =
  | 'AUTH'
  | 'NAVIGATION'
  | 'SYNC'
  | 'BUSINESS'
  | 'RM_ACTION'
  | 'ERROR';

export type MobileAuditSource = 'MOBILE_APP' | 'SERVER';

export interface MobileAuditEventOption {
  value: string;
  label: string;
  category: MobileAuditCategory;
}

export const MOBILE_AUDIT_CATEGORY_LABELS: Record<MobileAuditCategory, string> = {
  AUTH: 'Authentification',
  NAVIGATION: 'Navigation',
  SYNC: 'Synchronisation',
  BUSINESS: 'Action commerciale',
  RM_ACTION: 'Recouvrement (RM)',
  ERROR: 'Erreur',
};

export const MOBILE_AUDIT_SOURCE_LABELS: Record<MobileAuditSource, string> = {
  MOBILE_APP: 'App mobile',
  SERVER: 'Serveur',
};

export const MOBILE_AUDIT_PROFIL_LABELS: Record<string, string> = {
  PROMOTER: 'Commercial',
  RECOVERY_MANAGER: 'Chef de recouvrement',
  GESTIONNAIRE: 'Gestionnaire',
  ADMIN: 'Administrateur',
  SUPER_ADMIN: 'Super Admin',
};

export const MOBILE_AUDIT_ENTITY_OPTIONS: { value: string; label: string }[] = [
  { value: 'CLIENT', label: 'Client' },
  { value: 'LOCALITY', label: 'Localité' },
  { value: 'DISTRIBUTION', label: 'Vente / Distribution' },
  { value: 'RECOVERY', label: 'Recouvrement' },
  { value: 'RELIQUAT', label: 'Reliquat' },
  { value: 'ORDER', label: 'Commande' },
  { value: 'TONTINE_MEMBER', label: 'Adhésion tontine' },
  { value: 'TONTINE_COLLECTION', label: 'Cotisation tontine' },
  { value: 'TONTINE_DELIVERY', label: 'Remise tontine' },
  { value: 'STOCK_REQUEST', label: 'Demande de stock' },
  { value: 'STOCK_RETURN', label: 'Retour de stock' },
  { value: 'RECEIPT', label: 'Reçu / Ticket' },
  { value: 'PAYROLL_DISPUTE', label: 'Contestation de gain' },
  { value: 'PAYROLL_ADVANCE', label: 'Demande d’avance' },
  { value: 'RM_FIELD_VISIT', label: 'Visite terrain RM' },
  { value: 'RM_PAYMENT_PROMISE', label: 'Promesse paiement RM' },
  { value: 'RM_CASH_REMITTANCE', label: 'Remise caisse RM' },
  { value: 'RM_CREDIT_FIELD_CONTROL', label: 'Contrôle terrain crédit' },
  { value: 'RM_TONTINE_FIELD_CONTROL', label: 'Contrôle terrain tontine' },
  { value: 'RM_CREDIT_CARNET_VERIFICATION', label: 'Vérif. carnet crédit' },
  { value: 'RM_TONTINE_CARNET_VERIFICATION', label: 'Vérif. carnet tontine' },
  { value: 'RM_CLOSE_CREDIT', label: 'Clôture crédit RM' },
  { value: 'RM_COLLECTOR_ASSIGN', label: 'Réaffectation collecteur' },
  { value: 'RM_TONTINE_ENROL', label: 'Inscription tontine RM' },
  { value: 'CARNET_ECART', label: 'Écart carnet' },
  { value: 'SYNC_BATCH', label: 'Lot Sync v2' },
];

export const MOBILE_AUDIT_EVENT_OPTIONS: MobileAuditEventOption[] = [
  // AUTH
  { value: 'APP_OPEN', label: 'Ouverture de l’app', category: 'AUTH' },
  { value: 'LOGIN_ATTEMPT', label: 'Tentative de connexion', category: 'AUTH' },
  { value: 'LOGIN_SUCCESS', label: 'Connexion réussie', category: 'AUTH' },
  { value: 'LOGIN_FAILED', label: 'Échec de connexion', category: 'AUTH' },
  { value: 'TOKEN_REFRESH_FAILED', label: 'Échec refresh jeton', category: 'AUTH' },
  { value: 'SESSION_EXPIRED', label: 'Session expirée', category: 'AUTH' },
  { value: 'SESSION_EXPIRED_KEPT_DATA', label: 'Session expirée (saisies gardées)', category: 'AUTH' },
  { value: 'DEVICE_NOT_AUTHORIZED', label: 'Appareil non autorisé', category: 'AUTH' },
  { value: 'LOGOUT', label: 'Déconnexion', category: 'AUTH' },
  { value: 'DAILY_CONSENT_ACCEPTED', label: 'Consentement journalier validé', category: 'AUTH' },
  // NAVIGATION
  { value: 'SCREEN_VIEW', label: 'Écran consulté', category: 'NAVIGATION' },
  // SYNC
  { value: 'SYNC_BOOTSTRAP_STARTED', label: 'Initialisation démarrée', category: 'SYNC' },
  { value: 'SYNC_BOOTSTRAP_SUCCESS', label: 'Initialisation réussie', category: 'SYNC' },
  { value: 'SYNC_BOOTSTRAP_FAILED', label: 'Échec initialisation', category: 'SYNC' },
  { value: 'SYNC_PULL_SUCCESS', label: 'Réception delta réussie', category: 'SYNC' },
  { value: 'SYNC_PULL_FAILED', label: 'Échec réception delta', category: 'SYNC' },
  { value: 'SYNC_PUSH_STARTED', label: 'Envoi sync démarré', category: 'SYNC' },
  { value: 'SYNC_PUSH_SUCCESS', label: 'Synchronisation réussie', category: 'SYNC' },
  { value: 'SYNC_PUSH_PROCESSED', label: 'Lot Sync v2 traité (serveur)', category: 'SYNC' },
  { value: 'SYNC_PUSH_PARTIAL_ERROR', label: 'Sync partielle avec erreurs', category: 'SYNC' },
  { value: 'SYNC_PUSH_FAILED', label: 'Échec synchronisation', category: 'SYNC' },
  { value: 'SYNC_PUSH_REJECTED', label: 'Lot Sync v2 rejeté (serveur)', category: 'SYNC' },
  { value: 'SYNC_CONFLICT_SERVER', label: 'Conflit détecté (serveur)', category: 'SYNC' },
  { value: 'SYNC_MEDIA_UPLOADED', label: 'Média client synchronisé', category: 'SYNC' },
  { value: 'RM_SYNC_SUCCESS', label: 'Synchronisation RM réussie', category: 'SYNC' },
  { value: 'RM_SYNC_FAILED', label: 'Échec synchronisation RM', category: 'SYNC' },
  { value: 'DATA_BACKUP_CREATED', label: 'Sauvegarde locale créée', category: 'SYNC' },
  { value: 'DATA_RESTORE_TRIGGERED', label: 'Restauration locale exécutée', category: 'SYNC' },
  { value: 'LOCAL_DATA_CLEANUP_EXECUTED', label: 'Nettoyage local effectué', category: 'SYNC' },
  // BUSINESS (Commercial)
  { value: 'LOCALITY_CREATED', label: 'Localité créée', category: 'BUSINESS' },
  { value: 'CLIENT_CREATED', label: 'Client créé', category: 'BUSINESS' },
  { value: 'CLIENT_UPDATED', label: 'Client modifié', category: 'BUSINESS' },
  { value: 'CLIENT_RENEWED', label: 'Client renouvelé', category: 'BUSINESS' },
  { value: 'DISTRIBUTION_CREATED', label: 'Vente / distribution créée', category: 'BUSINESS' },
  { value: 'DISTRIBUTION_UPDATED', label: 'Vente / distribution modifiée', category: 'BUSINESS' },
  { value: 'DISTRIBUTION_CANCELLED', label: 'Vente / distribution annulée', category: 'BUSINESS' },
  { value: 'RECOVERY_RECORDED', label: 'Recouvrement encaissé', category: 'BUSINESS' },
  { value: 'RELIQUAT_UPDATED', label: 'Reliquat mis à jour', category: 'BUSINESS' },
  { value: 'ORDER_CREATED', label: 'Commande créée', category: 'BUSINESS' },
  { value: 'ORDER_SOLD', label: 'Commande vendue', category: 'BUSINESS' },
  { value: 'TONTINE_ENROLMENT_CREATED', label: 'Adhésion tontine créée', category: 'BUSINESS' },
  { value: 'TONTINE_COLLECTION_RECORDED', label: 'Cotisation tontine encaissée', category: 'BUSINESS' },
  { value: 'TONTINE_DELIVERY_CREATED', label: 'Remise tontine enregistrée', category: 'BUSINESS' },
  { value: 'TONTINE_SOCIETY_SHARE_ADJUSTED', label: 'Part société ajustée (commercial)', category: 'BUSINESS' },
  { value: 'STOCK_REQUEST_CREATED', label: 'Demande de stock créée', category: 'BUSINESS' },
  { value: 'STOCK_REQUEST_CANCELLED', label: 'Demande de stock annulée', category: 'BUSINESS' },
  { value: 'STOCK_RETURN_CREATED', label: 'Retour de stock créé', category: 'BUSINESS' },
  { value: 'STOCK_RETURN_CANCELLED', label: 'Retour de stock annulé', category: 'BUSINESS' },
  { value: 'RECEIPT_PRINTED', label: 'Reçu imprimé', category: 'BUSINESS' },
  { value: 'RECEIPT_PDF_SHARED', label: 'Reçu PDF enregistré', category: 'BUSINESS' },
  { value: 'PAYROLL_DISPUTE_SUBMITTED', label: 'Contestation de gain soumise', category: 'BUSINESS' },
  { value: 'PAYROLL_ADVANCE_REQUESTED', label: 'Demande d’avance soumise', category: 'BUSINESS' },
  // RM_ACTION (Chef de recouvrement)
  { value: 'RM_FIELD_VISIT_RECORDED', label: 'Visite terrain RM', category: 'RM_ACTION' },
  { value: 'RM_PAYMENT_PROMISE_RECORDED', label: 'Promesse de paiement RM', category: 'RM_ACTION' },
  { value: 'RM_CREDIT_FIELD_CONTROL', label: 'Contrôle terrain crédit', category: 'RM_ACTION' },
  { value: 'RM_TONTINE_FIELD_CONTROL', label: 'Contrôle terrain tontine', category: 'RM_ACTION' },
  { value: 'RM_CREDIT_CARNET_VERIFIED', label: 'Vérification carnet crédit', category: 'RM_ACTION' },
  { value: 'RM_TONTINE_CARNET_VERIFIED', label: 'Vérification carnet tontine', category: 'RM_ACTION' },
  { value: 'RM_SOCIETY_SHARE_ADJUSTED', label: 'Ajustement part société (RM)', category: 'RM_ACTION' },
  { value: 'RM_CLOSE_CREDIT', label: 'Clôture crédit RM', category: 'RM_ACTION' },
  { value: 'RM_CASH_REMITTANCE_CREATED', label: 'Bordereau remise caisse RM', category: 'RM_ACTION' },
  { value: 'RM_COLLECTOR_ASSIGNED', label: 'Réaffectation collecteur', category: 'RM_ACTION' },
  { value: 'RM_CLIENT_CONTACT_UPDATED', label: 'Contact client mis à jour (RM)', category: 'RM_ACTION' },
  { value: 'RM_TONTINE_ENROLLED', label: 'Inscription tontine RM', category: 'RM_ACTION' },
  { value: 'RM_CARNET_GAP_ESCALATED', label: 'Écart carnet escaladé (RM)', category: 'RM_ACTION' },
  { value: 'RM_OPERATION_CANCEL_REQUESTED', label: 'Annulation encaissement demandée (RM)', category: 'RM_ACTION' },
  // ERROR
  { value: 'HTTP_ERROR', label: 'Erreur HTTP', category: 'ERROR' },
  { value: 'SQLITE_ERROR', label: 'Erreur SQLite locale', category: 'ERROR' },
  { value: 'APP_ERROR', label: 'Erreur application', category: 'ERROR' },
  { value: 'UNHANDLED_REJECTION', label: 'Promesse rejetée', category: 'ERROR' },
];

export function mobileAuditEventLabel(eventType: string | null | undefined): string {
  if (!eventType) {
    return '—';
  }
  return MOBILE_AUDIT_EVENT_OPTIONS.find((o) => o.value === eventType)?.label ?? eventType;
}

export function mobileAuditProfilLabel(profil: string | null | undefined): string {
  if (!profil) {
    return '—';
  }
  return MOBILE_AUDIT_PROFIL_LABELS[profil] ?? profil;
}

export function isMobileFailureEvent(
  eventType: string | null | undefined,
  category: string | null | undefined,
): boolean {
  if (category === 'ERROR') {
    return true;
  }
  if (!eventType) {
    return false;
  }
  return /FAILED|ERROR|REJECTED|EXPIRED|NOT_AUTHORIZED|CONFLICT/.test(eventType);
}
