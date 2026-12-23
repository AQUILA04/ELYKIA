import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';

export interface ArticleSubstituteOption {
  articleId: number;
  code: string;
  name: string;
  commercialName: string;
  type: string;
  sellingPrice: number;
  creditSalePrice: number;
  purchasePrice?: number;
  availableQuantity: number;
  coversRequestedQuantity: boolean;
  sortOrder: number;
}

@Injectable({ providedIn: 'root' })
export class ArticleSubstituteService {
  private readonly baseUrl = `${environment.apiUrl}/v1/articles`;

  constructor(private readonly http: HttpClient) {}

  findAvailable(
    articleId: number,
    channel: 'WAREHOUSE' | 'CREDIT' | 'TONTINE' = 'WAREHOUSE',
    quantity = 1,
    commercial?: string,
  ): Observable<ArticleSubstituteOption[]> {
    let params = new HttpParams()
      .set('channel', channel)
      .set('quantity', String(Math.max(1, quantity)));
    if (commercial?.trim()) {
      params = params.set('commercial', commercial.trim());
    }
    return this.http.get<any>(`${this.baseUrl}/${articleId}/substitutes`, { params }).pipe(
      map((res) => (Array.isArray(res?.data) ? res.data : [])),
    );
  }

  listConfigured(articleId: number): Observable<ArticleSubstituteOption[]> {
    return this.http.get<any>(`${this.baseUrl}/${articleId}/substitutes/configured`).pipe(
      map((res) => (Array.isArray(res?.data) ? res.data : [])),
    );
  }

  listCandidates(articleId: number): Observable<ArticleSubstituteOption[]> {
    return this.http.get<any>(`${this.baseUrl}/${articleId}/substitutes/candidates`).pipe(
      map((res) => (Array.isArray(res?.data) ? res.data : [])),
    );
  }

  replace(articleId: number, substituteArticleIds: number[]): Observable<ArticleSubstituteOption[]> {
    return this.http
      .put<any>(`${this.baseUrl}/${articleId}/substitutes`, { substituteArticleIds })
      .pipe(map((res) => (Array.isArray(res?.data) ? res.data : [])));
  }
}
