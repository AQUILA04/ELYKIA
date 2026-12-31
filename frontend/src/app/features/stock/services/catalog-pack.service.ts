import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

interface ApiEnvelope<T> {
  data: T;
}

export type CatalogPackStatus = 'DRAFT' | 'ACTIVE' | 'ARCHIVED';
export type CatalogPackUsage = 'TONTINE' | 'CREDIT' | 'CASH';

export interface CatalogPackItemView {
  id: number;
  articleId: number;
  articleName: string;
  salePackMode: string;
  packLabel?: string | null;
  unitsPerPack: number;
  quantity: number;
  articleEnabled: boolean;
  slotLabel?: string | null;
  defaultArticleId?: number | null;
  variants?: CatalogPackVariantView[];
}

export interface CatalogPackVariantView {
  articleId: number;
  articleName: string;
  sortOrder: number;
  articleEnabled: boolean;
}

export interface CatalogPackVersionView {
  id: number;
  versionNumber: number;
  createdAt: string;
  createdBy?: string | null;
  items: CatalogPackItemView[];
}

export interface CatalogPackView {
  id: number;
  code: string;
  name: string;
  description?: string | null;
  imageObjectKey?: string | null;
  category?: string | null;
  status: CatalogPackStatus;
  currentVersionId?: number | null;
  currentVersionNumber: number;
  usages: CatalogPackUsage[];
  usedByOffer: boolean;
  items: CatalogPackItemView[];
  versions: CatalogPackVersionView[];
  /** Variantes dont le prix tontine diffère de l'article par défaut. */
  warnings?: string[];
}

export interface SaveCatalogPackRequest {
  code: string;
  name: string;
  description?: string | null;
  category?: string | null;
  usages: CatalogPackUsage[];
  items: Array<{
    articleId: number;
    quantity: number;
    salePackMode?: string;
    unitsPerPack?: number;
    slotLabel?: string | null;
    defaultArticleId?: number;
    variants?: Array<{ articleId: number; sortOrder: number }>;
  }>;
}

@Injectable({ providedIn: 'root' })
export class CatalogPackService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/api/v2/stock/packs`;

  list(status?: CatalogPackStatus | null, q?: string | null, page = 0, size = 20): Observable<ElyPage<CatalogPackView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    if (q?.trim()) params = params.set('q', q.trim());
    return this.http.get<ApiEnvelope<ElyPage<CatalogPackView>>>(this.baseUrl, { params }).pipe(map((r) => r.data));
  }

  get(id: number): Observable<CatalogPackView> {
    return this.http.get<ApiEnvelope<CatalogPackView>>(`${this.baseUrl}/${id}`).pipe(map((r) => r.data));
  }

  create(req: SaveCatalogPackRequest): Observable<CatalogPackView> {
    return this.http.post<ApiEnvelope<CatalogPackView>>(this.baseUrl, req).pipe(map((r) => r.data));
  }

  update(id: number, req: SaveCatalogPackRequest): Observable<CatalogPackView> {
    return this.http.put<ApiEnvelope<CatalogPackView>>(`${this.baseUrl}/${id}`, req).pipe(map((r) => r.data));
  }

  activate(id: number): Observable<CatalogPackView> {
    return this.http.post<ApiEnvelope<CatalogPackView>>(`${this.baseUrl}/${id}/activate`, {}).pipe(map((r) => r.data));
  }

  archive(id: number): Observable<CatalogPackView> {
    return this.http.post<ApiEnvelope<CatalogPackView>>(`${this.baseUrl}/${id}/archive`, {}).pipe(map((r) => r.data));
  }

  delete(id: number): Observable<boolean> {
    return this.http.delete<ApiEnvelope<boolean>>(`${this.baseUrl}/${id}`).pipe(map((r) => Boolean(r.data)));
  }
}
