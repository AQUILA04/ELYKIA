import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

export interface TontineDashboardAttention {
  id: string;
  severity: 'LATE' | 'WARN' | 'INFO' | string;
  title: string;
  detail: string;
  count: number;
  route: string;
  actionLabel: string;
}

export interface TontineDailyBucket {
  receivedOn: string;
  sameDayAmount: number;
  catchupAmount: number;
  count: number;
}

export interface TontineAgencySessionSummary {
  sessionId: number;
  agencyId: number | null;
  sessionName: string;
  year: number;
  kind: string;
  status: string;
  effectiveEndDate: string | null;
  autoCloseEnabled: boolean;
  memberCount: number;
  heldSavings: number;
}

export interface TontineDashboardView {
  agencyId: number | null;
  period: string;
  focusedSessionId: number | null;
  focusedSessionName: string | null;
  focusedSessionStatus: string | null;
  focusedSessionEndDate: string | null;
  focusedSessionAutoClose: boolean;
  daysUntilClosure: number | null;
  heldSavings: number;
  acquiredSocietyShare: number;
  totalGrossSavings: number;
  validatedOrdersAmount: number;
  deliveredMerchandiseAmount: number;
  reliquatAmount: number;
  merchandiseCoverageRate: number;
  stockCoverageRate: number;
  continuousTontineStockValue: number;
  activeMembersCount: number;
  dormantMembersCount: number;
  dormantThresholdDays: number;
  carnetVerifiedCount: number;
  carnetCoverageRate: number;
  collectionRate: number;
  periodCollectionsAmount: number;
  ordersToPlaceCount: number;
  ordersAwaitingValidationCount: number;
  ordersValidatedCount: number;
  ordersReadyCount: number;
  ordersDeliveredCount: number;
  settledNoDeliveryCount: number;
  pendingSocietyShareCount: number;
  pendingCancelRequestsCount: number;
  pendingMembershipRequestsCount: number;
  unresolvedRejectionsCount: number;
  attentions: TontineDashboardAttention[];
  dailyCollections: TontineDailyBucket[];
  agencySessions: TontineAgencySessionSummary[];
}

export interface TontineSessionRow {
  id: number;
  agencyId: number | null;
  name: string;
  code: string;
  kind: 'ANNUAL' | 'EXTRA' | string;
  year: number;
  startDate: string;
  endDate: string;
  effectiveEndDate: string;
  status: 'ACTIVE' | 'CLOSED' | 'ENDED' | string;
  totalRevenue: number;
  societyShareAdjustmentMode: string | null;
  membershipFeeStaff?: number;
  membershipFeeCustomerSpace?: number;
  autoCloseEnabled: boolean;
  closureRule: string | null;
  extensionReason: string | null;
}

const DELIVERY_STATUS_LABELS: Record<string, string> = {
  SESSION_INPROGRESS: 'En cotisation',
  PENDING: 'À commander',
  ORDER_AWAITING: 'Commande en attente',
  VALIDATED: 'Commande validée',
  READY: 'Prête',
  DELIVERED: 'Livrée',
  SETTLED_NO_DELIVERY: 'Soldé sans livraison',
};

export function deliveryStatusLabel(status: string | null | undefined): string {
  return status ? (DELIVERY_STATUS_LABELS[status] ?? status) : '—';
}

export interface TontineMemberRow {
  packName?: string | null;
  id: number;
  sessionId: number | null;
  sessionName: string | null;
  clientId: number | null;
  clientName: string;
  clientPhone: string | null;
  commercialUsername: string | null;
  frequency: string | null;
  dailyStake: number;
  totalContribution: number;
  societyShare: number;
  availableContribution: number;
  deliveryStatus: string | null;
  societyShareStatus: string;
  carnetVerified: boolean;
  dormant: boolean;
  lastCotisationDate: string | null;
  registrationDate: string | null;
}

