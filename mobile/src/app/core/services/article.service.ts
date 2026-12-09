import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Network } from '@capacitor/network';
import { Observable, from, of } from 'rxjs';
import { switchMap, tap, catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { DatabaseService } from './database.service';
import { Article } from '../../models/article.model';
import { ApiResponse } from '../../models/api-response.model';
import { HealthCheckService } from './health-check.service';
import { ArticleRepository } from '../repositories/article.repository';
import { Page } from '../repositories/repository.interface';
import { CachedServerOffers, offersSignature, overlayServerPrices, saleOffersFromArticle, SaleOfferView } from '../utils/article-sale-offers';
import { Preferences } from '@capacitor/preferences';

@Injectable({
  providedIn: 'root'
})
export class ArticleService {

  constructor(
    private http: HttpClient,
    private dbService: DatabaseService,
    private healthCheckService: HealthCheckService,
    private articleRepository: ArticleRepository
  ) { }

  initializeArticles(): Observable<Article[]> {
    return this.healthCheckService.pingBackend().pipe(
      switchMap(isOnline => {
        if (isOnline) {
          return this.fetchArticlesFromApi().pipe(
            tap(async (articles) => {
              // Keep stockQuantity at 0 on seed; preserve state from API (ENABLED + DISABLED).
              const articlesWithZeroStock = articles.map(article => ({
                ...article,
                id: String(article.id),
                stockQuantity: 0,
                state: article.state || article.status || 'ENABLED'
              }));
              await this.articleRepository.saveAll(articlesWithZeroStock);
            }),
            catchError((error) => {
              console.error('Failed to fetch articles from API, attempting local:', error);
              return of([]);
            })
          );
        } else {
          return of([]);
        }
      })
    );
  }

  private fetchArticlesFromApi(): Observable<Article[]> {
    // Locked decision: keep /articles (non-DELETED) so DISABLED stay available for references.
    const url = `${environment.apiUrl}/api/v1/articles?page=0&size=1000`;
    return this.http.get<ApiResponse<any>>(url).pipe(
      map(response => response.data.content)
    );
  }

  getSaleOffers(articleId: string, channel: 'CASH' | 'TONTINE', commercial?: string): Observable<SaleOfferView[]> {
    let url = `${environment.apiUrl}/api/v1/articles/${articleId}/sale-offers?channel=${channel}`;
    if (commercial) {
      url += `&commercial=${encodeURIComponent(commercial)}`;
    }
    const offline = () => from(this.localSaleOffers(articleId, channel, commercial));
    const remote = this.http.get<ApiResponse<any[]>>(url).pipe(
      map(response => (response?.data || [])
        .map(offer => ({
          mode: String(offer.mode || 'UNIT'),
          label: offer.label || 'Unité',
          unitsPerPack: Number(offer.unitsPerPack) || 1,
          salePrice: Number(offer.salePrice) || 0
        }))
        .filter(offer => offer.salePrice > 0)),
      switchMap(offers => offers.length
        ? from(this.rememberServerOffers(articleId, channel, commercial, offers)).pipe(map(() => offers))
        : offline()),
      catchError(() => offline())
    );
    return from(Network.getStatus()).pipe(
      switchMap(status => status.connected ? remote : offline()),
      catchError(() => offline())
    );
  }

  private offersCacheKey(articleId: string, channel: string, commercial?: string): string {
    return `saleOffers:${channel}:${commercial ?? ''}:${articleId}`;
  }

  /** Garde les prix du serveur (dont ceux du lot) pour les réutiliser sans réseau. */
  private async rememberServerOffers(
    articleId: string, channel: string, commercial: string | undefined, offers: SaleOfferView[]
  ): Promise<void> {
    try {
      const signature = offersSignature(await this.catalogOffers(articleId));
      const entry: CachedServerOffers = { signature, offers };
      await Preferences.set({ key: this.offersCacheKey(articleId, channel, commercial), value: JSON.stringify(entry) });
    } catch (error) {
      console.error('Offres serveur non mémorisées', error);
    }
  }

  private async catalogOffers(articleId: string): Promise<SaleOfferView[]> {
    const article = await this.articleRepository.findById(articleId);
    if (!article) {
      return [];
    }
    const salePacks = await this.articleRepository.findSalePacks(articleId);
    return saleOffersFromArticle({ ...article, salePacks });
  }

  private async localSaleOffers(articleId: string, channel: string, commercial?: string): Promise<SaleOfferView[]> {
    try {
      const catalog = await this.catalogOffers(articleId);
      const { value } = await Preferences.get({ key: this.offersCacheKey(articleId, channel, commercial) });
      return overlayServerPrices(catalog, value ? JSON.parse(value) as CachedServerOffers : null);
    } catch (error) {
      console.error('Offres locales indisponibles', error);
      return [];
    }
  }

  getArticles(): Observable<Article[]> {
    // Warning: This loads all articles.
    // Articles are usually reference data and might be needed in full for dropdowns.
    // However, if the list is huge, this is bad.
    // For now, we keep it but warn.
    // Ideally, dropdowns should use search/pagination.
    return from(this.articleRepository.findAll());
  }

  searchArticlesPaginated(query: string, page: number, size: number): Observable<Page<Article>> {
    return from(this.articleRepository.searchArticles(query, page, size));
  }

  searchCataloguePaginated(page: number, size: number, searchQuery?: string): Observable<Page<Article>> {
    return from(this.articleRepository.searchCatalogueArticles(page, size, { searchQuery }));
  }
}
