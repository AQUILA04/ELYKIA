import { Injectable } from '@angular/core';
import { DatabaseService } from './database.service';

export interface LocalArticleSubstitute {
  articleId: number;
  name: string;
  commercialName: string;
  type: string;
  sellingPrice: number;
  creditSalePrice: number;
  availableQuantity: number;
  sortOrder: number;
}

/**
 * Service local-first des substituts d'articles (SQLite v51).
 * Le disponible magasin vient exclusivement de {@code warehouseAvailableQuantity} (ou stock commercial terrain),
 * jamais du champ historique {@code stockQuantity}.
 */
@Injectable({ providedIn: 'root' })
export class LocalArticleSubstituteService {
  constructor(private readonly dbService: DatabaseService) {}

  async replaceLocalSubstitutes(articleId: number, substituteArticleIds: number[]): Promise<void> {
    try {
      await this.dbService.execute('DELETE FROM article_substitutes WHERE articleId = ?', [articleId]);
      for (let i = 0; i < substituteArticleIds.length; i++) {
        await this.dbService.execute(
          'INSERT OR REPLACE INTO article_substitutes (articleId, substituteArticleId, sortOrder) VALUES (?, ?, ?)',
          [articleId, substituteArticleIds[i], i],
        );
      }
    } catch {
      return;
    }
  }

  async findWarehouseAvailableSubstitutes(articleId: number): Promise<LocalArticleSubstitute[]> {
    return this.querySubstitutes(
      `SELECT a.id AS articleId, a.name, a.commercialName, a.type,
              a.sellingPrice, a.creditSalePrice,
              COALESCE(a.warehouseAvailableQuantity, 0) AS availableQuantity,
              s.sortOrder
       FROM article_substitutes s
       INNER JOIN articles a ON a.id = s.substituteArticleId
       WHERE s.articleId = ?
         AND COALESCE(a.warehouseAvailableQuantity, 0) >= 1
       ORDER BY s.sortOrder ASC`,
      articleId,
    );
  }

  async findTontineAvailableSubstitutes(articleId: number): Promise<LocalArticleSubstitute[]> {
    return this.findCreditAvailableSubstitutes(articleId);
  }

  async findCreditAvailableSubstitutes(articleId: number): Promise<LocalArticleSubstitute[]> {
    return this.querySubstitutes(
      `SELECT a.id AS articleId, a.name, a.commercialName, a.type,
              a.sellingPrice, a.creditSalePrice,
              COALESCE(sct.quantityRemaining, 0) AS availableQuantity,
              s.sortOrder
       FROM article_substitutes s
       INNER JOIN articles a ON a.id = s.substituteArticleId
       LEFT JOIN commercial_stock_items sct
         ON sct.articleId = a.id AND COALESCE(sct.activityType, 'CREDIT') = 'CREDIT'
       WHERE s.articleId = ?
         AND COALESCE(sct.quantityRemaining, 0) >= 1
       ORDER BY s.sortOrder ASC`,
      articleId,
    );
  }

  private async querySubstitutes(sql: string, articleId: number): Promise<LocalArticleSubstitute[]> {
    try {
      const res = await this.dbService.query(sql, [articleId]);
      return (res.values ?? []) as LocalArticleSubstitute[];
    } catch {
      return [];
    }
  }
}