export interface TontineMembersSummary {
  totalMembers: number;
  totalGrossContribution: number;
  totalSocietyShare: number;
  totalAvailableContribution: number;
  dormantMembersCount: number;
  carnetVerifiedCount: number;
}

export interface TontineCollectionRow {
  id: number;
  memberId: number | null;
  clientName: string;
  sessionId: number | null;
  sessionName: string | null;
  commercialUsername: string | null;
  reference: string | null;
  authenticityCode: string | null;
  amount: number;
  societyShareAmount: number;
  cotisationDate: string | null;
  receivedOn: string | null;
  catchup: boolean;
  balanceTopUp: boolean;
  state: string;
  notes: string | null;
}

export interface TontineCollectionsSummary {
  count: number;
  totalAmount: number;
  totalSocietyShare: number;
  catchupCount: number;
  catchupAmount: number;
}

export interface TontineCollectionReceiptVerification {
  found: boolean;
  message: string;
  authenticityCode: string | null;
  reference: string | null;
  clientName: string | null;
  commercialUsername: string | null;
  cotisationDate: string | null;
  receivedOn: string | null;
  amount: string | null;
  state: string | null;
}

export interface TontineCancelRequestRow {
  id: number;
  agencyId: number | null;
  tontineCollectionId: number;
  tontineMemberId: number;
  commercialUsername: string;
  amount: number;
  cotisationDate: string | null;
  receivedOn: string | null;
  reason: string;
  attachmentUrl: string | null;
  alreadyDeposited: boolean;
  depositReference: string | null;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | string;
  requestedBy: string;
  requestedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
}

export interface TontineMembershipRequestRow {
  packSlots?: Array<{ packItemId: number; slotLabel: string; articleName: string; customizable: boolean }>;
  id: number;
  agencyId: number | null;
  clientId: number;
  clientName: string | null;
  tontineSessionId: number;
  frequency: string;
  proposedAmount: number;
  notes: string | null;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | string;
  assignedCommercialUsername: string | null;
  createdMemberId: number | null;
  requestedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
  tontinePackId: number | null;
  packName: string | null;
  source: string | null;
  membershipFeeAmount: number;
  membershipFeeStatus?: string | null;
  membershipFeePaymentId?: number | null;
  /** Déclaration Mobile Money du client, à rapprocher avant d'accepter. */
  membershipFeePhone?: string | null;
  membershipFeeReference?: string | null;
}

export interface TontineSyncRejectionRow {
  id: number;
  agencyId: number | null;
  commercialUsername: string;
  itemType: string;
  mobileReference: string | null;
  memberId: number | null;
  clientId: number | null;
  httpStatus: number;
  errorCode: string | null;
  errorMessage: string;
  rejectedAt: string;
  resolvedAt: string | null;
  resolvedEntityId: number | null;
}

export interface TontineOrderRow {
  packName?: string | null;
  deliveryId: number;
  reference: string | null;
  authenticityCode: string | null;
  memberId: number | null;
  clientId: number | null;
  clientName: string;
  clientPhone: string | null;
  sessionId: number | null;
  sessionName: string | null;
  commercialUsername: string | null;
  status: string;
  totalAmount: number;
  remainingBalance: number;
  availableContribution: number;
  requestDate: string | null;
  plannedDeliveryDate: string | null;
  readyAt: string | null;
  readyBy: string | null;
  deliveryDate: string | null;
  itemCount: number;
}

export interface TontineOrdersSummary {
  totalCount: number;
  awaitingValidationCount: number;
  validatedCount: number;
  readyCount: number;
  deliveredCount: number;
  totalAmount: number;
  totalReliquat: number;
}

export interface TontineClosureCheckItem {
  code: string;
  label: string;
  severity: 'OK' | 'WARN' | 'INFO' | string;
  blocking: boolean;
  detail: string;
  actionRoute: string;
}

