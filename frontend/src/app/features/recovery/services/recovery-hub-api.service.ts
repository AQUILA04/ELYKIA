import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import {
  AgingSummaryView,
  CancelRequestView,
  CaseStatusView,
  CollectorStatView,
  CreateVisitRequest,
  FieldDayPlanView,
  PageResult,
  PendingBalanceView,
  PreDelinquencyItemView,
  PromiseView,
  RecoveryCaseStage,
  RecoveryPromiseStatus,
  RemittanceView,
  RiskMatrixView,
  RmCancelRequestStatus,
  RmRemittanceStatus,
  TourHistoryItemView,
  VisitView,
} from '../models/recovery.models';

interface ApiEnvelope<T> {
  data: T;
}

@Injectable({ providedIn: 'root' })
export class RecoveryHubApiService {
  private readonly http = inject(HttpClient);
  private readonly baseV2 = `${environment.apiUrl}/api/v2/recovery`;
  private readonly baseV1 = `${environment.apiUrl}/api/v1/recovery-manager`;

  getAging(commercialUsername?: string, locality?: string): Observable<AgingSummaryView> {
    let params = new HttpParams();
    if (commercialUsername) params = params.set('commercialUsername', commercialUsername);
    if (locality) params = params.set('locality', locality);
    return this.http
      .get<ApiEnvelope<AgingSummaryView>>(`${this.baseV2}/analytics/aging`, { params })
      .pipe(map((r) => r.data));
  }

  getPreDelinquency(horizonDays = 10, maxPaidRatioPercent = 70): Observable<PreDelinquencyItemView[]> {
    const params = new HttpParams()
      .set('horizonDays', String(horizonDays))
      .set('maxPaidRatioPercent', String(maxPaidRatioPercent));
    return this.http
      .get<ApiEnvelope<PreDelinquencyItemView[]>>(`${this.baseV2}/analytics/pre-delinquency`, { params })
      .pipe(map((r) => r.data ?? []));
  }

  getRiskMatrix(): Observable<RiskMatrixView> {
    return this.http
      .get<ApiEnvelope<RiskMatrixView>>(`${this.baseV2}/analytics/risk-matrix`)
      .pipe(map((r) => r.data));
  }

