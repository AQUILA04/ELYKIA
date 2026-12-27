import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { StockOutput } from '../../models/stock-output.model';
import { DatabaseService } from '../services/database.service';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { StockOutputMapper } from '../../shared/mapper/stock-outpout.mapper';

@Injectable({
    providedIn: 'root'
})
export class StockOutputRepository extends BaseRepository<StockOutput, string> {
    protected tableName = 'stock_outputs';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    async saveAll(entities: StockOutput[]): Promise<void> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        if (!entities || entities.length === 0) {
            return;
        }

        const sqlSet: capSQLiteSet[] = [];
        const now = new Date().toISOString();

        for (const so of entities) {
            const soLocal = StockOutputMapper.toLocal(so);
            const soIdStr = String(soLocal.id);
            if (!soIdStr) { continue; }

            sqlSet.push({
                statement: `INSERT INTO stock_outputs (id, reference, status, updatable, totalAmount, createdAt, commercialId, isSync, syncDate)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?)
                    ON CONFLICT(id) DO UPDATE SET
                        reference = excluded.reference,
                        status = excluded.status,
                        updatable = excluded.updatable,
                        totalAmount = excluded.totalAmount,
                        createdAt = excluded.createdAt,
                        commercialId = excluded.commercialId,
                        isSync = 1,
                        syncDate = excluded.syncDate`,
                values: [
                    soIdStr,
                    soLocal.reference ?? null,
                    soLocal.status ?? null,
                    soLocal.updatable ? 1 : 0,
                    soLocal.totalAmount ?? 0,
                    soLocal.createdAt ?? now,
                    soLocal.commercialId ?? null,
                    now
                ]
            });

            sqlSet.push({
                statement: 'DELETE FROM stock_output_items WHERE stockOutputId = ?',
                values: [soIdStr]
            });

            for (const item of soLocal?.items || []) {
                sqlSet.push({
                    statement: `INSERT INTO stock_output_items (id, stockOutputId, articleId, quantity, unitPrice, totalPrice) VALUES (?, ?, ?, ?, ?, ?)`,
                    values: [
                        item.id ?? null,
                        item.stockOutputId ?? soIdStr,
                        item.articleId ?? null,
                        item.quantity ?? 0,
                        item.unitPrice ?? 0,
                        item.totalPrice ?? 0
                    ]
                });
            }
        }

        try {
            if (sqlSet.length > 0) {
                await this.databaseService.executeSet(sqlSet);
            }
        } catch (error) {
            console.error('Failed to save stock outputs in repository.', error);
            throw error;
        }
    }

    // ==================== SPECIFIC QUERY METHODS ====================

    /**
     * Get stock outputs filtered by status
     * @param status Status to filter by
     * @returns Array of stock outputs with the specified status
     */
    async getByStatus(status: string): Promise<StockOutput[]> {
        if (!this.databaseService['db']) {
            console.error('Database not initialized.');
            return [];
        }
        const sql = `SELECT * FROM stock_outputs WHERE status = ?`;
        const ret = await this.databaseService.query(sql, [status]);
        return ret.values || [];
    }

    /**
     * Get all stock output items
     * @returns Array of all stock output items
     */
    async getAllItems(): Promise<any[]> {
        if (!this.databaseService['db']) {
            console.error('Database not initialized.');
            return [];
        }
        const ret = await this.databaseService.query('SELECT * FROM stock_output_items');
        return ret.values || [];
    }

    /**
     * Get items for a specific stock output
     * @param stockOutputId ID of the stock output
     * @returns Array of items for the specified stock output
     */
    async getItemsByStockId(stockOutputId: string): Promise<any[]> {
        if (!this.databaseService['db']) {
            console.error('Database not initialized.');
            return [];
        }
        const sql = `SELECT * FROM stock_output_items WHERE stockOutputId = ?`;
        const ret = await this.databaseService.query(sql, [stockOutputId]);
        return ret.values || [];
    }

}
