import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { saveDownload } from '../utils/stock-download';

interface ApiResponse<T> {
  data: T;
}

export type RequestStage = 'TO_VALIDATE' | 'TO_PREPARE' | 'READY' | 'BACKORDER' | 'DELIVERED' | 'CLOSED';
export type Coverage = 'COMPLETE' | 'PARTIAL' | 'NONE';
export type GapDecision = 'BACKORDER' | 'TARGETED_COUNT';

export interface RequestBoardRow {
  id: number;
  reference: string;
  agencyId: number;
  commercialUsername: string;
  activityType: 'CREDIT' | 'TONTINE';
  status: string;
  stage: RequestStage;
  requestDate: string | null;
  validationDate: string | null;
  deliveryDate: string | null;
  lineCount: number;
  quantityRequested: number;
  quantityReserved: number;
  quantityPrepared: number | null;
  quantityShortage: number;
  quantityDelivered: number;
  coverage: Coverage;
  priority: boolean;
  legacy: boolean;
  parentRequestId: number | null;
  preparedBy: string | null;
  handedOverTo: string | null;
  handedOverAt: string | null;
  note: string | null;
}

export interface ProposedLot {
  lotId: number;
  lotCode: string | null;
  entryDate: string | null;
  quantityRemaining: number;
  quantityToPick: number;
}

export interface PreparationLine {
  itemId: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  binLocation: string | null;
  quantityRequested: number;
  quantityReserved: number;
  quantityShortage: number;
  quantityPrepared: number | null;
  gapDecision: GapDecision | null;
  preparationNote: string | null;
  lots: ProposedLot[];
}

export interface PreparationView {
  header: RequestBoardRow;
  lines: PreparationLine[];
}

export interface PrepareLineInput {
  itemId: number;
  quantityPrepared: number;
  gapDecision: GapDecision | null;
  note: string | null;
}

export interface BulkResult {
  id: number;
  reference: string;
  ok: boolean;
  message: string;
}

export interface RequestKpis {
  serviceRate30d: number;
  deliveredUnits30d: number;
  avgLeadTimeDays30d: number;
  openBackorderUnits: number;
  openBackorderRequests: number;
  toPrepare: number;
  ready: number;
}

@Injectable({ providedIn: 'root' })
export class StockPreparationService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v2/commercial-stock-requests`;

  board(query: { stage: RequestStage; q?: string; page?: number; size?: number }): Observable<ElyPage<RequestBoardRow>> {
    let params = new HttpParams();
    Object.entries(query).forEach(([k, v]) => {
      if (v !== null && v !== undefined && v !== '') {
        params = params.set(k, String(v));
      }
    });
    return this.http
      .get<ApiResponse<ElyPage<RequestBoardRow>>>(`${this.base}/board`, { params })
      .pipe(map((r) => r?.data ?? emptyElyPage<RequestBoardRow>(query.size ?? 20)));
  }

  counters(): Observable<Record<RequestStage, number>> {
    return this.http.get<ApiResponse<Record<RequestStage, number>>>(`${this.base}/counters`).pipe(map((r) => r.data));
  }

  kpis(): Observable<RequestKpis> {
    return this.http.get<ApiResponse<RequestKpis>>(`${this.base}/kpis`).pipe(map((r) => r.data));
  }

  bulkValidate(ids: number[]): Observable<BulkResult[]> {
    return this.http.post<ApiResponse<BulkResult[]>>(`${this.base}/bulk-validate`, { ids }).pipe(map((r) => r.data));
  }

  setPriority(id: number, priority: boolean, reason: string): Observable<RequestBoardRow> {
    return this.http
      .patch<ApiResponse<RequestBoardRow>>(`${this.base}/${id}/priority`, { priority, reason })
      .pipe(map((r) => r.data));
  }

  preparation(id: number): Observable<PreparationView> {
    return this.http.get<ApiResponse<PreparationView>>(`${this.base}/${id}/preparation`).pipe(map((r) => r.data));
  }

  prepare(id: number, lines: PrepareLineInput[]): Observable<PreparationView> {
    return this.http.post<ApiResponse<PreparationView>>(`${this.base}/${id}/prepare`, { lines }).pipe(map((r) => r.data));
  }

  handOver(id: number, receivedBy: string): Observable<RequestBoardRow> {
    return this.http.post<ApiResponse<RequestBoardRow>>(`${this.base}/${id}/hand-over`, { receivedBy }).pipe(map((r) => r.data));
  }

  downloadPickingList(id: number, reference: string): Observable<void> {
    return this.http
      .get(`${this.base}/${id}/picking-list.pdf`, { responseType: 'blob', observe: 'response' })
      .pipe(map((response) => saveDownload(response, `BP-${reference}.pdf`)));
  }
}
