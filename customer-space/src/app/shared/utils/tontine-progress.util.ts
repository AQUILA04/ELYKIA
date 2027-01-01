import {
  CustomerTontineContributionSummary,
  TontineDeliveryStatus,
} from '../models/customer.model';

const DELIVERY_LABELS: Record<string, string> = {
  SESSION_INPROGRESS: 'Session active',
  PENDING: 'En attente livraison',
  ORDER_AWAITING: 'En attente de validation',
  VALIDATED: 'Livraison validée',
  READY: 'Prête',
  DELIVERED: 'Livrée',
  SETTLED_NO_DELIVERY: 'Soldée sans livraison',
};

/** Mois civils inclusifs entre deux dates ISO (AAAA-MM-JJ). */
export function inclusiveMonthCount(startIso?: string, endIso?: string): number {
  const start = parseIsoDate(startIso);
  const end = parseIsoDate(endIso);
  if (!start || !end || start.getTime() > end.getTime()) {
    return 0;
  }
  return (end.getFullYear() - start.getFullYear()) * 12
    + (end.getMonth() - start.getMonth())
    + 1;
}

/** Mois restants jusqu'à la fin de session, sans plafond. */
export function remainingSessionMonths(
  startIso: string | undefined,
  endIso: string | undefined,
  today: Date,
): number {
  const start = parseIsoDate(startIso);
  const end = parseIsoDate(endIso);
  if (!start || !end) {
    return 0;
  }
  const day = startOfLocalDay(today);
  const effective = day.getTime() > start.getTime() ? day : start;
  if (effective.getTime() > end.getTime()) {
    return 0;
  }
  return inclusiveMonthCount(toIso(effective), endIso);
}

export function tontineDeliveryStatusLabel(
  status: string | TontineDeliveryStatus | undefined,
  serverLabel?: string,
): string {
  if (serverLabel) {
    return serverLabel;
  }
  if (!status) {
    return '';
  }
  return DELIVERY_LABELS[status] ?? status;
}

/**
 * Jauge client : pack = pourcentage serveur (net / prix du pack) ;
 * formule libre = mois validés / durée réelle de session.
 * Le calendrier écoulé n'entre pas dans le calcul.
 */
export function tontineGaugePercent(member: CustomerTontineContributionSummary | null | undefined): number {
  if (!member) {
    return 0;
  }
  if (typeof member.progressPercent === 'number') {
    return clampPercent(member.progressPercent);
  }
  if (member.progressKind === 'PACK' && typeof member.packProgressPercent === 'number') {
    return clampPercent(member.packProgressPercent);
  }
  const months = member.sessionMonthCount
    || inclusiveMonthCount(member.sessionStartDate, member.sessionEndDate);
  if (months <= 0) {
    return 0;
  }
  return clampPercent(Math.round(((member.validatedMonths ?? 0) / months) * 100));
}

export function tontineGaugeCaption(member: CustomerTontineContributionSummary | null | undefined): string {
  if (!member) {
    return '';
  }
  if (member.progressKind === 'PACK' || member.packId) {
    const pct = tontineGaugePercent(member);
    const name = member.packName ? ` · ${member.packName}` : '';
    return `${pct} % du pack${name}`;
  }
  const months = member.sessionMonthCount
    || inclusiveMonthCount(member.sessionStartDate, member.sessionEndDate);
  const validated = member.validatedMonths ?? 0;
  // Au-delà des mois de la session, le total suit les paliers : 12/12.
  return `${validated}/${Math.max(months || 0, validated)}`;
}

function clampPercent(value: number): number {
  if (!Number.isFinite(value)) {
    return 0;
  }
  return Math.max(0, Math.min(100, Math.round(value)));
}

function parseIsoDate(iso?: string): Date | null {
  if (!iso) {
    return null;
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
  if (!match) {
    return null;
  }
  return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
}

function startOfLocalDay(d: Date): Date {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate());
}

function toIso(d: Date): string {
  const month = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${month}-${day}`;
}
