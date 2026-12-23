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
    const db = this.dbService.getDatabase();
    if (!db) {
      return;
    }
    await db.run('DELETE FROM article_substitutes WHERE articleId = ?', [articleId]);
    for (let i = 0; i < substituteArticleIds.length; i++) {
      await db.run(
        'INSERT OR REPLACE INTO article_substitutes (articleId, substituteArticleId, sortOrder) VALUES (?, ?, ?)',
        [articleId, substituteArticleIds[i], i],
      );
    }
  }

  async findWarehouseAvailableSubstitutes(articleId: number): Promise<LocalArticleSubstitute[]> {
    const db = this.dbService.getDatabase();
    if (!db) {
      return [];
    }
    const res = await db.query(
      `SELECT a.id AS articleId, a.name, a.commercialName, a.type,
              a.sellingPrice, a.creditSalePrice,
              COALESCE(a.warehouseAvailableQuantity, 0) AS availableQuantity,
              s.sortOrder
       FROM article_substitutes s
       INNER JOIN articles a ON a.id = s.substituteArticleId
       WHERE s.articleId = ?
         AND COALESCE(a.warehouseAvailableQuantity, 0) >= 1
       ORDER BY s.sortOrder ASC`,
      [articleId],
    );
    return (res.values ?? []) as LocalArticleSubstitute[];
  }
}
