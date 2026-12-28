import { overlayServerPrices, saleOffersFromArticle } from './article-sale-offers';

describe('offres de vente hors ligne', () => {
  it('propose l’unité, le gros et le demi-gros d’un colis pair', () => {
    const offers = saleOffersFromArticle({
      sellingPrice: 500,
      unitsPerPackage: 12,
      wholesaleSalePrice: 5400
    }, 500);
    expect(offers.map(offer => offer.mode)).toEqual(['UNIT', 'WHOLESALE', 'HALF_WHOLESALE']);
    expect(offers[2].unitsPerPack).toBe(6);
    expect(offers[2].salePrice).toBe(2700);
  });

  it('le prix de lot déjà lu en ligne remplace le prix catalogue', () => {
    const local = saleOffersFromArticle({ sellingPrice: 500, unitsPerPackage: 10, wholesaleSalePrice: 4500 }, 500);
    const merged = overlayServerPrices(local, [
      { mode: 'WHOLESALE', label: 'Carton', unitsPerPack: 10, salePrice: 4300 }
    ]);
    expect(merged.find(offer => offer.mode === 'WHOLESALE')?.salePrice).toBe(4300);
  });
});
