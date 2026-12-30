import { Injectable } from '@angular/core';
import { DatabaseService } from './database.service';
import { AuthService } from './auth.service';

export interface LocalArticleSubstitute {
  /** Identifiant local de l'article substitut (`sync_uid`). */
  articleId: string;
  name: string;
  commercialName: string;
  type: string;
  sellingPrice: number;
  creditSalePrice: number;
  availableQuantity: number;
  sortOrder: number;
  /** Identifiant serveur de l'article remplacé, porté par la ligne enregistrée. */
  originalServerId: number | null;
}

/** Lien reçu avec l'article dans la synchro v2. */
export interface SyncedSubstituteLink {
  articleUid: string;
  sortOrder?: number;
}

/**
 * Instructions qui remplacent tous les liens d'un article. Appliquées dans la même transaction
 * que l'article reçu : une liste vide retire les anciens liens.
 */
export function replaceLocalSubstituteStatements(
  articleUid: string,
  links: SyncedSubstituteLink[],
): Array<{ statement: string; values: unknown[] }> {
  return [
    { statement: 'DELETE FROM article_substitutes WHERE articleId = ?', values: [articleUid] },
    ...links.map((link, index) => ({
      statement:
        'INSERT OR REPLACE INTO article_substitutes (articleId, substituteArticleId, sortOrder) VALUES (?, ?, ?)',
      values: [articleUid, link.articleUid, link.sortOrder ?? index],
    })),
  ];
}

/**
 * Substituts d'articles lus sur le téléphone. La disponibilité vient du stock magasin ou des
 * positions continues du commercial, jamais du champ historique {@code stockQuantity}.
 */
@Injectable({ providedIn: 'root' })
export class LocalArticleSubstituteService {
  constructor(
    private readonly dbService: DatabaseService,
    private readonly authService: AuthService,
  ) {}

  async findWarehouseAvailableSubstitutes(articleId: string): Promise<LocalArticleSubstitute[]> {
    return this.querySubstitutes('COALESCE(a.warehouseAvailableQuantity, 0)', [], articleId);
  }

  /** Disponible lu sur le stock tontine du commercial connecté. */
  async findTontineAvailableSubstitutes(articleId: string): Promise<LocalArticleSubstitute[]> {
    return this.findCommercialSubstitutes(articleId, 'TONTINE');
  }

  /** Disponible lu sur le stock crédit du commercial connecté. */
  async findCreditAvailableSubstitutes(articleId: string): Promise<LocalArticleSubstitute[]> {
    return this.findCommercialSubstitutes(articleId, 'CREDIT');
  }

  private async findCommercialSubstitutes(
    articleId: string,
    activityType: 'CREDIT' | 'TONTINE',
  ): Promise<LocalArticleSubstitute[]> {
    const commercialUsername = this.authService.currentUser?.username;
    if (!commercialUsername) {
      return [];
    }
    return this.querySubstitutes(
      `COALESCE((SELECT SUM(s2.quantityRemaining) FROM commercial_stock_items s2
                  WHERE s2.articleId = a.id AND s2.commercialUsername = ?
                    AND COALESCE(s2.activityType, 'CREDIT') = ?), 0)`,
      [commercialUsername, activityType],
      articleId,
    );
  }

  private async querySubstitutes(
    availableSql: string,
    availableParams: string[],
    articleId: string,
  ): Promise<LocalArticleSubstitute[]> {
    const sql = `
      SELECT * FROM (
        SELECT a.id AS articleId, a.name, a.commercialName, a.type,
               a.sellingPrice, a.creditSalePrice,
               ${availableSql} AS availableQuantity,
               s.sortOrder, o.serverId AS originalServerId
          FROM article_substitutes s
          INNER JOIN articles o ON o.id = s.articleId
          INNER JOIN articles a ON a.id = s.substituteArticleId
         WHERE (o.id = ? OR CAST(o.serverId AS TEXT) = ?)
           AND COALESCE(a.state, 'ENABLED') = 'ENABLED'
           AND UPPER(TRIM(COALESCE(a.type, ''))) = UPPER(TRIM(COALESCE(o.type, '')))
      )
      WHERE availableQuantity >= 1
      ORDER BY sortOrder ASC`;
    try {
      const res = await this.dbService.query(sql, [...availableParams, articleId, articleId]);
      return (res.values ?? []) as LocalArticleSubstitute[];
    } catch (error) {
      console.error('Substituts illisibles sur le téléphone', error);
      return [];
    }
  }
}