export interface TontineClosureCheckReport {
  sessionId: number;
  sessionName: string;
  sessionCode: string | null;
  agencyId: number | null;
  status: string;
  startDate: string | null;
  effectiveEndDate: string | null;
  autoCloseEnabled: boolean;
  closureRule: string | null;
  totalMembers: number;
  deliveredCount: number;
  settledCount: number;
  totalSavings: number;
  totalSocietyShare: number;
  totalAvailable: number;
  blockingCount: number;
  warningCount: number;
  checks: TontineClosureCheckItem[];
}

export interface TontineSessionClosureRow {
  id: number;
  sessionId: number;
  action: string;
  automatic: boolean;
  warningCount: number;
  resultStatus: string | null;
  performedBy: string;
  performedAt: string;
  reason: string | null;
  totalMembers: number;
  totalSavings: number;
  totalSocietyShare: number;
  totalAvailable: number;
}

export interface TontineSettingsSnapshot {
  orderAutoValidation: boolean;
  catchupMaxDays: number;
  dormantDays: number;
  collectionMaxFactor: number;
  autoCloseEnabled: boolean;
  societySharePolicy: string;
}

export interface TontineArticlePriceRow {
  id: number;
  agencyId: number | null;
  articleId: number;
  unitPrice: number;
  packMode: string | null;
  packLabel: string | null;
  unitsPerPack: number | null;
  packPrice: number | null;
  active: boolean;
  updatedBy: string | null;
  updatedAt: string | null;
}

export interface TontineAdminToolApprovalRow {
  id: number;
  agencyId: number | null;
  toolType: string;
  scopeLabel: string;
  commercialUsername: string | null;
  sessionYear: number | null;
  previewSummary: string;
  reason: string;
  status: 'REQUESTED' | 'APPROVED' | 'REJECTED' | 'EXECUTED' | string;
  requestedBy: string;
  requestedAt: string;
  approvedBy: string | null;
  approvedAt: string | null;
  decisionNote: string | null;
  executedAt: string | null;
  executionResult: string | null;
}

export function fcfa(value: number | null | undefined): string {
  const num = Number.isFinite(Number(value)) ? Math.round(Number(value)) : 0;
  return `${num.toLocaleString('fr-FR')} F`;
}

export function apiMessage(error: unknown, fallback: string): string {
  const err = error as { error?: { message?: string; error?: string }; message?: string };
  return err?.error?.message || err?.error?.error || err?.message || fallback;
}

export function applyTontinePageChange(
  page: { set(value: number): void },
  size: { set(value: number): void },
  ev: { page: number; size: number },
  reload: () => void,
): void {
  page.set(ev.page);
  size.set(ev.size);
  reload();
}

export function downloadTontineReceipt(
  request: Observable<Blob>,
  filename: string,
  onError: (message: string) => void,
): void {
  request.subscribe({
    next: (blob) => downloadBlob(blob, filename),
    error: (err) => onError(apiMessage(err, 'Téléchargement du reçu impossible.')),
  });
}

export function downloadTontineOrderReceipt(
  api: { orderReceiptPdf(deliveryId: number): Observable<Blob> },
  deliveryId: number,
  filename: string,
  onError: (message: string) => void,
): void {
  downloadTontineReceipt(api.orderReceiptPdf(deliveryId), filename, onError);
}

export function runTontineBusyRequest<T>(
  busy: { set(value: boolean): void },
  alerts: { showSuccess(message: string): void; showError(message: string): void },
  request: Observable<T>,
  successMessage: string | ((value: T) => string),
  errorFallback: string,
  afterSuccess?: (value: T) => void,
): void {
  busy.set(true);
  request.subscribe({
    next: (value) => {
      busy.set(false);
      alerts.showSuccess(typeof successMessage === 'function' ? successMessage(value) : successMessage);
      afterSuccess?.(value);
    },
    error: (err) => {
      busy.set(false);
      alerts.showError(apiMessage(err, errorFallback));
    },
  });
}

export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

@Injectable({ providedIn: 'root' })
export class TontineV2Service {
  private readonly http = inject(HttpClient);
  private readonly baseV2 = `${environment.apiUrl}/api/v2/tontine`;
  private readonly baseV1 = `${environment.apiUrl}/api/v1/tontines`;

