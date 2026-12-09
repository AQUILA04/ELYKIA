import { DateFilter } from '../models/date-filter.model';
import { TontineDeliveryRepositoryFilters } from '../repositories/tontine-delivery.repository.extensions';

/**
 * Rapport journalier : une commande tontine n'est pas une livraison.
 * - Commande : PENDING ou VALIDATED, comptée au jour où elle est passée (`requestDate`).
 * - Livraison : DELIVERED, comptée au jour de la remise (`deliveryDate`), comme le rapport serveur
 *   (l'événement de livraison n'est publié qu'à la remise).
 * `deliveryDate` vaut la date de commande tant que la commande n'est pas remise : ne jamais s'en servir avant.
 */
export const OPEN_TONTINE_ORDER_STATUSES = ['PENDING', 'VALIDATED'];

export function deliveredFilters(dateFilter?: DateFilter): TontineDeliveryRepositoryFilters {
  return {
    status: 'DELIVERED',
    dateFilter: dateFilter ? { ...dateFilter, dateColumn: 'td.deliveryDate' } : undefined
  };
}

export function openOrderFilters(dateFilter?: DateFilter): TontineDeliveryRepositoryFilters {
  return { statuses: OPEN_TONTINE_ORDER_STATUSES, dateFilter };
}

interface ReportDeliveryRow {
  status?: string | null;
  requestDate?: string | null;
  deliveryDate?: string | null;
}

export function isOpenTontineOrder(row: ReportDeliveryRow): boolean {
  return OPEN_TONTINE_ORDER_STATUSES.includes(String(row.status || '').toUpperCase());
}

export function isDeliveredTontineDelivery(row: ReportDeliveryRow): boolean {
  return String(row.status || '').toUpperCase() === 'DELIVERED';
}

/** Commandes passées le jour `day` (AAAA-MM-JJ) et pas encore remises. */
export function openOrdersOfDay<T extends ReportDeliveryRow>(rows: T[], day: string): T[] {
  return rows.filter(row => isOpenTontineOrder(row) && !!row.requestDate && row.requestDate.startsWith(day));
}

/** Livraisons remises le jour `day` (AAAA-MM-JJ), quelle que soit la date de la commande. */
export function deliveriesOfDay<T extends ReportDeliveryRow>(rows: T[], day: string): T[] {
  return rows.filter(row => isDeliveredTontineDelivery(row) && !!row.deliveryDate && row.deliveryDate.startsWith(day));
}
