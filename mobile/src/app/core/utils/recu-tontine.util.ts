import { computeTontineOrderBalance, tontineOrderBalanceLabels } from './tontine-order-balance.util';

/**
 * Reçu tontine texte (commande et livraison) : une seule mise en page, seuls le titre, le statut
 * et le libellé de date changent.
 *
 * L'impression passe par le service d'impression Android, qui relit le HTML comme du texte et
 * perd les flex et les bordures. Chaque ligne est donc composée ici à largeur fixe (`COLS`) et
 * rendue dans un `<pre>` : ce que l'on compose est ce qui sort sur le ticket.
 */

/** Largeur du ticket en caractères (papier 58 mm). À ajuster si l'imprimante coupe les lignes. */
export const COLS = 32;

/**
 * Une ligne du ticket. Toutes les lignes ont la même taille : le service d'impression relit le HTML
 * comme du texte brut et applique la plus grande taille rencontrée à tout le ticket (double largeur,
 * lignes coupées vers 16 caractères). Aucune ligne n'est donc agrandie.
 */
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
  /** `RECU DE COMMANDE` ou `RECU DE LIVRAISON`. */
  title: string;
  reference: string;
  date: string;
  time?: string;
  status: string;
  /** Libellé de la date particulière : `Livraison prevue` (commande) ou `Livre le` (livraison). */
  extraDateLabel?: string;
  extraDate?: string;
  /** Ligne libre sous le statut, par ex. la session. */
  session?: string;
  memberName: string;
  memberPhone?: string;
  commercial: string;
  items: TontineReceiptItem[];
  /** Imprime `3 x 5 000  15 000 F` sous chaque article (paramètre SHOW_RECEIPT_UNIT_PRICE). */
  showUnitPrice: boolean;
  /** Solde net cotisé ; `null` quand il est inconnu : seul le total de la commande est imprimé. */
  netContribution?: number | null;
  totalAmount: number;
  /** Une commande remise parle de total cotisé, utilisé et restant. */
  delivered: boolean;
  authenticityCode?: string | null;
}

/** Retire les accents : l'imprimante thermique ne les gère pas. */
export function toAscii(text: string | null | undefined): string {
  return String(text ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[‘’]/g, "'")
    .replace(/[–—]/g, '-')
    .replace(/[^\x20-\x7e]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/** 30150 → `30 150` (espace simple, le fr-FR met une espace fine que l'imprimante n'imprime pas). */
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

/** `gauche` collé à gauche, `droite` collé à droite ; la gauche est coupée si la ligne déborde. */
export function padRow(left: string, right: string, width: number = COLS): string {
  const maxLeft = Math.max(0, width - right.length - 1);
  const l = left.length > maxLeft ? left.slice(0, maxLeft) : left;
  return l + ' '.repeat(Math.max(1, width - l.length - right.length)) + right;
}

/** Coupe un texte en lignes de `width` caractères au plus, aux espaces quand c'est possible. */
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

/** Nom à gauche et `xN` aligné à droite ; un nom trop long passe sur plusieurs lignes, `xN` sur la dernière. */
function itemLines(item: TontineReceiptItem, showUnitPrice: boolean): ReceiptLine[] {
  const qty = `x${item.quantity}`;
  const nameLines = wrapText(toAscii(item.name) || 'ARTICLE', COLS - qty.length - 1).map(l => l.toUpperCase());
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

/**
 * Bloc des montants du reçu : solde net, montant de la commande, puis soit le reste à payer,
 * soit le reliquat à restituer. Même fonction pour le reçu et la fiche de tournée.
 */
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
  const info = (label: string, value: string): ReceiptLine => {
    const prefix = `${label.padEnd(7)}: `;
    return { text: prefix + value };
  };
  const lines: ReceiptLine[] = [];
  const push = (...added: ReceiptLine[]) => lines.push(...added);
  const text = (value: string): ReceiptLine => ({ text: value });

  // En-tête
  push(text(double), text(center('AMENOUVEVE-YAVEH', COLS)));
  push(text(center(toAscii(model.title), COLS)), text(center('TONTINE', COLS)), text(double));

  // Références
  push(info('Ref', toAscii(model.reference) || 'N/A'));
  push(info('Date', [model.date, model.time].filter(Boolean).join('  ')));
  push(info('Statut', toAscii(model.status)));
  if (model.session) {
    push(info('Session', toAscii(model.session)));
  }
  if (model.extraDateLabel && model.extraDate) {
    push(text(`${toAscii(model.extraDateLabel)} : ${model.extraDate}`));
  }
  push(text(single));

  // Membre
  push(text('MEMBRE'), text(toAscii(model.memberName).toUpperCase() || 'CLIENT'));
  if (model.memberPhone) {
    push(text(`Tel : ${toAscii(model.memberPhone)}`));
  }
  push(text(`Commercial : ${toAscii(model.commercial) || 'N/A'}`), text(single));

  // Articles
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

  // Montants
  push(...buildTontineOrderBalanceLines(model.netContribution, model.totalAmount, model.delivered));
  push(text(double));

  // Pied de page
  push(text(center('Merci pour votre confiance', COLS)));
  const code = toAscii(model.authenticityCode);
  if (code) {
    push(text(''), text(center(code, COLS)));
    push(text(center('Verif. recu : Elykia', COLS)));
  }
  push(text(double));
  return lines;
}

function escapeHtml(value: string): string {
  return value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

/** Document HTML du reçu : une ligne = un `<pre>`, tout en gras, une seule taille, police à chasse fixe de `COLS` colonnes. */
export function renderTontineReceiptHtml(lines: ReceiptLine[], title: string): string {
  const body = lines
    .map(line => `<pre>${escapeHtml(line.text) || ' '}</pre>`)
    .join('\n');
  return `<!DOCTYPE html>
<html>
<head>
  <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
  <title>${escapeHtml(title)}</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
    @media print { @page { margin: 1mm; } }
    body { width: 56mm; font-family: 'Courier New', Courier, monospace; font-weight: bold; }
    pre { font-family: 'Courier New', Courier, monospace; font-weight: bold; font-size: 11px; white-space: pre; line-height: 1.3; }
  </style>
</head>
<body>
${body}
</body>
</html>`;
}
