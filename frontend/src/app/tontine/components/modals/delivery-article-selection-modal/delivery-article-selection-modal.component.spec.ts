import {
  DeliveryArticleSelectionModalComponent,
  buildStockArticleRows,
  directDeliveryBlocker,
  offerForItem,
  packQuantityOfItem,
  StockArticleRow
} from './delivery-article-selection-modal.component';
import { TontineSessionStatus } from '../../../types/tontine.types';
import { Article as CatalogArticle } from 'src/app/article/service/item.service';

describe('DeliveryArticleSelectionModalComponent article labels', () => {
  const component = Object.create(DeliveryArticleSelectionModalComponent.prototype) as DeliveryArticleSelectionModalComponent;

  const article = (partial: Partial<CatalogArticle>): CatalogArticle =>
    ({
      id: 1,
      name: 'REF-INT',
      commercialName: 'HUILE AICHA 5L',
      marque: 'Aicha',
      type: 'Huile',
      purchasePrice: 1000,
      sellingPrice: 1500,
      ...partial,
    }) as CatalogArticle;

  it('concatenates commercialName and name with two spaces', () => {
    expect(component.formatArticleLabel(article({}))).toBe('HUILE AICHA 5L  REF-INT');
  });

  it('falls back to the remaining field when one is empty', () => {
    expect(component.formatArticleLabel(article({ commercialName: '' }))).toBe('REF-INT');
    expect(component.formatArticleLabel(article({ commercialName: undefined }))).toBe('REF-INT');
    expect(component.formatArticleLabel(article({ name: '' }))).toBe('HUILE AICHA 5L');
  });

  it('falls back to article id when both names are empty', () => {
    expect(component.formatArticleLabel(article({ commercialName: '', name: '' }))).toBe('Article #1');
  });
});

describe('buildStockArticleRows', () => {
  it('shows available, reserved and free quantities, never below zero', () => {
    const rows = buildStockArticleRows([
      { articleId: 2, articleName: 'Riz 25 kg', unitPrice: 15000, availableQuantity: 5 },
      { articleId: 1, articleName: 'Huile 5 L', unitPrice: 6000, availableQuantity: 2 },
      { articleId: 3, articleName: 'Sucre', unitPrice: 1000, availableQuantity: 0 }
    ], [
      { articleId: 2, reservedQuantity: 3, orderCount: 2 },
      { articleId: 1, reservedQuantity: 4, orderCount: 1 }
    ]);

    expect(rows.map(row => row.articleName)).toEqual(['Huile 5 L', 'Riz 25 kg']);
    expect(rows[0]).toEqual(jasmine.objectContaining({ available: 2, reserved: 4, free: 0 }));
    expect(rows[1]).toEqual(jasmine.objectContaining({ available: 5, reserved: 3, free: 2 }));
  });

  it('reads the stock from a paged response', () => {
    const rows = buildStockArticleRows({ data: { content: [{ articleId: 1, articleName: 'Riz', unitPrice: 1, availableQuantity: 1 }] } }, []);

    expect(rows.length).toBe(1);
    expect(rows[0].reserved).toBe(0);
  });
});

describe('directDeliveryBlocker', () => {
  const stock: StockArticleRow[] = [
    { articleId: 1, articleName: 'Riz', unitPrice: 1000, available: 4, reserved: 0, free: 4 }
  ];

  it('allows a direct delivery from the stock when the net balance covers the total', () => {
    expect(directDeliveryBlocker(TontineSessionStatus.CLOSED,
      [{ articleId: 1, articleName: 'Riz', units: 4 }], stock, 4000, 4000)).toBeNull();
  });

  it('refuses before the session is closed', () => {
    expect(directDeliveryBlocker(TontineSessionStatus.ACTIVE,
      [{ articleId: 1, articleName: 'Riz', units: 1 }], stock, 1000, 5000)).toContain('clôturée');
  });

  it('refuses an article outside the commercial stock', () => {
    expect(directDeliveryBlocker(TontineSessionStatus.CLOSED,
      [{ articleId: 9, articleName: 'Huile', units: 1 }], stock, 1000, 5000)).toContain('pas dans le stock');
  });

  it('adds the units of the same article before checking the stock', () => {
    expect(directDeliveryBlocker(TontineSessionStatus.CLOSED, [
      { articleId: 1, articleName: 'Riz', units: 3 },
      { articleId: 1, articleName: 'Riz', units: 2 }
    ], stock, 5000, 9000)).toContain('Stock insuffisant');
  });

  it('refuses when the net balance does not cover the total', () => {
    expect(directDeliveryBlocker(TontineSessionStatus.CLOSED,
      [{ articleId: 1, articleName: 'Riz', units: 2 }], stock, 2000, 1500)).toContain('ne couvre pas');
  });
});

describe('order prefill', () => {
  const offers = [
    { mode: 'UNIT' as const, label: 'Unité', unitsPerPack: 1, salePrice: 1000 },
    { mode: 'WHOLESALE' as const, label: 'Carton de 12', unitsPerPack: 12, salePrice: 11000 }
  ];

  it('picks the offer of the ordered pack and its pack count', () => {
    const offer = offerForItem(offers, { salePackMode: 'WHOLESALE', unitsPerPack: 12 });
    expect(offer.mode).toBe('WHOLESALE');
    expect(packQuantityOfItem({ quantity: 24, packCount: 2 }, offer)).toBe(2);
  });

  it('falls back to the unit offer and the unit quantity', () => {
    const offer = offerForItem(offers, { salePackMode: null, unitsPerPack: null });
    expect(offer.mode).toBe('UNIT');
    expect(packQuantityOfItem({ quantity: 3, packCount: null }, offer)).toBe(3);
  });
});