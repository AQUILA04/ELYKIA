import { Pipe, PipeTransform } from '@angular/core';

/** Libellés français des codes de statut renvoyés par le serveur. Un statut ne s'affiche jamais en code. */
export const STATUS_LABELS_FR: Record<string, string> = {
  ACCEPTED: 'Accepté', ACKNOWLEDGED: 'Pris en compte', ACTIF: 'Actif', ACTIVE: 'Actif', ADJUSTED: 'Ajusté',
  AGGREGATING: 'En agrégation', APPLIED: 'Appliqué', APPROVED: 'Approuvé', ARCHIVED: 'Archivé',
  ARCHIVING: 'En archivage', AUTO: 'Automatique', BACKORDERED: 'En attente de stock', BEHIND: 'En retard',
  BROKEN: 'Non tenue', CANCEL: 'Annulé', CANCELLED: 'Annulé', CLOSED: 'Clos',
  CLOSED_TO_ENROLLMENT: 'Fermé aux inscriptions', CLOSING: 'En clôture', COLLECTED: 'Collecté',
  COMPLETED: 'Terminé', COMPLETED_WITH_PENDING: 'Terminé avec restes', COMPLIANT: 'Conforme',
  CONFIRMED: 'Confirmé', CONFORME: 'Conforme', COUNTED: 'Compté', COUNTING: 'Comptage en cours',
  CREATED: 'Créé', CURRENT: 'En cours', DEBT: 'Dette', DECIDED: 'Décidé', DECLARED: 'Déclaré',
  DEDUCTED: 'Retenu', DEFERRED: 'Reporté', DELETED: 'Supprimé', DELIVERED: 'Livré', DENIED: 'Refusé',
  DEPLETED: 'Épuisé', DEPOSITED: 'Versé', DISABLED: 'Désactivé', DISBURSED: 'Décaissé', DISPUTED: 'Contesté',
  DONE: 'Fait', DORMANT: 'Dormant', DRAFT: 'Brouillon', DUE: 'Dû', EARLY: 'En avance', ECART: 'Écart',
  ECHEC: 'Échec', EN_COURS: 'En cours', ENABLED: 'Actif', ENDED: 'Terminé', EXECUTED: 'Exécuté',
  EXITED: 'Sorti', EXPIRED: 'Expiré', EXPIRED_NO_DECISION: 'Expiré sans décision',
  EXPIRING_SOON: 'Expire bientôt', FAILED: 'Échoué', FROZEN: 'Gelé', FULFILLED: 'Servi',
  GAP_PENDING: 'Écart à régler', GENERATING: 'En génération', INACTIVE: 'Inactif', INITIE: 'Initié',
  INPROGRESS: 'En cours', IN_PROGRESS: 'En cours', INSPECTED: 'Contrôlé', KEPT: 'Tenue', KEPT_PARTIALLY: 'Tenue en partie',
  LATE: 'En retard', LITIGATION: 'Contentieux', MANQUE: 'Manque', MANUAL_SETTLED: 'Réglé manuellement',
  MERGED: 'Fusionné', MISSING: 'Manquant', NORMAL: 'Normal', NOT_REQUIRED: 'Non requis',
  NO_ORDER: 'Sans commande', NO_REFERENCE: 'Sans référence', OLD: 'Ancien', ON_LEAVE: 'En congé',
  ON_TRACK: 'Dans les temps', OPEN: 'Ouvert', OPENED: 'Ouvert', ORDERED: 'Commandé',
  ORDER_AWAITING: 'Commande attendue', OUT_OF_STOCK: 'En rupture', OVERSTOCK: 'Surstock',
  PACK_REACHED: 'Pack atteint', PAID: 'Payé', PARTIAL: 'Partiel', PARTIALLY_KEPT: 'Tenue en partie',
  PARTIALLY_PAID: 'Payé en partie', PARTIALLY_RECEIVED: 'Reçu en partie',
  PARTIALLY_RESERVED: 'Réservé en partie', PARTIALLY_SETTLED: 'Réglé en partie',
  PARTIAL_CARRY_OVER: 'Reporté en partie', PENDING: 'En attente', PENDING_APPROVAL: 'À approuver',
  PENDING_REGULARIZATION: 'À régulariser', PENDING_VALIDATION: 'À valider', PLANNED: 'Planifié',
  POSTED: 'Comptabilisé', PREPARED: 'Préparé', PREPARING: 'En préparation', PROCESSING: 'En traitement',
  PROMISE_ACTIVE: 'Promesse en cours', PROVISIONAL: 'Provisoire', PUBLISHED: 'Publié', READY: 'Prêt',
  RECEIVED: 'Reçu', RECEIVED_WITH_DISCREPANCY: 'Reçu avec écart', RECONCILED: 'Rapproché',
  RECOUNTED: 'Recompté', RECOUNT_REQUIRED: 'Recomptage demandé', REFUNDED: 'Remboursé',
  REFUND_DUE: 'À rembourser', REFUSED: 'Refusé', REJECTED: 'Rejeté', REJETE: 'Rejeté', RELEASED: 'Libéré',
  RENEWED: 'Renouvelé', REORDER: 'À réapprovisionner', REPAID: 'Remboursé', REQUESTED: 'Demandé',
  RESERVED: 'Réservé', RESETTING: 'Réinitialisation', REVIEW: 'En revue', RUNNING: 'En cours',
  SENT: 'Envoyé', SESSION_INPROGRESS: 'Session en cours', SETTLED: 'Clôturé',
  SETTLED_NO_DELIVERY: 'Soldé sans livraison', SHIPPED: 'Expédié', SOLD: 'Vendu', STARTED: 'Démarré',
  SUBMITTED: 'Soumis', SUCCESS: 'Réussi', SURPLUS: 'Excédent', SUSPENDED: 'Suspendu',
  TERMINATED: 'Résilié', TIME: 'À temps', UNAVAILABLE: 'Indisponible', UNPAID: 'Impayé',
  UNREACHABLE: 'Injoignable', UPCOMING: 'À venir', UPLOADING: 'Téléversement', UP_TO_DATE: 'À jour',
  VALIDATED: 'Validé', VALIDE: 'Validé', VERIFIED: 'Vérifié', WAIVED: 'Abandonné', WATCHLIST: 'À surveiller',
  WITHDRAWN: 'Retiré', WITH_COMMERCIAL: 'Chez le commercial', WRITE_OFF_PROPOSED: 'Perte proposée',
  // Types de vente, affichés à côté du statut
  CASH: 'Comptant', CREDIT: 'Crédit', TONTINE: 'Tontine',
};

export function statusFr(code: string | null | undefined): string {
  if (!code) {
    return '—';
  }
  return STATUS_LABELS_FR[code] ?? code;
}

@Pipe({ name: 'statusFr', standalone: true })
export class StatusFrPipe implements PipeTransform {
  transform(code: string | null | undefined): string {
    return statusFr(code);
  }
}
