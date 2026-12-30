import { computeTontineOrderBalance, tontineOrderBalanceLabels } from './tontine-order-balance.util';

/**
 * Reçu tontine texte : l'imprimante de ceinture relit le HTML comme du texte.
 * Chaque ligne est composée à largeur fixe et rendue dans un `<pre>`, avec une seule taille.
 */

export const COLS = 32;

export interface ReceiptLine {
  text: string;
}

export interface TontineReceiptItem {
  name: string;
  quantity: number;
  unitPrice?: number | null;
  totalPrice?: number | null;
}

export interface TontineReceiptModel {
  companyName: string;
  title: string;
  reference: string;
  date: string;
  time?: string;
  status: string;
  extraDateLabel?: string;
  extraDate?: string;
  session?: string;
  /** Pack suivi par le membre (E11). */
  packLabel?: string | null;
  /** Économie et espèces à rendre du pack (V2-K5). */
  packLines?: string[];
  memberName: string;
  memberPhone?: string;
  commercial: string;
  items: TontineReceiptItem[];
  showUnitPrice: boolean;
  netContribution?: number | null;
  totalAmount: number;
  delivered: boolean;
  authenticityCode?: string | null;
}

export function toAscii(text: string | null | undefined): string {
  return String(text ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[‘’]/g, "'")
    .replace(/[–—]/g, '-')
    .replace(/[^\x20-\x7e]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function formatAmount(value: number | null | undefined): string {
  const amount = typeof value === 'number' && Number.isFinite(value) ? value : 0;
  const rounded = Math.round(amount * 100) / 100;
  const [integer, decimals] = rounded.toFixed(Number.isInteger(rounded) ? 0 : 2).split('.');
  const grouped = integer.replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
  return decimals ? `${grouped},${decimals}` : grouped;
}

function center(text: string, width: number): string {
  const clipped = text.length > width ? text.slice(0, width) : text;
  return ' '.repeat(Math.floor((width - clipped.length) / 2)) + clipped;
}

export function padRow(left: string, right: string, width: number = COLS): string {
  const maxLeft = Math.max(0, width - right.length - 1);
  const clipped = left.length > maxLeft ? left.slice(0, maxLeft) : left;
  return clipped + ' '.repeat(Math.max(1, width - clipped.length - right.length)) + right;
}

export function wrapText(text: string, width: number): string[] {
  const lines: string[] = [];
  let current = '';
  for (const word of text.split(' ').filter(Boolean)) {
    let rest = word;
    while (rest.length > width) {
      if (current) {
        lines.push(current);
        current = '';
      }
      lines.push(rest.slice(0, width));
      rest = rest.slice(width);
    }
    if (!current) {
      current = rest;
    } else if (current.length + 1 + rest.length <= width) {
      current += ` ${rest}`;
    } else {
      lines.push(current);
      current = rest;
    }
  }
  if (current || lines.length === 0) {
    lines.push(current);
  }
  return lines;
}

function itemLines(item: TontineReceiptItem, showUnitPrice: boolean): ReceiptLine[] {
  const qty = `x${item.quantity}`;
  const nameLines = wrapText(toAscii(item.name) || 'ARTICLE', COLS - qty.length - 1).map(line => line.toUpperCase());
  const lines: ReceiptLine[] = nameLines.map((text, index) => ({
    text: index === nameLines.length - 1 ? padRow(text, qty) : text
  }));
  if (showUnitPrice) {
    lines.push({
      text: padRow(`  ${item.quantity} x ${formatAmount(item.unitPrice)}`, `${formatAmount(item.totalPrice)} F`)
    });
  }
  return lines;
}

export function buildTontineOrderBalanceLines(
  netContribution: number | null | undefined,
  orderTotal: number,
  delivered: boolean
): ReceiptLine[] {
  const hasBalance = netContribution !== null && netContribution !== undefined;
  if (!hasBalance) {
    return [{ text: padRow('TOTAL', `${formatAmount(orderTotal)} F`) }];
  }
  const balance = computeTontineOrderBalance(netContribution, orderTotal);
  const raw = tontineOrderBalanceLabels(delivered);
  const label = (value: string) => toAscii(value);
  const dueTitle = balance.amountDue > 0 ? raw.due : raw.refundable;
  const last = balance.amountDue > 0 ? balance.amountDue : balance.refundableBalance;
  return [
    { text: padRow(label(raw.net), `${formatAmount(balance.netContribution)} F`) },
    { text: padRow(label(raw.total), `${formatAmount(balance.orderTotal)} F`) },
    { text: '-'.repeat(COLS) },
    { text: center(label(dueTitle).toUpperCase(), COLS) },
    { text: center(`${formatAmount(last)} F`, COLS) }
  ];
}

export function buildTontineReceiptLines(model: TontineReceiptModel): ReceiptLine[] {
  const double = '='.repeat(COLS);
  const single = '-'.repeat(COLS);
  const info = (label: string, value: string): ReceiptLine => ({
    text: `${label.padEnd(7)}: ${value}`
  });
  const lines: ReceiptLine[] = [];
  const push = (...added: ReceiptLine[]) => lines.push(...added);
  const text = (value: string): ReceiptLine => ({ text: value });

  push(text(double), text(center(toAscii(model.companyName) || 'ELYKIA', COLS)));
  push(text(center(toAscii(model.title), COLS)), text(center('TONTINE', COLS)), text(double));

  push(info('Ref', toAscii(model.reference) || 'N/A'));
  push(info('Date', [model.date, model.time].filter(Boolean).join('  ')));
  push(info('Statut', toAscii(model.status)));
  if (model.session) {
    push(info('Session', toAscii(model.session)));
  }
  if (model.packLabel) {
    push(...wrapText(`Pack : ${toAscii(model.packLabel)}`, COLS).map(text));
  }
  if (model.extraDateLabel && model.extraDate) {
    push(text(`${toAscii(model.extraDateLabel)} : ${model.extraDate}`));
  }
  push(text(single));

  push(text('MEMBRE'), text(toAscii(model.memberName).toUpperCase() || 'CLIENT'));
  if (model.memberPhone) {
    push(text(`Tel : ${toAscii(model.memberPhone)}`));
  }
  push(text(`Commercial : ${toAscii(model.commercial) || 'N/A'}`), text(single));

  push(text(padRow('ARTICLES', 'QTE')), text(single));
  if (model.items.length === 0) {
    push(text('Aucun article'));
  }
  for (const item of model.items) {
    push(...itemLines(item, model.showUnitPrice));
  }
  push(text(single));
  const totalQty = model.items.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0);
  push(text(padRow('Total articles', String(totalQty))), text(double));

  push(...buildTontineOrderBalanceLines(model.netContribution, model.totalAmount, model.delivered));
  for (const line of model.packLines ?? []) {
    push(...wrapText(toAscii(line), COLS).map(text));
  }
  push(text(double));

  push(text(center('Merci pour votre confiance', COLS)));
  const code = toAscii(model.authenticityCode);
  if (code) {
    push(text(padRow('', code)));
    push(text(padRow('', 'verif. recu Elykia')));
  }
  push(text(double));
  return lines;
}

export interface TontineMembershipReceiptModel {
  companyName: string;
  date: string;
  session?: string;
  memberName: string;
  memberPhone?: string;
  commercial: string;
  dailyStake: number;
  packs: { name: string; price?: number | null }[];
  savings?: number;
  membershipFee?: number;
}

/** Reçu d'adhésion : pack, mise, économie et droit d'entrée. Ni solde ni part société. */
export function buildTontineMembershipLines(model: TontineMembershipReceiptModel): ReceiptLine[] {
  const double = '='.repeat(COLS);
  const lines: ReceiptLine[] = [];
  const push = (...values: string[]) => lines.push(...values.map(value => ({ text: value })));

  push(double, center(toAscii(model.companyName) || 'ELYKIA', COLS), center("RECU D'ADHESION", COLS),
    center('TONTINE', COLS), double);
  push(`Date   : ${model.date}`);
  if (model.session) push(`Session: ${toAscii(model.session)}`);
  push('-'.repeat(COLS), 'MEMBRE', toAscii(model.memberName).toUpperCase() || 'CLIENT');
  if (model.memberPhone) push(`Tel : ${toAscii(model.memberPhone)}`);
  push(`Commercial : ${toAscii(model.commercial) || 'N/A'}`, '-'.repeat(COLS));
  for (const pack of model.packs) {
    push(...wrapText(`Pack : ${toAscii(pack.name)}`, COLS));
    if (pack.price) push(padRow('  Prix', `${formatAmount(pack.price)} F`));
  }
  push(padRow('Mise par jour', `${formatAmount(model.dailyStake)} F`));
  if (model.savings) push(padRow('Economie pack', `${formatAmount(model.savings)} F`));
  if (model.membershipFee) push(padRow("Droit d'entree", `${formatAmount(model.membershipFee)} F`));
  push(double, center('Merci pour votre confiance', COLS), double);
  return lines;
}

export function renderTontineReceiptHtml(lines: ReceiptLine[], title: string): string {
  const body = lines.map(line => escapeHtml(line.text)).join('\n');
  return `<!DOCTYPE html>
<html>
<head>
  <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
  <title>${escapeHtml(title)}</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
    @media print { @page { margin: 1mm; } }
    body { font-family: 'Courier New', Courier, monospace; font-size: 12px; font-weight: bold; line-height: 1.25; width: 56mm; }
    pre { font-family: inherit; font-size: 12px; font-weight: bold; white-space: pre; margin: 0; }
  </style>
</head>
<body><pre>${body}</pre></body>
</html>`;
}

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}
