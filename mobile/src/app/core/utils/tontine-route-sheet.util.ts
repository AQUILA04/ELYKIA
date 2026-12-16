import type { PlannedDeliveryRange } from '../repositories/tontine-member.repository.extensions';
import type { TontineDelivery, TontineDeliveryItem, TontineMemberView } from '../../models/tontine.model';
import { computeTontineOrderBalance } from './tontine-order-balance.util';
import { buildTontineOrderBalanceLines } from './recu-tontine.util';
import { getTontineDeliveryStatusLabel } from './tontine-delivery-status.util';
import { formatPlannedDate, normalizePlannedDate } from './tontine-planned-date.util';

/** Ligne d'article telle qu'imprimée : le pack commandé (« Riz — Carton »), sinon l'unité. */
export function tontineOrderLine(item: TontineDeliveryItem): { articleName: string; quantity: number } {
  const packed = !!item.salePackMode && item.salePackMode !== 'UNIT';
  return {
    articleName: packed && item.packLabel
      ? `${item.articleName || 'Article'} — ${item.packLabel}`
      : (item.articleName || 'Article'),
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
  /** Solde net cotisé du membre, le même que sur le reçu de commande. */
  netContribution: number;
  lines: Array<{ articleName: string; quantity: number }>;
}

export interface TontineRouteSheet {
  commercialName: string;
  /** Filtres appliqués, une ligne par filtre. */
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

/**
 * Un arrêt par commande à remettre des membres affichés, dans les bornes de date prévue.
 * Ordre de tournée : date prévue (sans date à la fin), puis quartier, puis nom.
 */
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
    || a.clientName.localeCompare(b.clientName, 'fr'));
}

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function amount(value: number): string {
  return `${value.toLocaleString('fr-FR')} F`;
}

/**
 * Ticket de 56 mm, comme les reçus ; libellés sans accents pour l'imprimante thermique.
 * Une commande par page, avec son en-tête : chaque feuillet se découpe et se colle dans le carnet
 * du membre. Les totaux de la tournée sont sur une dernière page, à part.
 */
function balanceHtml(netContribution: number, orderTotal: number): string {
  return buildTontineOrderBalanceLines(netContribution, orderTotal, false)
    .map(line => `<pre>${escapeHtml(line.text) || ' '}</pre>`)
    .join('');
}

export function generateRouteSheetHtml(sheet: TontineRouteSheet): string {
  const balances = sheet.stops.map(stop => computeTontineOrderBalance(stop.netContribution, stop.totalAmount));
  const total = balances.reduce((sum, balance) => sum + balance.orderTotal, 0);
  const due = balances.reduce((sum, balance) => sum + balance.amountDue, 0);
  const refund = balances.reduce((sum, balance) => sum + balance.refundableBalance, 0);
  const printedAt = `${sheet.printedAt.toLocaleDateString('fr-FR')} ${sheet.printedAt.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}`;
  const header = `
        <div class="header">AMENOUVEVE-YAVEH<br>COMMANDE TONTINE</div>
        <div>Commercial: ${escapeHtml(sheet.commercialName)}</div>
        <div>Edite le: ${printedAt}</div>`;
  const stopsHtml = sheet.stops.map(stop => `
      <div class="page">${header}
        <div class="separator"></div>
        <div class="name">${escapeHtml(stop.clientName)}</div>
        <div>${escapeHtml([stop.clientPhone, stop.quarter].filter(Boolean).join(' - '))}</div>
        <div>Prevue: ${stop.plannedDeliveryDate ? formatPlannedDate(stop.plannedDeliveryDate) : 'sans date'}</div>
        <div>${escapeHtml([stop.reference, stop.status].filter(Boolean).join(' - '))}</div>
        <div class="lines">
          ${stop.lines.length
            ? stop.lines.map(line => `<div class="row"><span>${escapeHtml(line.articleName)}</span><span class="value">x ${line.quantity}</span></div>`).join('')
            : '<div>Articles non disponibles sur ce telephone</div>'}
        </div>
        <div class="balance">${balanceHtml(stop.netContribution, stop.totalAmount)}</div>
        <div class="check">[&nbsp;&nbsp;] Remis</div>
      </div>`).join('');

  return `
    <!DOCTYPE html>
    <html>
    <head>
      <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
      <title>Feuille de tournee</title>
      <style>
        * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
        @media print { @page { margin: 1mm; } }
        body { font-family: 'Courier New', Courier, monospace; font-size: 11px; font-weight: bold; line-height: 1.35; width: 56mm; }
        .page { padding: 0 2mm 4mm; word-wrap: break-word; break-after: page; page-break-after: always; }
        .page:last-child { break-after: auto; page-break-after: auto; }
        .header { text-align: center; font-size: 13px; margin-bottom: 6px; }
        .separator { border-top: 1px dashed #000; margin: 6px 0; }
        .row { display: flex; justify-content: space-between; align-items: baseline; }
        .row .value { white-space: nowrap; padding-left: 6px; text-align: right; }
        .name { font-size: 13px; }
        .lines { margin: 6px 0; padding-left: 6px; }
        .balance { margin-top: 6px; }
        .balance pre { font-family: 'Courier New', Courier, monospace; font-weight: bold; font-size: 11px; white-space: pre; line-height: 1.3; }
        .check { font-size: 12px; margin-top: 8px; }
        .totals { border: 2px solid #000; padding: 4px 5px; margin-top: 8px; }
      </style>
    </head>
    <body>
      ${stopsHtml}
      <div class="page">
        <div class="header">AMENOUVEVE-YAVEH<br>RECAPITULATIF DE TOURNEE</div>
        <div>Commercial: ${escapeHtml(sheet.commercialName)}</div>
        <div>Edite le: ${printedAt}</div>
        ${sheet.criteria.map(line => `<div>${escapeHtml(line)}</div>`).join('')}
        <div class="totals">
          <div class="row"><span>Commandes:</span><span class="value">${sheet.stops.length}</span></div>
          <div class="row"><span>Montant:</span><span class="value">${amount(total)}</span></div>
          <div class="row"><span>Reste a payer:</span><span class="value">${amount(due)}</span></div>
          <div class="row"><span>Reliquat:</span><span class="value">${amount(refund)}</span></div>
        </div>
      </div>
    </body>
    </html>
  `;
}
