import {
  DeliveryArticleSelectionModalComponent,
  buildStockArticleRows,
  canAdjustSocietyShareInOrder,
  directDeliveryBlocker,
  offerForItem,
  orderBalancesAfterSocietyShare,
  packQuantityOfItem,
  societyShareStepRequiredForOrder,
  StockArticleRow
} from './delivery-article-selection-modal.component';
import { TontineMember, TontineSessionStatus } from '../../../types/tontine.types';
import { Article as CatalogArticle } from '@features/article/service/item.service';

describe('DeliveryArticleSelectionModalComponent article labels', () => {
    const component = Object.create(DeliveryArticleSelectionModalComponent.prototype) as DeliveryArticleSelectionModalComponent;

    const article = (partial: Partial<CatalogArticle>): CatalogArticle => ({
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
        expect(rows[0]).toEqual(expect.objectContaining({ available: 2, reserved: 4, free: 0 }));
        expect(rows[1]).toEqual(expect.objectContaining({ available: 5, reserved: 3, free: 2 }));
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

describe('orderBalancesAfterSocietyShare', () => {
  const member = {
    totalContribution: 100000,
    totalDeliveryCollections: 0,
    availableContribution: 90000,
    societyShare: 10000,
    societyShareComputed: 10000,
    projectedBalance: 120000
  };

  it('keeps server balances when no draft is entered', () => {
    expect(orderBalancesAfterSocietyShare(member, null)).toEqual({
      availableBalance: 90000,
      projectedBalance: 120000,
      orderCeiling: 120000
    });
  });

  it('recomputes available and lowers the ceiling when the share increases', () => {
    const balances = orderBalancesAfterSocietyShare(member, 15000);
    expect(balances.availableBalance).toBe(85000);
    expect(balances.projectedBalance).toBe(115000);
    expect(balances.orderCeiling).toBe(115000);
  });

  it('raises available when the share decreases without raising the projected ceiling', () => {
    const balances = orderBalancesAfterSocietyShare(member, 5000);
    expect(balances.availableBalance).toBe(95000);
    expect(balances.projectedBalance).toBe(120000);
    expect(balances.orderCeiling).toBe(120000);
  });
});

describe('societyShareStepRequiredForOrder', () => {
  const member = (partial: Partial<TontineMember>): Pick<TontineMember,
    'societyShareStatus' | 'societyShareLocked' | 'deliveryStatus'
    | 'totalContribution' | 'totalDeliveryCollections' | 'tontineSession'> => ({
    societyShareStatus: 'AUTO',
    societyShareLocked: false,
    deliveryStatus: 'PENDING' as TontineMember['deliveryStatus'],
    totalContribution: 50000,
    totalDeliveryCollections: 0,
    tontineSession: { societyShareAdjustmentMode: 'MANDATORY' } as TontineMember['tontineSession'],
    ...partial
  });

  it('requires the step for a mandatory session with an automatic share', () => {
    expect(societyShareStepRequiredForOrder(member({}))).toBe(true);
  });

  it('skips the step when a draft is already entered', () => {
    expect(societyShareStepRequiredForOrder(member({}), 'MANDATORY', { amount: 1000, comment: null })).toBe(false);
  });

  it('skips the step when the share is already validated', () => {
    expect(societyShareStepRequiredForOrder(member({ societyShareStatus: 'CONFIRMED' }))).toBe(false);
  });

  it('hides the adjust action when the session disables it', () => {
    expect(canAdjustSocietyShareInOrder(member({
      tontineSession: { societyShareAdjustmentMode: 'DISABLED' } as TontineMember['tontineSession']
    }))).toBe(false);
  });
});