  dashboard(sessionId?: number | null, period = 'MONTH'): Observable<TontineDashboardView> {
    let params = new HttpParams().set('period', period);
    if (sessionId) params = params.set('sessionId', String(sessionId));
    return this.http.get<TontineDashboardView>(`${this.baseV2}/dashboard`, { params });
  }

  sessions(filters: { status?: string; kind?: string; year?: number | null; page?: number; size?: number } = {}): Observable<ElyPage<TontineSessionRow>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20));
    if (filters.status) params = params.set('status', filters.status);
    if (filters.kind) params = params.set('kind', filters.kind);
    if (filters.year) params = params.set('year', String(filters.year));
    return this.http.get<ElyPage<TontineSessionRow>>(`${this.baseV2}/sessions`, { params });
  }

  createExtraSession(body: {
    name: string;
    code?: string;
    startDate: string;
    endDate: string;
    membershipFeeStaff?: number;
    membershipFeeCustomerSpace?: number;
  }): Observable<TontineSessionRow> {
    return this.http.post<TontineSessionRow>(`${this.baseV2}/sessions`, body);
  }

  updateSession(sessionId: number, body: {
    name?: string;
    startDate: string;
    endDate: string;
    membershipFeeStaff?: number;
    membershipFeeCustomerSpace?: number;
  }): Observable<TontineSessionRow> {
    return this.http.put<TontineSessionRow>(`${this.baseV2}/sessions/${sessionId}`, body);
  }

  settleMembershipFee(paymentId: number, refunded: boolean, note: string): Observable<unknown> {
    return this.http.post(`${this.baseV2}/membership-fee-payments/${paymentId}/settle`, { refunded, note });
  }

  closeChecks(sessionId: number): Observable<TontineClosureCheckReport> {
    return this.http.get<TontineClosureCheckReport>(`${this.baseV2}/sessions/${sessionId}/close-checks`);
  }

  closeSession(sessionId: number, reason?: string): Observable<TontineSessionClosureRow> {
    return this.http.post<TontineSessionClosureRow>(`${this.baseV2}/sessions/${sessionId}/close`, { reason: reason || null });
  }

  extendSession(sessionId: number, newEndDate: string, reason: string): Observable<TontineSessionRow> {
    return this.http.post<TontineSessionRow>(`${this.baseV2}/sessions/${sessionId}/extend`, { newEndDate, reason });
  }

  reopenSession(sessionId: number, reason: string, confirmAfterDeliveries = false): Observable<TontineSessionRow> {
    return this.http.post<TontineSessionRow>(`${this.baseV2}/sessions/${sessionId}/reopen`, { reason, confirmAfterDeliveries });
  }

  closureHistory(sessionId: number): Observable<TontineSessionClosureRow[]> {
    return this.http.get<TontineSessionClosureRow[]>(`${this.baseV2}/sessions/${sessionId}/closure-history`);
  }

  closureSheetPdf(sessionId: number): Observable<Blob> {
    return this.http.get(`${this.baseV2}/sessions/${sessionId}/closure-sheet/pdf`, { responseType: 'blob' });
  }

  members(filters: {
    sessionId?: number | null;
    commercial?: string;
    status?: string;
    dormant?: boolean;
    carnetVerified?: boolean | null;
    search?: string;
    page?: number;
    size?: number;
  } = {}): Observable<ElyPage<TontineMemberRow>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20));
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.status) params = params.set('status', filters.status);
    if (filters.dormant) params = params.set('dormant', 'true');
    if (filters.carnetVerified !== undefined && filters.carnetVerified !== null) {
      params = params.set('carnetVerified', String(filters.carnetVerified));
    }
    if (filters.search) params = params.set('search', filters.search);
    return this.http.get<ElyPage<TontineMemberRow>>(`${this.baseV2}/members`, { params });
  }

  member(id: number): Observable<TontineMemberRow> {
    return this.http.get<TontineMemberRow>(`${this.baseV2}/members/${id}`);
  }

  membersSummary(filters: {
    sessionId?: number | null;
    commercial?: string;
    status?: string;
    dormant?: boolean;
    carnetVerified?: boolean | null;
    search?: string;
  } = {}): Observable<TontineMembersSummary> {
    let params = new HttpParams();
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.status) params = params.set('status', filters.status);
    if (filters.dormant) params = params.set('dormant', 'true');
    if (filters.carnetVerified !== undefined && filters.carnetVerified !== null) {
      params = params.set('carnetVerified', String(filters.carnetVerified));
    }
    if (filters.search) params = params.set('search', filters.search);
    return this.http.get<TontineMembersSummary>(`${this.baseV2}/members/summary`, { params });
  }

  enrollMember(body: {
    clientId: number;
    sessionId?: number | null;
    frequency: string;
    amount: number;
    tontinePackIds?: number[];
    packChoices?: Array<{ packId: number; packItemId: number; articleId: number }>;
    notes?: string;
    membershipFeeAmount?: number;
    membershipFeeConfirmed?: boolean;
  }): Observable<unknown> {
    return this.http.post(`${this.baseV1}/members`, body);
  }

  settleMemberWithoutDelivery(memberId: number, reason: string): Observable<unknown> {
    return this.http.post(`${this.baseV2}/members/${memberId}/settle-without-delivery`, { reason });
  }

  validateSocietyShare(memberId: number, declaredSocietyShare?: number | null, comment?: string): Observable<unknown> {
    return this.http.post(`${this.baseV2}/members/${memberId}/society-share/validate`, {
      declaredSocietyShare: declaredSocietyShare ?? null,
      comment: comment || null,
    });
  }

  validateSocietyShareBatch(memberIds: number[], comment?: string): Observable<{ validatedCount: number }> {
    return this.http.post<{ validatedCount: number }>(`${this.baseV2}/society-share/validate-batch`, {
      memberIds,
      comment: comment || null,
    });
  }

  verifyCarnetsBatch(memberIds: number[]): Observable<unknown> {
    return this.http.post(`${this.baseV1}/members/verify-carnet/batch`, { memberIds });
  }

  carnetVerificationPdf(commercial?: string, sessionId?: number | null): Observable<Blob> {
    let params = new HttpParams();
    if (commercial) params = params.set('commercial', commercial);
    if (sessionId) params = params.set('sessionId', String(sessionId));
    return this.http.get(`${this.baseV1}/members/carnet-verification/pdf`, { params, responseType: 'blob' });
  }

  collections(filters: {
    sessionId?: number | null;
    memberId?: number | null;
    commercial?: string;
    dateFrom?: string;
    dateTo?: string;
    catchupOnly?: boolean;
    includeCancelled?: boolean;
    page?: number;
    size?: number;
  } = {}): Observable<ElyPage<TontineCollectionRow>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20));
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.memberId) params = params.set('memberId', String(filters.memberId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.dateFrom) params = params.set('dateFrom', filters.dateFrom);
    if (filters.dateTo) params = params.set('dateTo', filters.dateTo);
    if (filters.catchupOnly) params = params.set('catchupOnly', 'true');
    if (filters.includeCancelled) params = params.set('includeCancelled', 'true');
    return this.http.get<ElyPage<TontineCollectionRow>>(`${this.baseV2}/collections`, { params });
  }

  collectionsSummary(filters: {
    sessionId?: number | null;
    memberId?: number | null;
    commercial?: string;
    dateFrom?: string;
    dateTo?: string;
    catchupOnly?: boolean;
  } = {}): Observable<TontineCollectionsSummary> {
    let params = new HttpParams();
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.memberId) params = params.set('memberId', String(filters.memberId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.dateFrom) params = params.set('dateFrom', filters.dateFrom);
    if (filters.dateTo) params = params.set('dateTo', filters.dateTo);
    if (filters.catchupOnly) params = params.set('catchupOnly', 'true');
    return this.http.get<TontineCollectionsSummary>(`${this.baseV2}/collections/summary`, { params });
  }

  recordCollection(body: {
    memberId: number;
    amount: number;
    coveredPackIds?: number[];
    cotisationDate?: string;
    receivedOn?: string;
    reference?: string;
    notes?: string;
    balanceTopUp?: boolean;
  }): Observable<unknown> {
    return this.http.post(`${this.baseV2}/collections`, body);
  }

  collectionReceiptPdf(collectionId: number): Observable<Blob> {
    return this.http.get(`${this.baseV2}/collections/${collectionId}/receipt`, { responseType: 'blob' });
  }

  verifyCollectionReceipt(code: string): Observable<TontineCollectionReceiptVerification> {
    const params = new HttpParams().set('code', code);
    return this.http.get<TontineCollectionReceiptVerification>(`${this.baseV2}/collections/verify`, { params });
  }

  requestCollectionCancel(collectionId: number, reason: string): Observable<TontineCancelRequestRow> {
    return this.http.post<TontineCancelRequestRow>(`${this.baseV2}/collections/${collectionId}/cancel-requests`, { reason });
  }

  cancelRequests(status?: string, page = 0, size = 20): Observable<ElyPage<TontineCancelRequestRow>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http.get<ElyPage<TontineCancelRequestRow>>(`${this.baseV2}/collection-cancel-requests`, { params });
  }

  decideCancelRequest(id: number, approve: boolean, decisionNote?: string): Observable<TontineCancelRequestRow> {
    return this.http.post<TontineCancelRequestRow>(`${this.baseV2}/collection-cancel-requests/${id}/decision`, {
      approve,
      decisionNote: decisionNote || null,
    });
  }

  membershipRequests(status?: string, page = 0, size = 20): Observable<ElyPage<TontineMembershipRequestRow>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http.get<ElyPage<TontineMembershipRequestRow>>(`${this.baseV2}/membership-requests`, { params });
  }

  decideMembershipRequest(
    id: number,
    approve: boolean,
    assignedCommercialUsername?: string,
    decisionNote?: string,
  ): Observable<TontineMembershipRequestRow> {
    return this.http.post<TontineMembershipRequestRow>(`${this.baseV2}/membership-requests/${id}/decision`, {
      approve,
      assignedCommercialUsername: assignedCommercialUsername || null,
      decisionNote: decisionNote || null,
    });
  }

  syncRejections(unresolvedOnly = false, page = 0, size = 20): Observable<ElyPage<TontineSyncRejectionRow>> {
    let params = new HttpParams()
      .set('page', String(page))
      .set('size', String(size))
      .set('unresolvedOnly', String(unresolvedOnly));
    return this.http.get<ElyPage<TontineSyncRejectionRow>>(`${this.baseV2}/sync-rejections`, { params });
  }

  orders(filters: {
    sessionId?: number | null;
    commercial?: string;
    status?: string;
    plannedDate?: string;
    plannedMissing?: boolean;
    search?: string;
    page?: number;
    size?: number;
  } = {}): Observable<ElyPage<TontineOrderRow>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20));
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.status) params = params.set('status', filters.status);
    if (filters.plannedMissing) params = params.set('plannedMissing', 'true');
    else if (filters.plannedDate) params = params.set('plannedDate', filters.plannedDate);
    if (filters.search) params = params.set('search', filters.search);
    return this.http.get<ElyPage<TontineOrderRow>>(`${this.baseV2}/orders`, { params });
  }

  ordersSummary(sessionId?: number | null, commercial?: string): Observable<TontineOrdersSummary> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (commercial) params = params.set('commercial', commercial);
    return this.http.get<TontineOrdersSummary>(`${this.baseV2}/orders/summary`, { params });
  }

  validateOrdersBatch(deliveryIds: number[]): Observable<{ count: number }> {
    return this.http.post<{ count: number }>(`${this.baseV2}/orders/validate-batch`, { deliveryIds });
  }

  markOrderReady(deliveryId: number, stockRequestId?: number | null): Observable<unknown> {
    return this.http.post(`${this.baseV2}/orders/${deliveryId}/ready`, { stockRequestId: stockRequestId ?? null });
  }

  handovers(filters: {
    sessionId?: number | null;
    commercial?: string;
    plannedDate?: string;
    status?: string;
    page?: number;
    size?: number;
  } = {}): Observable<ElyPage<TontineOrderRow>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20));
    if (filters.sessionId) params = params.set('sessionId', String(filters.sessionId));
    if (filters.commercial) params = params.set('commercial', filters.commercial);
    if (filters.plannedDate) params = params.set('plannedDate', filters.plannedDate);
    if (filters.status) params = params.set('status', filters.status);
    return this.http.get<ElyPage<TontineOrderRow>>(`${this.baseV2}/handovers`, { params });
  }

  deliverHandover(deliveryId: number): Observable<unknown> {
    return this.http.post(`${this.baseV2}/handovers/${deliveryId}/deliver`, {});
  }

  orderReceiptPdf(deliveryId: number): Observable<Blob> {
    return this.http.get(`${this.baseV1}/deliveries/${deliveryId}/receipt`, { responseType: 'blob' });
  }

  settings(): Observable<TontineSettingsSnapshot> {
    return this.http.get<TontineSettingsSnapshot>(`${this.baseV2}/settings`);
  }

  updateSettings(body: Partial<TontineSettingsSnapshot>): Observable<TontineSettingsSnapshot> {
    return this.http.put<TontineSettingsSnapshot>(`${this.baseV2}/settings`, body);
  }

  pricing(): Observable<TontineArticlePriceRow[]> {
    return this.http.get<TontineArticlePriceRow[]>(`${this.baseV2}/pricing`);
  }

  savePricing(body: {
    articleId: number;
    unitPrice: number;
    packMode?: string;
    packLabel?: string;
    unitsPerPack?: number | null;
    packPrice?: number | null;
  }): Observable<TontineArticlePriceRow> {
    return this.http.post<TontineArticlePriceRow>(`${this.baseV2}/pricing`, body);
  }

  adminToolApprovals(status?: string, page = 0, size = 20): Observable<ElyPage<TontineAdminToolApprovalRow>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (status) params = params.set('status', status);
    return this.http.get<ElyPage<TontineAdminToolApprovalRow>>(`${this.baseV2}/admin-tools/approvals`, { params });
  }

  requestAdminToolApproval(body: {
    toolType: string;
    scopeLabel: string;
    commercialUsername?: string;
    sessionYear?: number | null;
    previewSummary: string;
    reason: string;
  }): Observable<TontineAdminToolApprovalRow> {
    return this.http.post<TontineAdminToolApprovalRow>(`${this.baseV2}/admin-tools/approvals`, body);
  }

  decideAdminToolApproval(id: number, approve: boolean, decisionNote?: string): Observable<TontineAdminToolApprovalRow> {
    return this.http.post<TontineAdminToolApprovalRow>(`${this.baseV2}/admin-tools/approvals/${id}/decision`, {
      approve,
      decisionNote: decisionNote || null,
    });
  }

  cancelOrder(deliveryId: number): Observable<unknown> {
    return this.http.post(`${this.baseV1}/deliveries/${deliveryId}/cancel`, {});
  }

  cancelDelivered(deliveryId: number, reason: string): Observable<unknown> {
    return this.http.post(`${this.baseV1}/deliveries/${deliveryId}/cancel-delivered`, { reason });
  }

  changePlannedDate(deliveryId: number, plannedDeliveryDate: string): Observable<unknown> {
    return this.http.patch(`${this.baseV1}/deliveries/${deliveryId}/planned-delivery-date`, { plannedDeliveryDate });
  }
}
