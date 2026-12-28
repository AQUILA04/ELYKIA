import type { PlannedDeliveryRange } from '../repositories/tontine-member.repository.extensions';
import type { TontineDelivery, TontineDeliveryItem, TontineMemberView } from '../../models/tontine.model';
import { buildTontineOrderBalanceLines, COLS, padRow, toAscii, wrapText } from './recu-tontine.util';
import { getTontineDeliveryStatusLabel } from './tontine-delivery-status.util';
import { formatPlannedDate, normalizePlannedDate } from './tontine-planned-date.util';
import { receiptArticleName } from './receipt-article-name.util';

export function tontineOrderLine(item: TontineDeliveryItem): { articleName: string; quantity: number } {
  const packed = !!item.salePackMode && item.salePackMode !== 'UNIT';
  const base = receiptArticleName({ name: item.articleName }, item.articleName || 'Article');
  return {
    articleName: packed && item.packLabel ? `${base} — ${item.packLabel}` : base,
    quantity: packed ? (item.packCount || item.quantity) : item.quantity
  };
}

export interface TontineRouteSheetStop {
  clientName: string;
  clientPhone: string;
  quarter: string;
  plannedDeliveryDate: string | null;
  reference: string;
  status: string;
  totalAmount: number;
  netContribution: number;
  lines: Array<{ articleName: string; quantity: number }>;
}

export interface TontineRouteSheet {
  commercialName: string;
  criteria: string[];
  printedAt: Date;
  stops: TontineRouteSheetStop[];
}

function matchesRange(day: string | null, range?: PlannedDeliveryRange): boolean {
  if (!range) {
    return true;
  }
  if (range.missing) {
    return !day;
  }
  return !!day && (!range.from || day >= range.from) && (!range.to || day <= range.to);
}

export function buildRouteSheetStops(
  members: TontineMemberView[],
  orders: TontineDelivery[],
  range?: PlannedDeliveryRange
): TontineRouteSheetStop[] {
  const byMember = new Map(members.map(member => [String(member.id), member]));
  const stops: TontineRouteSheetStop[] = [];
  for (const order of orders) {
    const member = byMember.get(String(order.tontineMemberId));
    const day = normalizePlannedDate(order.plannedDeliveryDate);
    if (!member || !matchesRange(day, range)) {
      continue;
    }
    stops.push({
      clientName: member.clientName || 'Client',
      clientPhone: member.clientPhone || '',
      quarter: (member.clientQuarter || '').trim(),
      plannedDeliveryDate: day,
      reference: order.reference || '',
      status: getTontineDeliveryStatusLabel(order.status),
      totalAmount: order.totalAmount || 0,
      netContribution: member.availableContribution ?? 0,
      lines: (order.items || []).map(tontineOrderLine)
    });
  }
  return stops.sort((a, b) =>
    (a.plannedDeliveryDate || '9999').localeCompare(b.plannedDeliveryDate || '9999')
    || a.quarter.localeCompare(b.quarter, 'fr')
    || a.clientName.localeCompare(b.clientName, 'fr')
  );
}

export function buildRouteSheetPages(sheet: TontineRouteSheet): string[][] {
  const pages: string[][] = [];
  for (const stop of sheet.stops) {
    const lines = [
      '='.repeat(COLS),
      'FEUILLE DE TOURNEE',
      `Commercial : ${toAscii(sheet.commercialName)}`,
      '-'.repeat(COLS),
      toAscii(stop.clientName).toUpperCase(),
      stop.clientPhone ? `Tel : ${toAscii(stop.clientPhone)}` : '',
      `Quartier : ${toAscii(stop.quarter) || 'Autre'}`,
      `Prevue : ${stop.plannedDeliveryDate ? formatPlannedDate(stop.plannedDeliveryDate) : 'Sans date'}`,
      `Ref : ${toAscii(stop.reference) || 'N/A'}`,
      `Statut : ${toAscii(stop.status)}`,
      '-'.repeat(COLS)
    ].filter(Boolean);
    for (const line of stop.lines) {
      const qty = `x${line.quantity}`;
      const names = wrapText(toAscii(line.articleName).toUpperCase(), COLS - qty.length - 1);
      names.forEach((name, index) => {
        lines.push(index === names.length - 1 ? padRow(name, qty) : name);
      });
    }
    lines.push('-'.repeat(COLS));
    for (const balance of buildTontineOrderBalanceLines(stop.netContribution, stop.totalAmount, false)) {
      lines.push(balance.text);
    }
    lines.push('='.repeat(COLS));
    pages.push(lines);
  }
  const totals = [
    '='.repeat(COLS),
    'TOTAUX DE TOURNEE',
    ...sheet.criteria.map(item => toAscii(item)),
    '-'.repeat(COLS),
    padRow('Commandes', String(sheet.stops.length)),
    padRow('Montant', `${sheet.stops.reduce((sum, stop) => sum + stop.totalAmount, 0)} F`),
    '='.repeat(COLS)
  ];
  pages.push(totals);
  return pages;
}
