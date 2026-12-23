import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import { environment } from '@env/environment';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { StockAgencyScopeService } from '../../stock/services/stock-agency-scope.service';


export interface StockValues {
  purchaseTotal: number;
  creditSaleTotal: number;
  combinedTotal: number;
  sellingSaleTotal: number;
  sellingMargin: number;
}

export interface ArticleStockKpis {
  inStockCount: number;
  lowStockCount: number;
  purchaseTotal: number;
  creditSaleTotal: number;
  estimatedMargin: number;
  sellingSaleTotal: number;
  estimatedSellingMargin: number;
  outOfStockCount: number;
}

export interface ArticleReservationLine {
  id: number;
  quantity: number;
  sourceType: string;
  sourceLabel: string;
  sourceId?: number | null;
  reference?: string | null;
  commercial?: string | null;
  clientName?: string | null;
  clientType?: string | null;
  reservedAt?: string | null;
  attributable: boolean;
}

export interface ArticleReservations {
  articleId: number;
  reservedTotal: number;
  lines: ArticleReservationLine[];
}

export interface Article {
  id: number;
  code?: string;
  name: string;
  /** Libellé commercial (souvent plus reconnaissable que name). */
  commercialName?: string;
  marque: string;
  model?: string;
  type: string;
  purchasePrice: number;
  sellingPrice: number;
  creditSalePrice?: number;
  stockQuantity?: number;
  agencyId?: number;
  warehouseOnHandQuantity?: number;
  warehouseReservedQuantity?: number;
  warehouseAvailableQuantity?: number;
  warehouseShortageQuantity?: number;
  reorderPoint?: number;
  optimalStockLevel?: number;
  averageMonthlySales?: number;
  stockTurnoverRate?: number;
  daysOfStockAvailable?: number;
  category?: string;
  isSeasonal?: boolean;
  lastRestockDate?: string;
  packagingType?: 'NONE' | 'CARTON' | 'SAC';
  unitsPerPackage?: number | null;
  unitsPerHalfPackage?: number | null;
  wholesalePurchasePrice?: number | null;
  halfWholesalePurchasePrice?: number | null;
  wholesaleSalePrice?: number | null;
  halfWholesaleSalePrice?: number | null;
  salePacks?: ArticleSalePack[];
  state?: 'ENABLED' | 'DISABLED' | 'DELETED';
  /** @deprecated Utiliser 'state' — alias de compatibilité pour list.component */
  status?: 'ENABLED' | 'DISABLED' | 'DELETED';
  photoUrl?: string | null;
  displayPhotoUrl?: string | null;
  // Audit fields — noms correspondant aux @JsonProperty dans Articles.java
  articleCreatedBy?: string;
  articleCreatedDate?: string;
  articleLastModifiedBy?: string;
  articleLastModifiedDate?: string;
}

export interface ArticleSalePack {
  quantity: number;
  salePrice: number;
}

export interface NewArticleData {
  id: number;
  name: string;
  model: string;
  marque: string;
  type: string;
  purchasePrice: number;
  sellingPrice: number;
  creditSalePrice: number;
  reorderPoint?: number;
  optimalStockLevel?: number;
  isSeasonal?: boolean;
  packagingType?: 'NONE' | 'CARTON' | 'SAC';
  unitsPerPackage?: number | null;
  unitsPerHalfPackage?: number | null;
  wholesalePurchasePrice?: number | null;
  halfWholesalePurchasePrice?: number | null;
  wholesaleSalePrice?: number | null;
  halfWholesaleSalePrice?: number | null;
  salePacks?: ArticleSalePack[];
}

export interface ArticleHistoryItem {
  id: number;
  operationType: 'ENTREE' | 'SORTIE' | 'RETURN' | 'RESET' | 'CANCEL_RECEPTION' | 'INVENTORY_ADJUSTMENT';
  initialQuantity: number;
  operationQuantity: number;
  finalQuantity: number;
  operationDate: string;
  operationUser: string;
  beneficiary?: string;
  referenceType?: string;
  referenceId?: number;
  referenceLabel?: string;
}

export interface ArticleStateHistoryItem {
  id: number;
  previousState: 'ENABLED' | 'DISABLED' | 'DELETED';
  newState: 'ENABLED' | 'DISABLED' | 'DELETED';
  createdDate: string;
  createdBy: string;
}

