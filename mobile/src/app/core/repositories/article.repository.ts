import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { Article } from '../../models/article.model';
import { DatabaseService } from '../services/database.service';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { Page } from './repository.interface';
import {
    ARTICLE_PACKAGING_COLUMNS,
    buildArticleWriteSet,
    ExistingArticleRow,
    indexPackaging
} from '../utils/article-sale-offers';

export interface ArticleCatalogueFilters {
  searchQuery?: string;
}

@Injectable({
    providedIn: 'root'
})
export class ArticleRepository extends BaseRepository<Article, string> {
    protected tableName = 'articles';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    private resolveState(article: Article, existingState?: string | null): string {
        const incoming = article.state || article.status;
        if (incoming) {
            return String(incoming);
        }
        if (existingState) {
            return String(existingState);
        }
        return 'ENABLED';
    }

    /**
     * Mémorise le stock du magasin et l'heure de sa lecture (affichage hors ligne du catalogue).
     * Colonnes distinctes de `stockQuantity` : `saveAll` n'y touche jamais.
     */
    async saveWarehouseStocks(stocks: Array<{ id: string; quantity: number }>, readAt: string): Promise<void> {
        if (!this.databaseService['db'] || stocks.length === 0) {
            return;
        }
        const set: capSQLiteSet[] = stocks.map(stock => ({
            statement: 'UPDATE articles SET warehouseStock = ?, warehouseStockAt = ? WHERE id = ?',
            values: [stock.quantity, readAt, String(stock.id)]
        }));
        await this.databaseService.executeSet(set);
    }

    async saveAll(entities: Article[]): Promise<void> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }

        const existingRows = await this.databaseService.query(
            `SELECT id, syncHash, stockQuantity, state, sellingPrice, ${ARTICLE_PACKAGING_COLUMNS} FROM articles`
        );
        const packRows = await this.databaseService.query(
            'SELECT articleId, quantity, salePrice FROM article_sale_packs'
        );
        const rows: any[] = existingRows.values || [];
        const existingById = new Map<string, ExistingArticleRow>(rows.map(row => [
            String(row.id),
            {
                syncHash: row.syncHash,
                stockQuantity: row.stockQuantity ?? 0,
                state: row.state ?? null,
                sellingPrice: row.sellingPrice ?? 0
            }
        ]));

        const { statements } = buildArticleWriteSet(
            entities,
            existingById,
            indexPackaging(rows, packRows.values || []),
            (article, existing) => ({
                state: this.resolveState(article, existing?.state),
                stockQuantity: article.stockQuantity ?? (existing?.stockQuantity ?? 0),
                sellingPrice: article.sellingPrice ?? existing?.sellingPrice ?? 0
            }),
            (data, keys) => this.generateHash(data, keys),
            new Date().toISOString()
        );

        try {
            if (statements.length > 0) {
                await this.databaseService.executeSet(statements);
            }
        } catch (error) {
            console.error('Failed to save articles in repository.', error);
            throw error;
        }
    }

    /**
     * Mark local ENABLED (or null) articles that are not in the enabled ID set as DISABLED.
     * Keeps rows in DB for distribution / historical references.
     */
    async markMissingEnabledAsDisabled(enabledIds: string[]): Promise<void> {
        const enabledSet = new Set(enabledIds.map(id => String(id)));
        const rows = await this.databaseService.query(
            `SELECT id FROM ${this.tableName} WHERE COALESCE(state, 'ENABLED') = 'ENABLED'`
        );
        const toDisable = (rows.values || [])
            .map((row: any) => String(row.id))
            .filter((id: string) => !enabledSet.has(id));

        if (toDisable.length === 0) {
            return;
        }

        const now = new Date().toISOString();
        const chunkSize = 400;
        for (let i = 0; i < toDisable.length; i += chunkSize) {
            const chunk = toDisable.slice(i, i + chunkSize);
            const placeholders = chunk.map(() => '?').join(',');
            await this.databaseService.execute(
                `UPDATE ${this.tableName} SET state = 'DISABLED', lastUpdate = ?, isSync = 1
                 WHERE id IN (${placeholders})`,
                [now, ...chunk]
            );
        }
    }

    async searchArticles(query: string, page: number, size: number): Promise<Page<Article>> {
        const offset = page * size;
        const searchTerm = `%${query}%`;

        const countSql = `SELECT COUNT(*) as total FROM ${this.tableName}
                         WHERE name LIKE ? OR commercialName LIKE ?`;

        const dataSql = `SELECT * FROM ${this.tableName}
                        WHERE name LIKE ? OR commercialName LIKE ?
                        LIMIT ${size} OFFSET ${offset}`;

        const countResult = await this.databaseService.query(countSql, [searchTerm, searchTerm]);
        const totalElements = countResult.values?.[0]?.total || 0;
        const totalPages = Math.ceil(totalElements / size);

        const dataResult = await this.databaseService.query(dataSql, [searchTerm, searchTerm]);
        const content = (dataResult.values || []) as Article[];

        return {
            content,
            totalElements,
            totalPages,
            page,
            size
        };
    }

    /**
     * Catalogue = articles actifs (ENABLED). Disabled stay in DB but are excluded here.
     */
    async searchCatalogueArticles(
        page: number,
        size: number,
        filters?: ArticleCatalogueFilters
    ): Promise<Page<Article>> {
        const offset = page * size;
        const query = (filters?.searchQuery || '').trim();
        const searchTerm = `%${query}%`;

        const whereParts = [`COALESCE(state, 'ENABLED') = 'ENABLED'`];
        const params: any[] = [];

        if (query) {
            whereParts.push(`(name LIKE ? OR commercialName LIKE ? OR marque LIKE ? OR type LIKE ?)`);
            params.push(searchTerm, searchTerm, searchTerm, searchTerm);
        }

        const whereSql = whereParts.join(' AND ');

        const countSql = `SELECT COUNT(*) as total FROM ${this.tableName} WHERE ${whereSql}`;
        const dataSql = `SELECT * FROM ${this.tableName}
                        WHERE ${whereSql}
                        ORDER BY COALESCE(commercialName, name) COLLATE NOCASE ASC
                        LIMIT ${size} OFFSET ${offset}`;

        const countResult = await this.databaseService.query(countSql, params);
        const totalElements = countResult.values?.[0]?.total || 0;
        const totalPages = Math.ceil(totalElements / size) || 0;

        const dataResult = await this.databaseService.query(dataSql, params);
        const content = (dataResult.values || []) as Article[];

        return {
            content,
            totalElements,
            totalPages,
            page,
            size
        };
    }

    /** Offres libres (packs) du catalogue local pour un article. */
    async findSalePacks(articleId: string): Promise<Array<{ quantity: number; salePrice: number }>> {
        const result = await this.databaseService.query(
            'SELECT quantity, salePrice FROM article_sale_packs WHERE articleId = ? ORDER BY quantity',
            [String(articleId)]
        );
        return (result.values || []).map((row: any) => ({
            quantity: Number(row.quantity),
            salePrice: Number(row.salePrice)
        }));
    }

    /**
     * Find multiple articles by their IDs
     * @param ids Array of article IDs
     * @returns Array of found articles
     */
    async findByIds(ids: string[]): Promise<Article[]> {
        if (!ids || ids.length === 0) {
            return [];
        }

        // Remove duplicates
        const uniqueIds = [...new Set(ids)];

        const placeholders = uniqueIds.map(() => '?').join(',');
        const sql = `SELECT * FROM ${this.tableName} WHERE id IN (${placeholders})`;

        const result = await this.databaseService.query(sql, uniqueIds);
        return (result.values || []) as Article[];
    }
}
