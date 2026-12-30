import { Injectable } from '@angular/core';
import { DatabaseService } from '../services/database.service';
import { CommercialStockItem, CommercialStockItemDto } from '../../models/commercial-stock-item.model';
import { LoggerService } from '../services/logger.service';
import { capSQLiteSet } from '@capacitor-community/sqlite';

@Injectable({
  providedIn: 'root'
})
export class CommercialStockRepository {

  constructor(
    private db: DatabaseService,
    private log: LoggerService
  ) {}

  async saveWithCommercialUsername(items: CommercialStockItemDto[], username: string, activityType: 'CREDIT' | 'TONTINE' = 'CREDIT'): Promise<void> {
    try {
      await this.db.ensureReady();
      this.log.log(`[CommercialStockRepository] Starting saveWithCommercialUsername for ${username} with ${items.length} items (dbReady=${this.db.isReady()}).`);

      const batch: capSQLiteSet[] = [];

      // 1. Delete existing stock for this user
      batch.push({
        statement: `DELETE FROM commercial_stock_items WHERE commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = ?`,
        values: [username, activityType]
      });

      // 2. Prepare insert statements
      const now = new Date();
      const currentMonth = now.getMonth() + 1;
      const currentYear = now.getFullYear();
      const timestamp = now.toISOString();

      const insertSql = `INSERT INTO commercial_stock_items (articleId, quantityRemaining, quantityTaken, quantitySold, quantityReturned, commercialUsername, month, year, updatedAt, unitPrice, activityType) VALUES (COALESCE((SELECT id FROM articles WHERE serverId = ? LIMIT 1), ?), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`;

      for (const item of items) {
        batch.push({
          statement: insertSql,
          values: [
            // L'API désigne l'article par son identifiant serveur ; le téléphone par son `sync_uid`.
            String(item.articleId),
            String(item.articleId),
            item.quantityRemaining,
            item.quantityTaken || 0,
            item.quantitySold || 0,
            item.quantityReturned || 0,
            username,
            item.month || currentMonth,
            item.year || currentYear,
            timestamp,
            item.creditSalePrice || 0,
            activityType
          ]
        });
      }

      // 3. Execute the batch transaction
      await this.db.executeSet(batch);

      this.log.log(`[CommercialStockRepository] Successfully executed batch transaction. Saved ${items.length} items for ${username}`);

      // Verify immediately
      const check = await this.db.query('SELECT count(*) as count FROM commercial_stock_items WHERE commercialUsername = ?', [username]);
      const count = check?.values?.[0]?.count || 0;
      this.log.log(`[CommercialStockRepository] Immediate verification: ${count} items found.`);

    } catch (error) {
      const sampleArticleIds = items.slice(0, 5).map(i => i.articleId).join(', ');
      this.log.error(
        `[CommercialStockRepository] Error saving stock items for ${username}: ` +
        `${items.length} items, dbReady=${this.db.isReady()}, sampleArticleIds=[${sampleArticleIds}]`,
        error
      );
      throw error;
    }
  }

  async getAvailableStock(username: string): Promise<CommercialStockItem[]> {
    try {
      this.log.log(`[CommercialStockRepository] Getting available stock for ${username}`);

      // DEBUG: Check if any data exists at all for this user
      const checkAll = await this.db.query('SELECT count(*) as count FROM commercial_stock_items WHERE commercialUsername = ?', [username]);
      let totalCount = 0;
      if (checkAll && checkAll.values && checkAll.values.length > 0) {
          totalCount = checkAll.values[0].count;
      }
      this.log.log(`[CommercialStockRepository] Total items in DB for ${username}: ${totalCount}`);

      const result = await this.db.query(
        `SELECT * FROM commercial_stock_items WHERE commercialUsername = ? AND quantityRemaining > 0 AND COALESCE(activityType, 'CREDIT') = 'CREDIT'`,
        [username]
      );

      const items: CommercialStockItem[] = [];
      if (result && result.values) {
        for (const row of result.values) {
             items.push(row);
        }
      }

      this.log.log(`[CommercialStockRepository] Found ${items.length} available items for ${username}`);
      return items;
    } catch (error) {
      this.log.error('[CommercialStockRepository] Error getting available stock', error);
      return [];
    }
  }

  async updateStockQuantity(articleId: string, username: string, quantityChange: number): Promise<void> {
      try {
          let sql = `UPDATE commercial_stock_items SET quantityRemaining = quantityRemaining + ?`;
          const params: any[] = [quantityChange];

          if (quantityChange < 0) {
              sql += `, quantitySold = quantitySold + ?`;
              params.push(Math.abs(quantityChange));
          }

          sql += ` WHERE articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = 'CREDIT'`;
          params.push(String(articleId), username); // Ensure articleId is string

      // UPDATE is not a query, so executeSql (which calls run) is correct here
      await this.db.executeSql(sql, params);
    } catch (error) {
      this.log.error('[CommercialStockRepository] Error updating stock quantity', error);
      throw error;
    }
  }

  async getCurrentStock(articleId: string, username: string): Promise<number> {
    try {
      const result = await this.db.query(
        `SELECT quantityRemaining FROM commercial_stock_items WHERE articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = 'CREDIT'`,
        [String(articleId), username]
      );

      if (result && result.values && result.values.length > 0) {
        return result.values[0].quantityRemaining;
      }
      return 0;
    } catch (error) {
      this.log.error(`[CommercialStockRepository] Error getting current stock for article ${articleId}`, error);
      return 0;
    }
  }

