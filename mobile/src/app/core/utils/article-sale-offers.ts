export interface ArticleSalePackPrice {
  quantity: number;
  salePrice: number;
}

export interface SaleOfferView {
  mode: string;
  label: string;
  unitsPerPack: number;
  salePrice: number;
}

export interface ArticlePackagingSnapshot {
  packagingType?: string | null;
  unitsPerPackage?: number | null;
  unitsPerHalfPackage?: number | null;
  wholesaleSalePrice?: number | null;
  halfWholesaleSalePrice?: number | null;
  salePacks?: ArticleSalePackPrice[] | null;
  sellingPrice?: number | null;
  creditSalePrice?: number | null;
}

function wholeNumber(value: unknown): number | null {
  const number = Number(value);
  return Number.isFinite(number) && number > 0 ? Math.floor(number) : null;
}

function finiteNumber(value: unknown): number | null {
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

export function normalizeSalePacks(packs: unknown): ArticleSalePackPrice[] {
  if (!Array.isArray(packs)) {
    return [];
  }
  return packs
    .map(pack => ({
      quantity: wholeNumber(pack?.quantity),
      salePrice: finiteNumber(pack?.salePrice)
    }))
    .filter(pack => pack.quantity != null && pack.salePrice != null)
    .map(pack => ({ quantity: pack.quantity as number, salePrice: pack.salePrice as number }))
    .sort((a, b) => a.quantity - b.quantity);
}

/** Demi-gros d'un colis pair : la moitié. Un colis impair n'en a un que s'il a été saisi. */
export function halfUnits(article: ArticlePackagingSnapshot): number | null {
  const explicit = wholeNumber(article.unitsPerHalfPackage);
  if (explicit) {
    return explicit;
  }
  const units = wholeNumber(article.unitsPerPackage);
  if (units && units % 2 === 0) {
    return units / 2;
  }
  return null;
}

/**
 * Offres hors ligne à partir du catalogue local.
 * Le prix de lot serveur, s'il a été lu en ligne, reste prioritaire via overlay.
 */
export function saleOffersFromArticle(article: ArticlePackagingSnapshot, fallbackPrice: number): SaleOfferView[] {
  const unitPrice = finiteNumber(article.sellingPrice) ?? finiteNumber(article.creditSalePrice) ?? fallbackPrice;
  const offers: SaleOfferView[] = [
    { mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: unitPrice }
  ];
  const units = wholeNumber(article.unitsPerPackage);
  const wholesale = finiteNumber(article.wholesaleSalePrice);
  if (units && wholesale != null) {
    offers.push({ mode: 'WHOLESALE', label: 'Gros', unitsPerPack: units, salePrice: wholesale });
  }
  const half = halfUnits(article);
  const halfPrice = finiteNumber(article.halfWholesaleSalePrice)
    ?? (half && wholesale != null && units ? Math.round((wholesale * half) / units) : null);
  if (half && halfPrice != null) {
    offers.push({ mode: 'HALF_WHOLESALE', label: 'Demi-gros', unitsPerPack: half, salePrice: halfPrice });
  }
  for (const pack of normalizeSalePacks(article.salePacks)) {
    offers.push({
      mode: 'FREE',
      label: `Lot de ${pack.quantity}`,
      unitsPerPack: pack.quantity,
      salePrice: pack.salePrice
    });
  }
  return offers;
}

/** Garde le prix de lot déjà lu sur le serveur quand l'offre locale a le même conditionnement. */
export function overlayServerPrices(local: SaleOfferView[], server: SaleOfferView[] | null | undefined): SaleOfferView[] {
  if (!server?.length) {
    return local;
  }
  return local.map(offer => {
    const match = server.find(item => item.mode === offer.mode && item.unitsPerPack === offer.unitsPerPack);
    return match ? { ...offer, salePrice: match.salePrice, label: match.label || offer.label } : offer;
  });
}
