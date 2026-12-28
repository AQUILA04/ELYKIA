import type {
  PlannedDeliveryRange,
  TontineMemberRepositoryFilters
} from 'src/app/core/repositories/tontine-member.repository.extensions';
import { normalizePlannedDate, todayIsoDate } from 'src/app/core/utils/tontine-planned-date.util';

export const OPEN_SESSION_STATUS_FILTERS = ['all', 'active', 'delivered', 'todo'] as const;
export const CLOSED_SESSION_STATUS_FILTERS = ['all', 'ordered', 'delivered', 'unordered'] as const;

export type PlannedDeliveryMode = 'all' | 'late' | 'today' | 'week' | 'date' | 'none';

export const PLANNED_DELIVERY_OPTIONS: ReadonlyArray<{ value: PlannedDeliveryMode; label: string }> = [
  { value: 'all', label: 'Toutes les dates' },
  { value: 'late', label: 'En retard' },
  { value: 'today', label: 'Aujourd’hui' },
  { value: 'week', label: '7 prochains jours' },
  { value: 'date', label: 'Choisir une date' },
  { value: 'none', label: 'Sans date' }
];

export interface PlannedDeliverySelection {
  mode: PlannedDeliveryMode;
  date: string | null;
}

export const NO_PLANNED_DELIVERY_FILTER: PlannedDeliverySelection = { mode: 'all', date: null };

function shiftDays(now: Date, days: number): string {
  return todayIsoDate(new Date(now.getFullYear(), now.getMonth(), now.getDate() + days));
}

export function plannedDeliveryRange(
  selection: PlannedDeliverySelection,
  now: Date = new Date()
): PlannedDeliveryRange | undefined {
  switch (selection.mode) {
    case 'late':
      return { to: shiftDays(now, -1) };
    case 'today':
      return { from: todayIsoDate(now), to: todayIsoDate(now) };
    case 'week':
      return { from: todayIsoDate(now), to: shiftDays(now, 6) };
    case 'date': {
      const day = normalizePlannedDate(selection.date);
      return day ? { from: day, to: day } : undefined;
    }
    case 'none':
      return { missing: true };
    default:
      return undefined;
  }
}

export function isClosedTontineSession(status: unknown): boolean {
  return String(status ?? '').trim().toUpperCase() === 'CLOSED';
}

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
  sessionStatus: unknown,
  planned: PlannedDeliverySelection = NO_PLANNED_DELIVERY_FILTER
): TontineMemberRepositoryFilters {
  const filters: TontineMemberRepositoryFilters = {};
  if (search) {
    filters.searchQuery = search;
  }
  const trimmedQuarter = quarter.trim();
  if (trimmedQuarter) {
    filters.quarter = trimmedQuarter;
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
      const range = plannedDeliveryRange(planned);
      if (range) {
        filters.plannedDelivery = range;
      }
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