  getTourHistory(page = 0, size = 20): Observable<PageResult<TourHistoryItemView>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http
      .get<ApiEnvelope<PageResult<TourHistoryItemView>>>(`${this.baseV2}/analytics/tours/history`, { params })
      .pipe(map((r) => r.data));
  }

  getCollectorStats(): Observable<CollectorStatView[]> {
    return this.http
      .get<ApiEnvelope<CollectorStatView[]>>(`${this.baseV1}/field-plans/collector-stats`)
      .pipe(map((r) => r.data ?? []));
  }

  getTodayPlan(): Observable<FieldDayPlanView | null> {
    return this.http
      .get<ApiEnvelope<FieldDayPlanView | null>>(`${this.baseV1}/field-plans/today`)
      .pipe(map((r) => r.data ?? null));
  }

  createOrReplacePlan(planDate: string, commercialUsernames: string[], quarters: string[]): Observable<FieldDayPlanView> {
    return this.http
      .post<ApiEnvelope<FieldDayPlanView>>(`${this.baseV1}/field-plans`, {
        planDate,
        commercialUsernames,
        quarters,
      })
      .pipe(map((r) => r.data));
  }

  closePlan(planId: number): Observable<FieldDayPlanView> {
    return this.http
      .post<ApiEnvelope<FieldDayPlanView>>(`${this.baseV1}/field-plans/${planId}/close`, {})
      .pipe(map((r) => r.data));
  }

  recordVisit(request: CreateVisitRequest): Observable<VisitView> {
    return this.http
      .post<ApiEnvelope<VisitView>>(`${this.baseV2}/visits`, request)
      .pipe(map((r) => r.data));
  }

  getVisitsForCredit(creditId: number): Observable<VisitView[]> {
    return this.http
      .get<ApiEnvelope<VisitView[]>>(`${this.baseV2}/credits/${creditId}/visits`)
      .pipe(map((r) => r.data ?? []));
  }

  getPromisesForCredit(creditId: number): Observable<PromiseView[]> {
    return this.http
      .get<ApiEnvelope<PromiseView[]>>(`${this.baseV2}/credits/${creditId}/promises`)
      .pipe(map((r) => r.data ?? []));
  }

  getCaseForCredit(creditId: number): Observable<CaseStatusView | null> {
    return this.http
      .get<ApiEnvelope<CaseStatusView | null>>(`${this.baseV2}/cases/${creditId}`)
      .pipe(map((r) => r.data ?? null));
  }

  searchPromises(status?: RecoveryPromiseStatus, page = 0, size = 30): Observable<PageResult<PromiseView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http
      .get<ApiEnvelope<PageResult<PromiseView>>>(`${this.baseV2}/promises`, { params })
      .pipe(map((r) => r.data));
  }

  cancelPromise(promiseId: number, note?: string): Observable<PromiseView> {
    let params = new HttpParams();
    if (note) params = params.set('note', note);
    return this.http
      .post<ApiEnvelope<PromiseView>>(`${this.baseV2}/promises/${promiseId}/cancel`, {}, { params })
      .pipe(map((r) => r.data));
  }

  searchCases(stage?: RecoveryCaseStage, page = 0, size = 30): Observable<PageResult<CaseStatusView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (stage) params = params.set('stage', stage);
    return this.http
      .get<ApiEnvelope<PageResult<CaseStatusView>>>(`${this.baseV2}/cases`, { params })
      .pipe(map((r) => r.data));
  }

  updateCaseStage(creditId: number, stage: RecoveryCaseStage, reason?: string): Observable<CaseStatusView> {
    return this.http
      .put<ApiEnvelope<CaseStatusView>>(`${this.baseV2}/cases/${creditId}/stage`, { stage, reason })
      .pipe(map((r) => r.data));
  }

  decideCase(creditId: number, stage: RecoveryCaseStage, decisionNote?: string): Observable<CaseStatusView> {
    return this.http
      .post<ApiEnvelope<CaseStatusView>>(`${this.baseV2}/cases/${creditId}/decide`, { stage, decisionNote })
      .pipe(map((r) => r.data));
  }

  getPendingBalance(recoveryManagerUsername?: string): Observable<PendingBalanceView> {
    let params = new HttpParams();
    if (recoveryManagerUsername) params = params.set('recoveryManagerUsername', recoveryManagerUsername);
    return this.http
      .get<ApiEnvelope<PendingBalanceView>>(`${this.baseV2}/remittances/pending-balance`, { params })
      .pipe(map((r) => r.data));
  }

  submitRemittance(declaredAmount: number, note?: string): Observable<RemittanceView> {
    return this.http
      .post<ApiEnvelope<RemittanceView>>(`${this.baseV2}/remittances`, { declaredAmount, note })
      .pipe(map((r) => r.data));
  }

  searchRemittances(status?: RmRemittanceStatus, page = 0, size = 30): Observable<PageResult<RemittanceView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http
      .get<ApiEnvelope<PageResult<RemittanceView>>>(`${this.baseV2}/remittances`, { params })
      .pipe(map((r) => r.data));
  }

  validateRemittance(id: number, receivedAmount: number, note?: string): Observable<RemittanceView> {
    return this.http
      .post<ApiEnvelope<RemittanceView>>(`${this.baseV2}/remittances/${id}/validate`, { receivedAmount, note })
      .pipe(map((r) => r.data));
  }

  rejectRemittance(id: number, reason: string): Observable<RemittanceView> {
    return this.http
      .post<ApiEnvelope<RemittanceView>>(`${this.baseV2}/remittances/${id}/reject`, { reason })
      .pipe(map((r) => r.data));
  }

  downloadOperationReceiptPdf(operationId: number): Observable<Blob> {
    return this.http.get(`${this.baseV2}/operations/${operationId}/receipt/pdf`, { responseType: 'blob' });
  }

  downloadRemittanceReceiptPdf(remittanceId: number): Observable<Blob> {
    return this.http.get(`${this.baseV2}/remittances/${remittanceId}/receipt/pdf`, { responseType: 'blob' });
  }

  requestOperationCancel(operationId: number, reason: string): Observable<CancelRequestView> {
    return this.http
      .post<ApiEnvelope<CancelRequestView>>(`${this.baseV2}/operations/${operationId}/cancel-request`, { reason })
      .pipe(map((r) => r.data));
  }

  searchCancelRequests(status?: RmCancelRequestStatus, page = 0, size = 30): Observable<PageResult<CancelRequestView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http
      .get<ApiEnvelope<PageResult<CancelRequestView>>>(`${this.baseV2}/cancel-requests`, { params })
      .pipe(map((r) => r.data));
  }

  approveCancelRequest(id: number, decisionNote?: string): Observable<CancelRequestView> {
    return this.http
      .post<ApiEnvelope<CancelRequestView>>(`${this.baseV2}/cancel-requests/${id}/approve`, { decisionNote })
      .pipe(map((r) => r.data));
  }

  rejectCancelRequest(id: number, decisionNote?: string): Observable<CancelRequestView> {
    return this.http
      .post<ApiEnvelope<CancelRequestView>>(`${this.baseV2}/cancel-requests/${id}/reject`, { decisionNote })
      .pipe(map((r) => r.data));
  }
}
