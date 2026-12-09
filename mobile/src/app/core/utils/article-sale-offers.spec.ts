import {
    buildArticleWriteSet,
    halfUnits,
    offersSignature,
    overlayServerPrices,
    mergePackaging,
    offersWithinUnits,
    saleOffersFromArticle
} from './article-sale-offers';

describe('article sale offers', () => {
    const carton = {
        sellingPrice: 1000,
        packagingType: 'CARTON',
        unitsPerPackage: 12,
        wholesaleSalePrice: 10000,
        halfWholesaleSalePrice: 5500,
        salePacks: [{ quantity: 3, salePrice: 2500 }]
    };

    it('lists unit, wholesale, half and a free offer from the catalogue prices', () => {
        expect(saleOffersFromArticle(carton)).toEqual([
            { mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: 1000 },
            { mode: 'WHOLESALE', label: 'Gros', unitsPerPack: 12, salePrice: 10000 },
            { mode: 'HALF_WHOLESALE', label: 'Demi-gros', unitsPerPack: 6, salePrice: 5500 },
            { mode: 'CUSTOM', label: 'Pack 3', unitsPerPack: 3, salePrice: 2500 }
        ]);
    });

    it('skips a half-pack when the carton size is odd and none was entered', () => {
        expect(halfUnits({ packagingType: 'CARTON', unitsPerPackage: 5, unitsPerHalfPackage: null })).toBeNull();
        expect(saleOffersFromArticle({
            sellingPrice: 100,
            packagingType: 'CARTON',
            unitsPerPackage: 5,
            wholesaleSalePrice: 400
        }).map(offer => offer.mode)).toEqual(['UNIT', 'WHOLESALE']);
    });

    it('hides a pack that does not fit the available units', () => {
        const offers = saleOffersFromArticle(carton);
        expect(offersWithinUnits(offers, 10).map(offer => offer.label)).toEqual(['Unité', 'Demi-gros', 'Pack 3']);
        expect(offersWithinUnits(offers).length).toBe(4);
    });

    it('keeps stored packaging when a partial save does not send it', () => {
        const stored = {
            packagingType: 'CARTON',
            unitsPerPackage: 12,
            unitsPerHalfPackage: null,
            wholesaleSalePrice: 10000,
            halfWholesaleSalePrice: 5500,
            salePacks: [{ quantity: 3, salePrice: 2500 }]
        };

        const merged = mergePackaging({ id: '1', sellingPrice: 1000 }, stored);

        expect(merged.replacePacks).toBeFalse();
        expect(merged.snapshot).toEqual(stored);
    });

    it('replaces free offers when the catalogue payload includes them', () => {
        const merged = mergePackaging({
            packagingType: 'CARTON',
            unitsPerPackage: 12,
            wholesaleSalePrice: 9000,
            salePacks: [{ quantity: 4, salePrice: 3000 }]
        });

        expect(merged.replacePacks).toBeTrue();
        expect(merged.snapshot.wholesaleSalePrice).toBe(9000);
        expect(merged.snapshot.salePacks).toEqual([{ quantity: 4, salePrice: 3000 }]);
    });

    it('rounds catalogue prices to 2 decimals like the server', () => {
        const offers = saleOffersFromArticle({ sellingPrice: 10.005 });
        expect(offers[0].salePrice).toBe(10.01);
    });

    it('reuses the last server price while the catalogue has not changed', () => {
        const catalog = saleOffersFromArticle(carton);
        const lot = catalog.map(o => o.mode === 'WHOLESALE' ? { ...o, salePrice: 9500 } : o);
        const cached = { signature: offersSignature(catalog), offers: lot };

        expect(overlayServerPrices(catalog, cached).find(o => o.mode === 'WHOLESALE')?.salePrice).toBe(9500);
        expect(overlayServerPrices(catalog, cached).find(o => o.mode === 'UNIT')?.salePrice).toBe(1000);
    });

    it('ignores the cached server price once the catalogue price changed', () => {
        const before = saleOffersFromArticle(carton);
        const cached = { signature: offersSignature(before), offers: before.map(o => ({ ...o, salePrice: 1 })) };
        const after = saleOffersFromArticle({ ...carton, wholesaleSalePrice: 11000 });

        expect(overlayServerPrices(after, cached)).toEqual(after);
        expect(overlayServerPrices(after, null)).toEqual(after);
    });

    describe('buildArticleWriteSet', () => {
        const hash = (data: any, keys: string[]) => JSON.stringify(keys.map(k => data[k]));
        const resolve = (a: any) => ({ state: 'ENABLED', stockQuantity: a.stockQuantity, sellingPrice: a.sellingPrice ?? 0 });

        it('writes free offers before the article so a failed batch is retried', () => {
            const { statements, written } = buildArticleWriteSet(
                [{ id: 1, name: 'A', sellingPrice: 100, salePacks: [{ quantity: 3, salePrice: 250 }] }],
                new Map(), new Map(), resolve, hash, 'now');

            expect(written).toBe(1);
            expect(statements[0].statement).toContain('DELETE FROM article_sale_packs');
            expect(statements[1].statement).toContain('INSERT INTO article_sale_packs');
            expect(statements[2].statement).toContain('INSERT INTO articles');
        });

        it('skips an unchanged article and updates a changed one', () => {
            const article = { id: 1, name: 'A', sellingPrice: 100 };
            const first = buildArticleWriteSet([article], new Map(), new Map(), resolve, hash, 'now');
            const stored = (first.statements[0].values as any[])[16];
            const same = buildArticleWriteSet([article], new Map([['1', { syncHash: stored, state: 'ENABLED' }]]),
                new Map(), resolve, hash, 'now');
            const changed = buildArticleWriteSet([{ ...article, sellingPrice: 120 }],
                new Map([['1', { syncHash: stored, state: 'ENABLED' }]]), new Map(), resolve, hash, 'now');

            expect(same.written).toBe(0);
            expect(changed.statements[0].statement).toContain('UPDATE articles');
        });
    });
});
