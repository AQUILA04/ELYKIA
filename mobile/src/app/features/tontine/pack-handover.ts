import { MemberPack } from './member-packs';

/** V2-K5 : aucune espèce sous une mise de 200 par jour. */
export const MIN_CASH_DAILY_STAKE = 200;

export interface PackPriceRow {
  id: number;
  packPrice: number;
  discountAmount: number;
}

export interface PackHandover {
  cash: number;
  toAccount: number;
  savings: number;
}

/**
 * Aperçu de la remise d'un membre en pack. Le serveur calcule le montant définitif : lui seul connaît le début
 * de chaque pack et la répartition des cotisations. Ici, les mises des packs sont cumulées.
 * Renvoie null en formule libre ou si les prix des packs ne sont pas sur le téléphone.
 */
export function packHandover(
  available: number,
  orderTotal: number,
  packs: MemberPack[],
  prices: PackPriceRow[]
): PackHandover | null {
  if (packs.length === 0) return null;
  const rows = packs.map(pack => prices.find(row =>
    String(row.id) === String(pack.packServerId ?? '') || String(row.id) === pack.packUid));
  if (rows.some(row => !row)) return null;
  const price = rows.reduce((total, row) => total + Number(row!.packPrice), 0);
  const savings = rows.reduce((total, row) => total + Number(row!.discountAmount ?? 0), 0);
  const stake = packs.reduce((total, pack) => total + Number(pack.dailyStake), 0);
  const remainder = Math.max(0, available - orderTotal);
  const cash = stake >= MIN_CASH_DAILY_STAKE
    ? Math.floor(Math.max(0, available - Math.max(orderTotal, price)))
    : 0;
  return { cash, toAccount: Math.max(0, remainder - cash), savings };
}

/** Lignes du reçu : l'économie, et les espèces seulement quand la règle les autorise. */
export function packReceiptLines(handover: PackHandover | null): string[] {
  if (!handover) return [];
  const amount = (value: number) => `${Math.round(value).toLocaleString('fr-FR')} FCFA`;
  const lines: string[] = [];
  if (handover.savings > 0) lines.push(`Economie pack : ${amount(handover.savings)}`);
  if (handover.cash > 0) lines.push(`Especes a rendre : ${amount(handover.cash)}`);
  return lines;
}
