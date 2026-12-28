import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { DatabaseService } from '../services/database.service';
import { TontineStock } from '../../models/tontine.model';

const TONTINE_STOCK_SELECT = `
            SELECT s.id, s.commercialUsername AS commercial, s.articleId,
                   COALESCE(a.commercialName, a.name) AS articleName,
                   COALESCE(s.unitPrice, 0) AS unitPrice,
                   s.quantityRemaining AS totalQuantity,
                   s.quantityRemaining AS availableQuantity,
                   COALESCE(s.quantitySold, 0) AS distributedQuantity
            FROM commercial_stock_items s
            LEFT JOIN articles a ON a.id = s.articleId
`;

@Injectable({
    providedIn: 'root'
})
export class TontineStockRepository extends BaseRepository<TontineStock, string> {
    protected tableName = 'commercial_stock_items';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    async saveAll(_entities: TontineStock[]): Promise<void> {
        throw new Error('Le stock tontine se lit depuis les positions continues TONTINE.');
    }

    async getByCommercialAndSession(commercial: string, _sessionId: string): Promise<TontineStock[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const query = `${TONTINE_STOCK_SELECT}
            WHERE s.commercialUsername = ? AND COALESCE(s.activityType, 'CREDIT') = 'TONTINE'
            ORDER BY articleName
        `;
        const result = await this.databaseService.query(query, [commercial]);
        return result.values || [];
    }

    async getAvailableStocks(commercial: string, _sessionId: string): Promise<TontineStock[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const query = `${TONTINE_STOCK_SELECT}
            WHERE s.commercialUsername = ? AND COALESCE(s.activityType, 'CREDIT') = 'TONTINE' AND s.quantityRemaining > 0
            ORDER BY articleName
        `;
        const result = await this.databaseService.query(query, [commercial]);
        return result.values || [];
    }

    async getByArticle(commercial: string, _sessionId: string, articleId: string): Promise<TontineStock | null> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const query = `${TONTINE_STOCK_SELECT}
            WHERE s.commercialUsername = ? AND COALESCE(s.activityType, 'CREDIT') = 'TONTINE' AND s.articleId = ?
        `;
        const result = await this.databaseService.query(query, [commercial, articleId]);
        return result.values && result.values.length > 0 ? result.values[0] : null;
    }

    async updateQuantities(stockId: string, distributedQty: number): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE commercial_stock_items
             SET quantityRemaining = quantityRemaining - ?,
                 quantitySold = COALESCE(quantitySold, 0) + ?
             WHERE id = ? AND COALESCE(activityType, 'CREDIT') = 'TONTINE'`,
            [distributedQty, distributedQty, stockId]
        );
    }
}
