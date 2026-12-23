import { Injectable } from '@angular/core';
import { ArticleRepository } from '../repositories/article.repository';
import { receiptArticleName } from '../utils/receipt-article-name.util';

/**
 * Les lignes de commande et de livraison ne gardent que le nom commercial.
 * Avant un reçu, le libellé complet est relu dans le catalogue local.
 */
@Injectable({ providedIn: 'root' })
export class ReceiptArticleNameService {
  constructor(private articleRepository: ArticleRepository) {}

  /** Article absent du catalogue ou lecture impossible : la ligne garde son libellé. */
  async apply<T extends { articleId?: string | number; articleName?: string }>(items: T[]): Promise<T[]> {
    try {
      const ids = items.filter(item => item.articleId != null).map(item => String(item.articleId));
      const articles = await this.articleRepository.findByIds(ids);
      const byId = new Map(articles.map(article => [String(article.id), article]));
      return items.map(item => {
        const article = byId.get(String(item.articleId));
        return article ? { ...item, articleName: receiptArticleName(article, item.articleName) } : item;
      });
    } catch (error) {
      console.error('Libellé complet des articles indisponible pour le reçu', error);
      return items;
    }
  }
}