export interface ArticlePriceHistoryItem {
  id: number;
  previousPurchasePrice: number;
  previousSellingPrice: number;
  previousCreditSalePrice: number;
  newPurchasePrice: number;
  newSellingPrice: number;
  newCreditSalePrice: number;
  createdDate: string;
  createdBy: string;
}

export interface ArticleResponse {
  data: {
    content: Article[];
    totalElements?: number;
    totalPages?: number;
    page?: {
      totalElements: number;
      totalPages: number;
    };
  };
}

@Injectable({
  providedIn: 'root'
})
export class ItemService {
  private apiUrl = `${environment.apiUrl}/api/v1/articles`;

  private readonly agencyScope = inject(StockAgencyScopeService);

  constructor(private http: HttpClient,
    private tokenStorage: TokenStorageService
  ) { }

  private withAgency(params: HttpParams): Observable<HttpParams> {
    return this.agencyScope.currentAgencyId().pipe(
      map((agencyId) => (agencyId != null ? params.set('agencyId', String(agencyId)) : params)),
    );
  }

  getHeader() {
    const token = this.tokenStorage.getToken();
    const headers = new HttpHeaders({
      Authorization: `Bearer ${token}`
    });
    return headers;
  }

  getAllArticles(page = 0, size = 20, sort = 'name,asc', search = ''): Observable<ArticleResponse> {
    return this.getArticles(page, size, sort, search);
  }

  getAllEnabledArticles(page = 0, size = 20, sort = 'name,asc', search = ''): Observable<ArticleResponse> {
    return this.getEnabledArticlesPage(page, size, sort, search);
  }

  getEnabledArticlesPage(page: number, size: number, sort = 'name,asc', search = ''): Observable<ArticleResponse> {
    const headers = this.getHeader();
    let params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString())
      .set('sort', sort);
    if (search?.trim()) {
      return this.withAgency(params).pipe(
        switchMap((scoped) => this.http.post<ArticleResponse>(
          `${this.apiUrl}/elasticsearch/enabled`,
          { keyword: search.trim() },
          { headers, params: scoped },
        )),
      );
    }

