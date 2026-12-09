import {
    halfUnits,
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
});
