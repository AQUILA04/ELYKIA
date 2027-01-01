import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, Optional } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { RmSyncV2BridgeService, RmV2WriteOutcome } from './rm-sync-v2-bridge.service';
import { MobileActivityJournalService } from '../../telemetry/mobile-activity-journal.service';

export interface RmFieldVisitPayload {
  creditId: number;
  visitDate?: string;
  channel: 'FIELD_VISIT' | 'PHONE_CALL' | 'WHATSAPP' | 'SMS';
  outcome: 'PAID' | 'PROMISE_TO_PAY' | 'ABSENT' | 'REFUSAL' | 'UNREACHABLE' | 'DISPUTE' | 'MOVED' | 'OTHER';
  note?: string;
  latitude?: number;
  longitude?: number;
  promisedAmount?: number;
  promiseDueDate?: string;
}

export interface RmCarnetGapItem {
  key: string;
  domain: string;
  decisionId: number | null;
  commercialUsername: string | null;
  clientName: string | null;
  subjectReference: string | null;
  differenceAmount: number;
  status: string;
  rejectionNote: string | null;
  escalated: boolean;
}

export interface RmPendingCashView {
  recoveryManagerUsername: string;
  operationsCount: number;
  totalCashInHand: number;
  byCommercial: Array<{ commercialUsername: string; operationsCount: number; amount: number }>;
  operations: Array<{
    id: number;
    reference: string;
    receiptNumber: string | null;
    authenticityCode: string | null;
    operationDate: string;
    clientName: string;
    commercialUsername: string;
    amountCollected: number;
  }>;
}

export interface RmTontineEnrolmentItem {
  memberId: number;
  clientName: string;
  commercialUsername: string;
  status: 'PENDING' | 'REJECTED' | 'ACKNOWLEDGED';
  rejectedReason?: string | null;
}

export interface RmPendingPromiseItem {
  id: number;
  creditId: number;
  clientName: string;
  creditReference: string;
  promisedAmount: number;
  dueDate: string;
  status: string;
}

@Injectable({ providedIn: 'root' })
export class RmHubApiService {
  private readonly apiBase = `${environment.apiUrl}/api`;

  constructor(
    private readonly http: HttpClient,
    private readonly v2Bridge: RmSyncV2BridgeService,
    @Optional() private readonly activityJournal?: MobileActivityJournalService
  ) {}

  /**
   * Local-first: enfile la visite (et promesse éventuelle) dans sync_outbox via Sync Engine v2.
   */
  recordFieldVisitOfflineFirst(localId: string, payload: RmFieldVisitPayload): Promise<RmV2WriteOutcome> {
    return this.v2Bridge.enqueueAndTryPush({
      aggregateType: 'RM_FIELD_VISIT',
      operation: 'CREATE',
      localId,
      payload,
    });
  }

  getMyCarnetGaps(queue: 'PENDING' | 'REJECTED' | 'ACCEPTED' | 'ESCALATED' = 'PENDING'): Observable<RmCarnetGapItem[]> {
    const params = new HttpParams().set('queue', queue);
    return this.http.get<RmCarnetGapItem[]>(`${this.apiBase}/v1/carnet-ecarts`, { params });
  }

  escalateCarnetGap(decisionId: number, note: string): Observable<unknown> {
    return this.http.post(`${this.apiBase}/v1/carnet-ecarts/${decisionId}/escalate`, { note }).pipe(
      tap(() => {
        this.activityJournal?.track('RM_CARNET_GAP_ESCALATED', 'RM_ACTION', {
          entityType: 'CARNET_ECART',
          entityUid: String(decisionId),
          offline: false,
        });
      })
    );
  }

  getPendingCash(): Observable<RmPendingCashView> {
    return this.http
      .get<{ data: RmPendingCashView }>(`${this.apiBase}/v2/recovery/remittances/pending-balance`)
      .pipe(map((r) => r.data));
  }

  submitCashRemittance(declaredAmount: number, note?: string): Promise<RmV2WriteOutcome> {
    const localId = `remit_${crypto.randomUUID()}`;
    return this.v2Bridge.enqueueAndTryPush({
      aggregateType: 'RM_CASH_REMITTANCE',
      operation: 'SUBMIT',
      localId,
      payload: { declaredAmount, note },
    });
  }

  requestOperationCancel(operationId: number, reason: string): Observable<unknown> {
    return this.http
      .post<{ data: unknown }>(`${this.apiBase}/v2/recovery/operations/${operationId}/cancel-request`, { reason })
      .pipe(
        tap(() => {
          this.activityJournal?.track('RM_OPERATION_CANCEL_REQUESTED', 'RM_ACTION', {
            entityType: 'RM_OPERATION',
            entityUid: String(operationId),
            offline: false,
          });
        }),
        map((r) => r.data),
      );
  }

  downloadOperationReceiptPdf(operationId: number): Observable<Blob> {
    return this.http.get(`${this.apiBase}/v2/recovery/operations/${operationId}/receipt/pdf`, {
      responseType: 'blob',
    });
  }

  listPendingPromises(): Observable<RmPendingPromiseItem[]> {
    const params = new HttpParams().set('status', 'PENDING').set('size', '20');
    return this.http
      .get<{ data?: { content?: RmPendingPromiseItem[] } }>(`${this.apiBase}/v2/recovery/promises`, { params })
      .pipe(map((r) => r.data?.content ?? []));
  }

  listTontineEnrolments(): Observable<RmTontineEnrolmentItem[]> {
    return this.http
      .get<{ data: RmTontineEnrolmentItem[] }>(`${this.apiBase}/v2/tontine/rm-enrolments`)
      .pipe(map((r) => r.data ?? []));
  }
}
