import { CompanyPackCard } from '../services/customer-company-pack.service';

function normalize(value: string): string {
  return value
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim();
}

/** Image du pack entreprise si le nom du lot correspond à une carte marketing. */
export function packCardImage(packName: string, cards: CompanyPackCard[]): string | null {
  const needle = normalize(packName);
  if (!needle) {
    return null;
  }
  const match = cards.find((card) => {
    const title = normalize(card.title);
    return title.length >= 4 && (needle.includes(title) || title.includes(needle));
  });
  return match?.image ?? null;
}
