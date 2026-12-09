import type { capSQLiteSet } from '@capacitor-community/sqlite';

/**
 * Offres de vente d'un article (unité, gros, demi-gros, offre libre),
 * à partir des prix catalogue. Même règle que le serveur hors prix de lot.
 */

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
    packagingType: string | null;
    unitsPerPackage: number | null;
    unitsPerHalfPackage: number | null;
    wholesaleSalePrice: number | null;
    halfWholesaleSalePrice: number | null;
    salePacks: ArticleSalePackPrice[];
}

export const ARTICLE_SYNC_HASH_KEYS = [
    'id', 'name', 'commercialName', 'creditSalePrice', 'sellingPrice', 'stockQuantity', 'state',
    'packagingType', 'unitsPerPackage', 'unitsPerHalfPackage', 'wholesaleSalePrice', 'halfWholesaleSalePrice', 'salePacks'
];

export function emptyPackaging(): ArticlePackagingSnapshot {
    return {
        packagingType: null,
        unitsPerPackage: null,
        unitsPerHalfPackage: null,
        wholesaleSalePrice: null,
        halfWholesaleSalePrice: null,
        salePacks: []
    };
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

/** Le demi-gros d'un colis pair est la moitié. Un colis impair n'en a un que s'il a été saisi. */
export function halfUnits(article: {
    packagingType?: string | null;
    unitsPerPackage?: number | null;
    unitsPerHalfPackage?: number | null;
}): number | null {
    if (!hasPackaging(article)) {
        return null;
    }
    const units = article.unitsPerPackage as number;
    if (units % 2 === 0) {
        return units / 2;
    }
    const specified = wholeNumber(article.unitsPerHalfPackage);
    if (specified == null || specified < 1 || specified >= units) {
        return null;
    }
    return specified;
}

export function saleOffersFromArticle(article: {
    sellingPrice?: number | null;
    packagingType?: string | null;
    unitsPerPackage?: number | null;
    unitsPerHalfPackage?: number | null;
    wholesaleSalePrice?: number | null;
    halfWholesaleSalePrice?: number | null;
    salePacks?: unknown;
}): SaleOfferView[] {
    const offers: SaleOfferView[] = [];
    const unit = positive(article.sellingPrice);
    if (unit != null) {
        offers.push({ mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: unit });
    }
    const units = wholeNumber(article.unitsPerPackage);
    const wholesale = positive(article.wholesaleSalePrice);
    if (hasPackaging(article) && units != null && wholesale != null) {
        offers.push({ mode: 'WHOLESALE', label: 'Gros', unitsPerPack: units, salePrice: wholesale });
    }
    const half = halfUnits(article);
    const halfPrice = positive(article.halfWholesaleSalePrice);
    if (half != null && halfPrice != null) {
        offers.push({ mode: 'HALF_WHOLESALE', label: 'Demi-gros', unitsPerPack: half, salePrice: halfPrice });
    }
    for (const pack of normalizeSalePacks(article.salePacks)) {
        const price = positive(pack.salePrice);
        if (pack.quantity >= 1 && price != null) {
            offers.push({
                mode: 'CUSTOM',
                label: `Pack ${pack.quantity}`,
                unitsPerPack: pack.quantity,
                salePrice: price
            });
        }
    }
    return offers;
}

/** Sans plafond, toutes les offres. Avec un disponible, seulement les colis qui y tiennent. */
export function offersWithinUnits(offers: SaleOfferView[], availableUnits?: number | null): SaleOfferView[] {
    if (availableUnits == null) {
        return offers;
    }
    return offers.filter(offer => offer.unitsPerPack <= availableUnits);
}

/** Empreinte des offres du catalogue : change dès qu'un prix ou un colis change. */
export function offersSignature(offers: SaleOfferView[]): string {
    return offers.map(o => `${o.mode}:${o.unitsPerPack}:${o.salePrice}`).join('|');
}

export interface CachedServerOffers {
    signature: string;
    offers: SaleOfferView[];
}

/**
 * Le serveur peut vendre au prix du lot (FIFO), que le catalogue ne connaît pas.
 * Hors ligne, on reprend le dernier prix serveur tant que le catalogue n'a pas bougé depuis.
 */
export function overlayServerPrices(catalog: SaleOfferView[], cached?: CachedServerOffers | null): SaleOfferView[] {
    if (!cached || cached.signature !== offersSignature(catalog)) {
        return catalog;
    }
    return catalog.map(offer => {
        const server = cached.offers.find(o => o.mode === offer.mode && o.unitsPerPack === offer.unitsPerPack);
        return server ? { ...offer, salePrice: server.salePrice } : offer;
    });
}

export const ARTICLE_PACKAGING_COLUMNS =
    'packagingType, unitsPerPackage, unitsPerHalfPackage, wholesaleSalePrice, halfWholesaleSalePrice';

const UPDATE_ARTICLE_SQL = `UPDATE articles SET
    name = ?, commercialName = ?, marque = ?, model = ?,
    type = ?, creditSalePrice = ?, sellingPrice = ?, stockQuantity = ?, state = ?,
    ${ARTICLE_PACKAGING_COLUMNS.split(', ').map(c => `${c} = ?`).join(', ')},
    isSync = ?, lastUpdate = ?, syncHash = ?
   WHERE id = ?`;

const INSERT_ARTICLE_SQL = `INSERT INTO articles (
    name, commercialName, marque, model, type,
    creditSalePrice, sellingPrice, stockQuantity, state,
    ${ARTICLE_PACKAGING_COLUMNS},
    isSync, lastUpdate, syncHash, id
   ) VALUES (${new Array(18).fill('?').join(', ')})`;

export interface ExistingArticleRow {
    syncHash: string;
    state: string | null;
    stockQuantity?: number;
    sellingPrice?: number;
}

export interface ResolvedArticleFields {
    state: string;
    stockQuantity: number | undefined;
    sellingPrice: number;
}

/**
 * Prépare en un seul lot d'écritures (donc une seule transaction) les articles à créer ou à
 * mettre à jour et leurs offres libres. Les offres sont écrites d'abord : si le lot échoue,
 * le hash de l'article n'a pas bougé et la synchro suivante recommence.
 */
export function buildArticleWriteSet(
    articles: any[],
    existingById: Map<string, ExistingArticleRow>,
    packagingById: Map<string, ArticlePackagingSnapshot>,
    resolve: (article: any, existing?: ExistingArticleRow) => ResolvedArticleFields,
    hash: (data: any, keys: string[]) => string,
    now: string
): { statements: capSQLiteSet[]; written: number } {
    const packWrites: capSQLiteSet[] = [];
    const articleWrites: capSQLiteSet[] = [];
    const processed = new Set<string>();
    for (const article of articles) {
        if (article?.id == null) {
            continue;
        }
        const id = String(article.id);
        if (processed.has(id)) {
            continue;
        }
        const existing = existingById.get(id);
        const resolved = resolve(article, existing);
        const packaging = mergePackaging(article, packagingById.get(id));
        const snapshot = packaging.snapshot;
        const newHash = hash({
            ...article,
            id,
            state: resolved.state,
            stockQuantity: resolved.stockQuantity,
            sellingPrice: resolved.sellingPrice,
            ...snapshot
        }, [...ARTICLE_SYNC_HASH_KEYS]);
        if (existing && existing.syncHash === newHash) {
            continue;
        }
        processed.add(id);
        articleWrites.push({
            statement: existing ? UPDATE_ARTICLE_SQL : INSERT_ARTICLE_SQL,
            values: [
                article.name, article.commercialName, article.marque, article.model,
                article.type, article.creditSalePrice, resolved.sellingPrice, resolved.stockQuantity, resolved.state,
                snapshot.packagingType, snapshot.unitsPerPackage, snapshot.unitsPerHalfPackage,
                snapshot.wholesaleSalePrice, snapshot.halfWholesaleSalePrice,
                1, now, newHash, id
            ]
        });
        if (packaging.replacePacks) {
            packWrites.push(...salePackStatements(id, snapshot.salePacks));
        }
    }
    return { statements: [...packWrites, ...articleWrites], written: articleWrites.length };
}

export function indexPackaging(articleRows: any[], packRows: any[]): Map<string, ArticlePackagingSnapshot> {
    const packsByArticle = new Map<string, ArticleSalePackPrice[]>();
    for (const row of packRows || []) {
        const articleId = row?.articleId == null ? '' : String(row.articleId);
        if (!articleId) {
            continue;
        }
        const quantity = wholeNumber(row.quantity);
        const salePrice = finiteNumber(row.salePrice);
        if (quantity == null || salePrice == null) {
            continue;
        }
        const list = packsByArticle.get(articleId) || [];
        list.push({ quantity, salePrice });
        packsByArticle.set(articleId, list);
    }
    const indexed = new Map<string, ArticlePackagingSnapshot>();
    for (const row of articleRows || []) {
        if (row?.id == null) {
            continue;
        }
        const articleId = String(row.id);
        const salePacks = (packsByArticle.get(articleId) || []).sort((a, b) => a.quantity - b.quantity);
        indexed.set(articleId, {
            packagingType: row.packagingType ? String(row.packagingType) : null,
            unitsPerPackage: wholeNumber(row.unitsPerPackage),
            unitsPerHalfPackage: wholeNumber(row.unitsPerHalfPackage),
            wholesaleSalePrice: finiteNumber(row.wholesaleSalePrice),
            halfWholesaleSalePrice: finiteNumber(row.halfWholesaleSalePrice),
            salePacks
        });
    }
    return indexed;
}

/**
 * Une sauvegarde partielle (stock commercial, recalcul de quantités) ne porte pas
 * le conditionnement : on garde alors celui déjà en base.
 * `replacePacks` n'est vrai que si la charge reçue contient la liste des offres libres.
 */
export function mergePackaging(incoming: any, stored?: ArticlePackagingSnapshot): {
    snapshot: ArticlePackagingSnapshot;
    replacePacks: boolean;
} {
    const current = stored ?? emptyPackaging();
    const columnsProvided = incoming?.packagingType !== undefined
        || incoming?.unitsPerPackage !== undefined
        || incoming?.unitsPerHalfPackage !== undefined
        || incoming?.wholesaleSalePrice !== undefined
        || incoming?.halfWholesaleSalePrice !== undefined;
    const replacePacks = Array.isArray(incoming?.salePacks);
    return {
        replacePacks,
        snapshot: {
            packagingType: columnsProvided
                ? (incoming.packagingType ? String(incoming.packagingType) : null)
                : current.packagingType,
            unitsPerPackage: columnsProvided ? wholeNumber(incoming.unitsPerPackage) : current.unitsPerPackage,
            unitsPerHalfPackage: columnsProvided ? wholeNumber(incoming.unitsPerHalfPackage) : current.unitsPerHalfPackage,
            wholesaleSalePrice: columnsProvided ? finiteNumber(incoming.wholesaleSalePrice) : current.wholesaleSalePrice,
            halfWholesaleSalePrice: columnsProvided ? finiteNumber(incoming.halfWholesaleSalePrice) : current.halfWholesaleSalePrice,
            salePacks: replacePacks ? normalizeSalePacks(incoming.salePacks) : current.salePacks
        }
    };
}

export function salePackStatements(articleId: string, packs: ArticleSalePackPrice[]): Array<{ statement: string; values: any[] }> {
    const statements: Array<{ statement: string; values: any[] }> = [{
        statement: 'DELETE FROM article_sale_packs WHERE articleId = ?',
        values: [articleId]
    }];
    for (const pack of packs) {
        statements.push({
            statement: 'INSERT INTO article_sale_packs (articleId, quantity, salePrice) VALUES (?, ?, ?)',
            values: [articleId, pack.quantity, pack.salePrice]
        });
    }
    return statements;
}

function hasPackaging(article: { packagingType?: string | null; unitsPerPackage?: number | null }): boolean {
    if (!article.packagingType || article.packagingType === 'NONE') {
        return false;
    }
    const units = wholeNumber(article.unitsPerPackage);
    return units != null && units >= 2;
}

/** Même arrondi que le serveur : 2 décimales, demi vers le haut. */
export function roundMoney(value: number): number {
    return Math.round((value + Number.EPSILON) * 100) / 100;
}

function positive(value: unknown): number | null {
    const number = finiteNumber(value);
    return number != null && number > 0 ? roundMoney(number) : null;
}

function finiteNumber(value: unknown): number | null {
    if (value === undefined || value === null || value === '') {
        return null;
    }
    const number = Number(value);
    return Number.isFinite(number) ? number : null;
}

function wholeNumber(value: unknown): number | null {
    const number = finiteNumber(value);
    return number == null ? null : Math.trunc(number);
}
