import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';

interface ApiEnvelope<T> {
  data: T;
}

export interface UnifiedStockWriteResult {
  id: number;
  reference: string;
}

@Injectable({ providedIn: 'root' })
export class UnifiedStockWriteService {
  private readonly http = inject(HttpClient);
  private readonly requests = `${environment.apiUrl}/api/v2/commercial-stock-requests`;

  createRequest(payload: {
    commercialUsername: string;
    activityType: 'CREDIT' | 'TONTINE';
    items: { articleId: number; quantity: number }[];
    clientRequestId?: string;
    note?: string;
  }): Observable<UnifiedStockWriteResult> {
    return this.http
      .post<ApiEnvelope<UnifiedStockWriteResult>>(this.requests, payload)
      .pipe(map((res) => res.data));
  }

  getRequest(id: number): Observable<{
    id: number;
    commercialUsername: string;
    activityType: 'CREDIT' | 'TONTINE';
    items: { articleId: number; quantityRequested: number; itemName?: string }[];
  }> {
    return this.http
      .get<ApiEnvelope<{
        id: number;
        commercialUsername: string;
        activityType: 'CREDIT' | 'TONTINE';
        items: { articleId: number; quantityRequested: number; itemName?: string }[];
      }>>(`${this.requests}/${id}`)
      .pipe(map((res) => res.data));
  }

  updateRequest(id: number, payload: {
    commercialUsername: string;
    activityType: 'CREDIT' | 'TONTINE';
    items: { articleId: number; quantity: number }[];
    note?: string;
  }): Observable<UnifiedStockWriteResult> {
    return this.http
      .put<ApiEnvelope<UnifiedStockWriteResult>>(`${this.requests}/${id}`, payload)
      .pipe(map((res) => res.data));
  }

  createReturn(payload: {
    commercialUsername: string;
    activityType: 'CREDIT' | 'TONTINE';
    items: { articleId: number; quantity: number }[];
    note?: string;
  }): Observable<UnifiedStockWriteResult> {
    return this.http
      .post<ApiEnvelope<UnifiedStockWriteResult>>(`${this.requests}/returns`, payload)
      .pipe(map((res) => res.data));
  }
}