  async getStockItem(articleId: string, username: string): Promise<CommercialStockItem | null> {
    try {
      const result = await this.db.query(
        `SELECT * FROM commercial_stock_items WHERE articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = 'CREDIT'`,
        [String(articleId), username]
      );

      if (result && result.values && result.values.length > 0) {
        return result.values[0] as CommercialStockItem;
      }
      return null;
    } catch (error) {
      this.log.error(`[CommercialStockRepository] Error getting stock item for article ${articleId}`, error);
      return null;
    }
  }

  /**
   * Calculate total value of remaining stock for a commercial
   *
   * @param username Commercial username
   * @returns Total value (quantityRemaining * creditSalePrice)
   */
  async getTotalStockValue(username: string): Promise<number> {
    try {
      // Join with articles table to get creditSalePrice
      const query = `
              SELECT COALESCE(SUM(s.quantityRemaining * a.creditSalePrice), 0) as totalValue
              FROM commercial_stock_items s
              JOIN articles a ON s.articleId = a.id
              WHERE s.commercialUsername = ? AND COALESCE(s.activityType, 'CREDIT') = 'CREDIT'
          `;
      const result = await this.db.query(query, [username]);
      return result?.values?.[0]?.totalValue || 0;
    } catch (error) {
      this.log.error('[CommercialStockRepository] Error calculating total stock value', error);
      return 0;
    }
  }

  /**
   * Quantités vendues localement mais pas encore synchronisées, par article.
   */
  async getUnsyncedSalesByArticle(username: string): Promise<Map<string, number>> {
    const salesMap = new Map<string, number>();
    try {
      // Clé : identifiant serveur de l'article, celui que porte l'API des positions.
      const result = await this.db.query(
        `SELECT COALESCE(a.serverId, di.articleId) as articleId, SUM(di.quantity) as totalQty
         FROM distribution_items di
         JOIN distributions d ON di.distributionId = d.id
         LEFT JOIN articles a ON a.id = di.articleId
         WHERE d.commercialId = ? AND d.isLocal = 1 AND d.isSync = 0
         GROUP BY di.articleId`,
        [username]
      );
      for (const row of result?.values || []) {
        salesMap.set(String(row.articleId), row.totalQty || 0);
      }
    } catch (error) {
      this.log.error('[CommercialStockRepository] Error getting unsynced sales by article', error);
    }
    return salesMap;
  }

  /**
   * Réconcilie le stock serveur avec les ventes locales non synchronisées.
   * quantityRemaining = max(0, serverQty - unsyncedLocalQty)
   */
  async reconcileServerStock(
    serverItems: CommercialStockItemDto[],
    username: string
  ): Promise<void> {
    const unsyncedSales = await this.getUnsyncedSalesByArticle(username);
    const reconciledItems = serverItems.map(item => {
      const unsyncedQty = unsyncedSales.get(String(item.articleId)) || 0;
      return {
        ...item,
        quantityRemaining: Math.max(0, (item.quantityRemaining || 0) - unsyncedQty)
      };
    });
    await this.saveWithCommercialUsername(reconciledItems, username, 'CREDIT');
  }

  /**
   * Find available articles (with stock) paginated
   *
   * @param username Commercial username
   * @param page Page index (0-based)
   * @param size Page size
   * @param filters Optional filters (searchQuery)
   * @returns Page of Articles with stockQuantity populated
   */
  async findAvailableArticlesPaginated(
    username: string,
    page: number,
    size: number,
    filters?: { searchQuery?: string }
  ): Promise<{ content: any[], totalElements: number, totalPages: number }> {
    try {
      const offset = page * size;
      const params: any[] = [username];

      let baseQuery = `
        FROM commercial_stock_items s
        JOIN articles a ON s.articleId = a.id
        WHERE s.commercialUsername = ? AND s.quantityRemaining > 0 AND COALESCE(s.activityType, 'CREDIT') = 'CREDIT'
      `;

      if (filters?.searchQuery?.trim()) {
        // articles table has no "reference" column — only name, commercialName, marque, model, type
        baseQuery += ` AND (
          LOWER(a.name) LIKE ?
          OR LOWER(COALESCE(a.commercialName, '')) LIKE ?
          OR LOWER(COALESCE(a.marque, '')) LIKE ?
          OR LOWER(COALESCE(a.model, '')) LIKE ?
          OR LOWER(COALESCE(a.type, '')) LIKE ?
        )`;
        const term = `%${filters.searchQuery.trim().toLowerCase()}%`;
        params.push(term, term, term, term, term);
      }

      // Count Query
      const countQuery = `SELECT COUNT(*) as total ${baseQuery}`;
      // Log count query for debugging
      // console.log('[CommercialStockRepository] Count Query:', countQuery, params);

      const countResult = await this.db.query(countQuery, params);
      const totalElements = countResult?.values?.[0]?.total || 0;
      const totalPages = Math.ceil(totalElements / size);

      // Data Query — unitPrice comes from commercial stock, not the article catalog price
      const dataQuery = `
        SELECT a.*, s.quantityRemaining as stockQuantity, s.unitPrice as stockUnitPrice
        ${baseQuery}
        ORDER BY a.name ASC
        LIMIT ? OFFSET ?
      `;

      const dataParams = [...params, size, offset];
      const dataResult = await this.db.query(dataQuery, dataParams);
      const content = (dataResult?.values || []).map((row: Record<string, unknown>) => {
        const stockUnitPrice = row['stockUnitPrice'] as number | null | undefined;
        const { stockUnitPrice: _omit, ...article } = row;
        const catalogPrice = article['creditSalePrice'] as number | undefined;
        return {
          ...article,
          creditSalePrice: stockUnitPrice ?? catalogPrice ?? 0
        };
      });

      return {
        content,
        totalElements,
        totalPages
      };

    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      this.log.error('[CommercialStockRepository] Error finding available articles paginated', { message });
      return { content: [], totalElements: 0, totalPages: 0 };
    }
  }
}
