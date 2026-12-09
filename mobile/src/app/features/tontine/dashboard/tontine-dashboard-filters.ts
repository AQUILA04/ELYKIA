import type { TontineMemberRepositoryFilters } from 'src/app/core/repositories/tontine-member.repository.extensions';

/** Pastilles de la session encore ouverte (tournée du jour). */
export const OPEN_SESSION_STATUS_FILTERS = ['all', 'active', 'delivered', 'todo'] as const;

/** Pastilles de la session clôturée. */
export const CLOSED_SESSION_STATUS_FILTERS = ['all', 'ordered', 'delivered', 'unordered'] as const;

export function isClosedTontineSession(status: unknown): boolean {
    return String(status ?? '').trim().toUpperCase() === 'CLOSED';
}

/**
 * Une session clôturée n'a pas les pastilles Actifs ni « pas encore cotisé aujourd'hui ».
 * Ces choix reviennent sur À faire (pas encore de commande).
 */
export function coerceDashboardStatus(sessionStatus: unknown, status: string): string {
    if (!isClosedTontineSession(sessionStatus)) {
        return status;
    }
    if ((CLOSED_SESSION_STATUS_FILTERS as readonly string[]).includes(status)) {
        return status;
    }
    return 'unordered';
}

export function buildDashboardMemberFilters(
    search: string,
    status: string,
    quarter: string,
    sessionStatus: unknown
): TontineMemberRepositoryFilters {
    const filters: TontineMemberRepositoryFilters = {};
    if (search) {
        filters.searchQuery = search;
    }
    if (quarter) {
        filters.quarter = quarter;
    }

    const effective = coerceDashboardStatus(sessionStatus, status);
    if (effective === 'delivered') {
        filters.deliveryStatus = 'DELIVERED';
        return filters;
    }

    filters.excludeDelivered = true;
    if (isClosedTontineSession(sessionStatus)) {
        if (effective === 'ordered') {
            filters.orderPresence = 'OPEN';
        } else if (effective === 'unordered') {
            filters.orderPresence = 'NONE';
        }
        return filters;
    }

    if (effective === 'todo') {
        filters.status = 'todo';
    } else if (effective === 'active') {
        filters.status = 'ACTIVE';
    }
    return filters;
}
