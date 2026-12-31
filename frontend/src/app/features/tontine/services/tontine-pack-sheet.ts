import { TontinePackView } from './tontine-pack-v2.service';

/**
 * Manque prévu d'une adhésion tardive (RG-28), calculé comme le suivi des packs : trente mises nettes de part
 * société par mois, du mois d'adhésion au dernier mois de la session, onze au plus.
 */
export function packShortfall(price: number, dailyStake: number, endDate: string | null | undefined, today: Date): number {
  if (!endDate) return 0;
  const months = (Number(endDate.slice(0, 4)) - today.getFullYear()) * 12 + Number(endDate.slice(5, 7)) - today.getMonth();
  return Math.max(0, price - dailyStake * 30 * Math.min(11, Math.max(0, months)));
}

const money = (value: number) => `${Math.round(value).toLocaleString('fr-FR')} F CFA`;

/** Fiche pack remise au client : composition, prix et économie. Ni coût ni marge. */
export function printPackSheet(pack: TontinePackView): boolean {
  const win = window.open('', '_blank', 'width=720,height=900');
  if (!win) return false;
  const doc = win.document;
  const add = (tag: string, text: string, parent: HTMLElement = doc.body) => {
    const node = doc.createElement(tag);
    node.textContent = text;
    parent.appendChild(node);
    return node;
  };
  doc.title = `Fiche pack ${pack.name}`;
  add('style', 'body{margin:24px}table{width:100%;border-collapse:collapse}'
    + 'td,th{border:1px solid;padding:6px;text-align:left}', doc.head);
  add('h1', pack.name);
  if (pack.description) add('p', pack.description);
  add('p', `Prix du pack : ${money(pack.packPrice)}`);
  if (pack.discountAmount > 0) add('p', `Vous économisez ${money(pack.discountAmount)}`);
  add('p', `Mise conseillée : ${money(pack.associatedDailyStake)} par jour`);
  const table = add('table', '');
  const head = add('tr', '', table);
  add('th', 'Article', head);
  add('th', 'Quantité', head);
  for (const item of pack.items) {
    const row = add('tr', '', table);
    const name = item.packLabel ? `${item.articleName} (${item.packLabel})` : item.articleName;
    const others = (item.variants ?? []).filter((v) => v.articleId !== item.articleId).map((v) => v.articleName);
    add('td', others.length ? `${name} (au choix : ${others.join(', ')})` : name, row);
    add('td', String(item.quantity), row);
  }
  win.focus();
  win.print();
  return true;
}