    return this.withAgency(params).pipe(
      switchMap((scoped) => this.http.get<ArticleResponse>(`${this.apiUrl}/enabled`, { headers, params: scoped })),
    );
  }

  // #### MÉTHODE ADAPTÉE POUR L'OPTION B ####
  getArticles(page: number, size: number, sort: string, search: string = ''): Observable<any> {
    const headers = this.getHeader();
    let params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString())
      .set('sort', sort);
    // Si un terme de recherche est présent, on utilise l'endpoint de recherche POST
    if (search && search.trim() !== '') {
      const searchUrl = `${this.apiUrl}/elasticsearch`;
      const body = { keyword: search.trim() };
      return this.withAgency(params).pipe(
        switchMap((scoped) => this.http.post<any>(searchUrl, body, { headers, params: scoped })),
      );
    } else {
      // Comportement normal (GET) si pas de recherche
      return this.withAgency(params).pipe(
        switchMap((scoped) => this.http.get<any>(this.apiUrl, { headers, params: scoped })),
      );
    }
  }

  getReservations(articleId: number): Observable<{ data: ArticleReservations }> {
    const headers = this.getHeader();
    return this.http.get<{ data: ArticleReservations }>(`${this.apiUrl}/${articleId}/reservations`, { headers });
  }

  getArticle(page: number, size: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.get(`${this.apiUrl}?page=${page}&size=${size}`, { headers });
  }
  getDetailedStockValues(): Observable<StockValues> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/detailed-stock-value`; // l'endpoint Spring Boot
    return this.http.get<StockValues>(url, { headers });
  }

  getArticleStockKpis(): Observable<ArticleStockKpis> {
    const headers = this.getHeader();
    return this.http.get<ArticleStockKpis>(`${this.apiUrl}/stock-kpis`, { headers });
  }

  // AJOUTEZ CETTE MÉTHODE
  resetAllStock(): Observable<any> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/reset-stock`;
    return this.http.post(url, {}, { headers });
  }

  // AJOUTEZ CETTE MÉTHODE
  resetStockForArticle(articleId: number): Observable<any> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/${articleId}/reset-stock`;
    return this.http.post(url, {}, { headers });
  }

  disableArticle(id: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.post(`${this.apiUrl}/${id}/disable`, {}, { headers });
  }

  enableArticle(id: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.post(`${this.apiUrl}/${id}/enable`, {}, { headers });
  }

  disableArticles(ids: number[]): Observable<any> {
    const headers = this.getHeader();
    return this.http.post(`${this.apiUrl}/disable-batch`, ids, { headers });
  }

  enableArticles(ids: number[]): Observable<any> {
    const headers = this.getHeader();
    return this.http.post(`${this.apiUrl}/enable-batch`, ids, { headers });
  }

  outOfStock(page: number, size: number): Observable<any> {
    const headers = this.getHeader();
    const params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString());

    return this.http.get(`${this.apiUrl}/out-of-stock`, { params, headers });
  }

  nextOutOfStock(page: number, size: number): Observable<any> {
    const headers = this.getHeader();
    const params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString());

    return this.http.get(`${this.apiUrl}/next-out-of-stock`, { params, headers });
  }

  outOfStockAll(): Observable<any> {
    const headers = this.getHeader();
    return this.http.get(`${this.apiUrl}/out-of-stock/all`, { headers });
  }

  nextOutOfStockAll(): Observable<any> {
    const headers = this.getHeader();
    return this.http.get(`${this.apiUrl}/next-out-of-stock/all`, { headers });
  }

  updateArticle(article: NewArticleData): Observable<Article> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/${article.id}`;
    const payload = {
      id: article.id,
      name: article.name,
      marque: article.marque,
      model: article.model,
      type: article.type,
      purchasePrice: article.purchasePrice,
      sellingPrice: article.sellingPrice,
      creditSalePrice: article.creditSalePrice,
      reorderPoint: article.reorderPoint,
      optimalStockLevel: article.optimalStockLevel,
      isSeasonal: article.isSeasonal,
      packagingType: article.packagingType,
      unitsPerPackage: article.unitsPerPackage,
      unitsPerHalfPackage: article.unitsPerHalfPackage,
      wholesalePurchasePrice: article.wholesalePurchasePrice,
      halfWholesalePurchasePrice: article.halfWholesalePurchasePrice,
      wholesaleSalePrice: article.wholesaleSalePrice,
      halfWholesaleSalePrice: article.halfWholesaleSalePrice,
      salePacks: article.salePacks ?? []
    };

    return this.http.put<Article>(url, payload, { headers });
  }

  addArticle(article: NewArticleData): Observable<Article> {
    const headers = this.getHeader();
    return this.http.post<Article>(this.apiUrl, article, { headers });
  }

  uploadPhoto(id: number, file: File): Observable<any> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<any>(`${this.apiUrl}/${id}/photo`, form, { headers: this.getHeader() });
  }

  deletePhoto(id: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${id}/photo`, { headers: this.getHeader() });
  }

  getArticleById(id: number): Observable<any> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/${id}`;
    return this.http.get<any>(url, { headers });
  }

  getSaleOffers(id: number, channel: 'CASH' | 'TONTINE', commercial?: string): Observable<any> {
    const headers = this.getHeader();
    let params = new HttpParams().set('channel', channel);
    if (commercial) {
      params = params.set('commercial', commercial);
    }
    return this.http.get<any>(`${this.apiUrl}/${id}/sale-offers`, { headers, params });
  }

  deleteArticle(id: number): Observable<any> {
    const headers = this.getHeader();
    const url = `${this.apiUrl}/${id}`;
    return this.http.delete(url, { headers });
  }

  getTotalArticles(): Observable<number> {
    const headers = this.getHeader();
    return this.http.get<any[]>(this.apiUrl, { headers }).pipe(
      map(items => items.length)
    );
  }

  getArticleHistory(id: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.get<any>(`${this.apiUrl}/${id}/history`, { headers });
  }

  getArticleStateHistory(id: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.get<any>(`${this.apiUrl}/${id}/state-history`, { headers });
  }

  getArticlePriceHistory(id: number): Observable<any> {
    const headers = this.getHeader();
    return this.http.get<any>(`${this.apiUrl}/${id}/price-history`, { headers });
  }
}
