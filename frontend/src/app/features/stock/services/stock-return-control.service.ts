import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';

interface ApiResponse<T> {
  data: T;
}

export type ReturnStage = 'TO_INSPECT' | 'TO_VALIDATE' | 'VALIDATED' | 'REFUSED';

export interface ReturnRow {
  id: number;
  reference: string;
  agencyId: number;
  commercialUsername: string;
  activityType: 'CREDIT' | 'TONTINE';
  status: string;
  stage: ReturnStage;
  returnDate: string | null;
  receivedDate: string | null;
  lineCount: number;
  quantityDeclared: number;
  quantityGood: number | null;
  quantityDamaged: number | null;
  quantityExpired: number | null;
  quantityMissing: number | null;
  legacy: boolean;
  inspectedBy: string | null;
  inspectedAt: string | null;
  receivedBy: string | null;
  refusalReason: string | null;
  note: string | null;
}

export interface ReturnLine {
  itemId: number;
  articleId: number;
  articleName: string;
  quantity: number;
  unitPurchaseCost: number;
  quantityGood: number | null;
  quantityDamaged: number | null;
  quantityExpired: number | null;
  quantityMissing: number | null;
  inspectionNote: string | null;
}

export interface AdjustmentRef {
  id: number;
  reference: string;
  status: string | null;
}

export interface ReturnDetail {
  header: ReturnRow;
  lines: ReturnLine[];
  scrapAdjustment: AdjustmentRef | null;
  missingAdjustment: AdjustmentRef | null;
}

export interface InspectLineInput {
  itemId: number;
  good: number;
  damaged: number;
  expired: number;
  missing: number;
  note: string | null;
}

export interface ReturnStats {
  commercialUsername: string;
  days: number;
  returns: number;
  declared: number;
  good: number;
  damaged: number;
  expired: number;
  missing: number;
  goodRate: number;
}

@Injectable({ providedIn: 'root' })
export class StockReturnControlService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v2/commercial-stock-returns`;

  board(query: { stage: ReturnStage; q?: string; page?: number; size?: number }): Observable<ElyPage<ReturnRow>> {
    let params = new HttpParams();
    Object.entries(query).forEach(([k, v]) => {
      if (v !== null && v !== undefined && v !== '') {
        params = params.set(k, String(v));
      }
    });
    return this.http
      .get<ApiResponse<ElyPage<ReturnRow>>>(`${this.base}/board`, { params })
      .pipe(map((r) => r?.data ?? emptyElyPage<ReturnRow>(query.size ?? 20)));
  }

  counters(): Observable<Record<ReturnStage, number>> {
    return this.http.get<ApiResponse<Record<ReturnStage, number>>>(`${this.base}/counters`).pipe(map((r) => r.data));
  }

  detail(id: number): Observable<ReturnDetail> {
    return this.http.get<ApiResponse<ReturnDetail>>(`${this.base}/${id}`).pipe(map((r) => r.data));
  }

  inspect(id: number, lines: InspectLineInput[]): Observable<ReturnDetail> {
    return this.http.post<ApiResponse<ReturnDetail>>(`${this.base}/${id}/inspect`, { lines }).pipe(map((r) => r.data));
  }

  validate(id: number): Observable<ReturnDetail> {
    return this.http.post<ApiResponse<ReturnDetail>>(`${this.base}/${id}/validate`, {}).pipe(map((r) => r.data));
  }

  refuse(id: number, reason: string): Observable<ReturnDetail> {
    return this.http.post<ApiResponse<ReturnDetail>>(`${this.base}/${id}/refuse`, { reason }).pipe(map((r) => r.data));
  }

  stats(username: string, days = 90): Observable<ReturnStats> {
    return this.http
      .get<ApiResponse<ReturnStats>>(`${this.base}/commercials/${encodeURIComponent(username)}/stats`, {
        params: new HttpParams().set('days', String(days)),
      })
      .pipe(map((r) => r.data));
  }
}
