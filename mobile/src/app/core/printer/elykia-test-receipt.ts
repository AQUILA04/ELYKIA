import type { PrintOperation } from '@elykia/capacitor-senraise-printer';

/** French grouping, with ordinary spaces: thermal fonts often drop NBSP. */
export function formatFcfa(amount: number): string {
  return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 })
    .format(amount)
    .replace(/[\u202f\u00a0]/g, ' ');
}

/** Date and time in GMT, the business clock (Lomé). */
export function formatReceiptDate(date: Date): string {
  return new Intl.DateTimeFormat('fr-FR', {
    timeZone: 'UTC',
    day: '2-digit',
    month: 'long',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
    .format(date)
    .replace(/[\u202f\u00a0]/g, ' ');
}

/**
 * One text ticket for the Senraise prototype: shop header, three lines, total, date, accents.
 * Not a customer receipt: no authenticity code is stored for this trial.
 */
export function buildElykiaTestReceipt(now: Date): PrintOperation[] {
  return [
    { type: 'align', align: 'center' },
    { type: 'bold', enabled: true },
    { type: 'text', text: 'AMENOUVEVE-YAVEH' },
    { type: 'text', text: 'Elykia' },
    { type: 'bold', enabled: false },
    { type: 'text', text: 'Lomé — Togo' },
    { type: 'feed', lines: 1 },
    { type: 'align', align: 'left' },
    { type: 'text', text: 'Reçu test' },
    { type: 'text', text: formatReceiptDate(now) },
    { type: 'feed', lines: 1 },
    {
      type: 'table',
      columns: ['Riz 25 kg', `${formatFcfa(18_500)} F`],
      weights: [3, 2],
      alignments: ['left', 'right'],
    },
    {
      type: 'table',
      columns: ['Huile 5 L', `${formatFcfa(7_250)} F`],
      weights: [3, 2],
      alignments: ['left', 'right'],
    },
    {
      type: 'table',
      columns: ['Savon', `${formatFcfa(1_000)} F`],
      weights: [3, 2],
      alignments: ['left', 'right'],
    },
    { type: 'feed', lines: 1 },
    { type: 'bold', enabled: true },
    {
      type: 'table',
      columns: ['Total', `${formatFcfa(26_750)} FCFA`],
      weights: [3, 2],
      alignments: ['left', 'right'],
    },
    { type: 'bold', enabled: false },
    { type: 'feed', lines: 1 },
    { type: 'align', align: 'center' },
    { type: 'text', text: 'Merci. À bientôt.' },
    { type: 'feed', lines: 4 },
  ];
}
