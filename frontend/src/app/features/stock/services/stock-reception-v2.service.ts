import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map, switchMap } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { saveDownload } from '../utils/stock-download';
import { StockAgencyScopeService } from './stock-agency-scope.service';

interface ApiResponse<T> {
  data: T;
}

export type ReceptionStage = 'DRAFT' | 'TO_VALIDATE' | 'VALIDATED' | 'REFUSED' | 'CANCELLED';

export interface ReceptionSummary {
  id: number;
  reference: string;
  stage: ReceptionStage;
  status: 'PENDING' | 'VALIDATED' | 'REFUSED' | 'CANCELLED';
  receptionDate: string | null;
  agencyId: number | null;
  supplierId: number | null;
  supplierName: string | null;
  purchaseOrderId: number | null;
  purchaseOrderReference: string | null;
  deliveryNoteNumber: string | null;
  invoiceNumber: string | null;
  lineCount: number;
  quantityReceived: number;
  quantityRejected: number;
  totalAmount: number | null;
  receivedBy: string | null;
  submittedAt: string | null;
  validatedBy: string | null;
  validatedAt: string | null;
  refusalReason: string | null;
}

export interface ReceptionLine {
  itemId: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  purchaseOrderLineId: number | null;
  quantityOrdered: number | null;
  quantityReceived: number;
  quantityRejected: number;
  quantityAccepted: number;
  rejectionReason: string | null;
  unitPrice: number | null;
  lastPurchasePrice: number | null;
  priceGapPercent: number | null;
  priceOutOfTolerance: boolean;
  priceComment: string | null;
  orderGap: number | null;
}

export interface ReceptionDetail {
  header: ReceptionSummary;
  lines: ReceptionLine[];
  warnings: string[];
  blockers: string[];
  priceTolerancePercent: number;
  pricesVisible: boolean;
}

export interface ValidationPreview {
  lots: { articleId: number; articleName: string; quantityAccepted: number; unitPrice: number | null; value: number | null; backorderServed: number }[];
  acceptedUnits: number;
  rejectedUnits: number;
  expenseAmount: number | null;
  backorderUnitsServed: number;
  warnings: string[];
  blockers: string[];
}

export interface ReceptionLineInput {
  itemId?: number | null;
  articleId?: number | null;
  quantityReceived?: number | null;
  quantityRejected?: number | null;
  rejectionReason?: string | null;
  unitPrice?: number | null;
  priceComment?: string | null;
}

export interface CreateReceptionPayload {
  agencyId?: number | null;
  purchaseOrderId?: number | null;
  supplierId?: number | null;
  deliveryNoteNumber?: string | null;
  invoiceNumber?: string | null;
  lines?: ReceptionLineInput[];
}

@Injectable({ providedIn: 'root' })
export class StockReceptionV2Service {
  private readonly http = inject(HttpClient);
  private readonly agencyScope = inject(StockAgencyScopeService);
  private readonly base = `${environment.apiUrl}/api/v2/stock/receptions`;

  search(query: {
    agencyId?: number | null;
    stage?: string;
    q?: string;
    purchaseOrderId?: number | null;
    page?: number;
    size?: number;
  }): Observable<ElyPage<ReceptionSummary>> {
    return this.agencyScope.currentAgencyId().pipe(
      switchMap((agencyId) => {
        let params = new HttpParams();
        const scoped = { ...query, agencyId: query.agencyId ?? agencyId };
        Object.entries(scoped).forEach(([k, v]) => {
          if (v !== null && v !== undefined && v !== '') {
            params = params.set(k, String(v));
          }
        });
        return this.http.get<ApiResponse<ElyPage<ReceptionSummary>>>(this.base, { params });
      }),
      map((r) => r?.data ?? emptyElyPage<ReceptionSummary>(query.size ?? 20)),
    );
  }

  counters(): Observable<Record<ReceptionStage, number>> {
    return this.agencyScope.currentAgencyId().pipe(
      switchMap((agencyId) => {
        let params = new HttpParams();
        if (agencyId != null) {
          params = params.set('agencyId', String(agencyId));
        }
        return this.http.get<ApiResponse<Record<ReceptionStage, number>>>(`${this.base}/counters`, { params });
      }),
      map((r) => r.data),
    );
  }

  get(id: number): Observable<ReceptionDetail> {
    return this.http.get<ApiResponse<ReceptionDetail>>(`${this.base}/${id}`).pipe(map((r) => r.data));
  }

  preview(id: number): Observable<ValidationPreview> {
    return this.http.get<ApiResponse<ValidationPreview>>(`${this.base}/${id}/validation-preview`).pipe(map((r) => r.data));
  }

  create(payload: CreateReceptionPayload): Observable<ReceptionDetail> {
    if (payload.purchaseOrderId != null || payload.agencyId != null) {
      return this.http.post<ApiResponse<ReceptionDetail>>(this.base, payload).pipe(map((r) => r.data));
    }
    return this.agencyScope.currentAgencyId().pipe(
      switchMap((agencyId) =>
        this.http.post<ApiResponse<ReceptionDetail>>(this.base, agencyId != null ? { ...payload, agencyId } : payload),
      ),
      map((r) => r.data),
    );
  }

  update(
    id: number,
    payload: { deliveryNoteNumber?: string | null; invoiceNumber?: string | null; lines?: ReceptionLineInput[] },
  ): Observable<ReceptionDetail> {
    return this.http.put<ApiResponse<ReceptionDetail>>(`${this.base}/${id}`, payload).pipe(map((r) => r.data));
  }

  action(id: number, action: 'submit' | 'validate' | 'refuse' | 'cancel', body: Record<string, unknown> = {}): Observable<ReceptionDetail> {
    return this.http.post<ApiResponse<ReceptionDetail>>(`${this.base}/${id}/${action}`, body).pipe(map((r) => r.data));
  }

  downloadPdf(id: number, reference: string): Observable<void> {
    return this.http
      .get(`${this.base}/${id}/pdf`, { responseType: 'blob', observe: 'response' })
      .pipe(map((response) => saveDownload(response, `BR-${reference}.pdf`)));
  }
}
