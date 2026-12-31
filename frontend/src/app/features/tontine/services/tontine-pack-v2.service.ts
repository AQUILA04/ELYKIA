import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

interface ApiEnvelope<T> {
  data: T;
  message?: string;
}

export type TontinePackStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED_TO_ENROLLMENT' | 'ARCHIVED';
export type TontinePackProgressStatus = 'ON_TRACK' | 'BEHIND' | 'PACK_REACHED';

export interface TontinePackItemView {
  id: number;
  articleId: number;
  articleName: string;
  salePackMode: string;
  packLabel?: string | null;
  unitsPerPack: number;
  quantity: number;
  tontineUnitPrice: number;
  retailLineAmount: number;
  allocatedLineAmount: number;
  estimatedUnitCost?: number | null;
  slotLabel?: string | null;
  defaultArticleId?: number | null;
  customizable?: boolean;
  variants?: TontinePackVariantView[];
}

export interface TontinePackVariantView {
  articleId: number;
  articleName: string;
  sortOrder: number;
}

export interface TontineControlRow {
  memberId: number;
  clientName: string | null;
  commercialUsername: string | null;
  enrolledBy: string | null;
  registrationDate: string | null;
  status: string;
  late: boolean;
  confirmationDelayHours: number | null;
  rejectedReason: string | null;
  carnetGaps: number;
  packCount: number;
}

export interface TontineControlReport {
  pending: number;
  acknowledged: number;
  rejected: number;
  late: number;
  averageConfirmationDelayHours: number | null;
  packsPerMember: Record<string, number>;
  rows: TontineControlRow[];
}

export interface TontinePackLife {
  packId: number;
  name: string;
  history: Array<{ action: string; actor: string; occurredAt: string; reason: string | null }>;
  editions: Array<{ packId: number; sessionId: number; name: string; status: string; enrolledCount: number; quota: number | null }>;
}

export interface TontinePackView {
  id: number;
  tontineSessionId: number;
  code: string;
  name: string;
  description?: string | null;
  imageObjectKey?: string | null;
  scopeAllAgencies: boolean;
  agencyIds: number[];
  retailValue: number;
  packPrice: number;
  discountAmount: number;
  discountPercent: number;
  associatedDailyStake: number;
  estimatedCost?: number | null;
  estimatedMargin?: number | null;
  quota?: number | null;
  enrolledCount: number;
  status: TontinePackStatus;
  publishedAt?: string | null;
  publishedBy?: string | null;
  closeReason?: string | null;
  items: TontinePackItemView[];
  catalogPackId?: number | null;
  catalogPackVersionId?: number | null;
  enrollmentStartDate?: string | null;
  enrollmentEndDate?: string | null;
  proposedDailyStake?: number | null;
}

/** Conditions d'une offre d'édition ; la composition vient du pack du catalogue. */
export interface SaveTontineOfferRequest {
  tontineSessionId: number;
  catalogPackId: number;
  packPrice: number;
  associatedDailyStake?: number | null;
  scopeAllAgencies: boolean;
  agencyIds?: number[];
  quota?: number | null;
  enrollmentStartDate?: string | null;
  enrollmentEndDate?: string | null;
}

export interface TontineOfferPreview {
  catalogPackId: number;
  code: string;
  name: string;
  versionNumber: number;
  retailValue: number;
  proposedDailyStake?: number | null;
  lines: Array<{
    articleName: string;
    quantity: number;
    unitPrice: number;
    lineAmount: number;
    slotLabel?: string | null;
    variants?: Array<{ articleName: string; unitPrice: number; samePrice: boolean }>;
  }>;
}

export interface TontineCarryOverResult {
  created: TontinePackView[];
  skipped: Array<{ code: string; name: string; reason: string }>;
}

/** @deprecated composition libre, remplacée par {@link SaveTontineOfferRequest}. */
export interface SaveTontinePackRequest {
  tontineSessionId: number;
  code: string;
  name: string;
  description?: string | null;
  scopeAllAgencies: boolean;
  agencyIds?: number[];
  packPrice: number;
  quota?: number | null;
  items: Array<{ articleId: number; quantity: number; salePackMode?: string; unitsPerPack?: number }>;
}

export interface TontineMemberProgressRow {
  memberId: number;
  clientId: number;
  clientName: string;
  clientPhone?: string | null;
  commercialUsername?: string | null;
  packId: number;
  packCode: string;
  packName: string;
  packPrice: number;
  availableContribution: number;
  projectedBalance: number;
  shortfall: number;
  progressPercent: number;
  status: TontinePackProgressStatus;
}

export interface TontineNeedArticleRow {
  snapshotDate: string;
  sessionId: number;
  agencyId?: number | null;
  articleId: number;
  articleName: string;
  maxQty: number;
  probableQty: number;
  warehouseAvailable: number;
  commercialTontineStock: number;
  pendingPoQty: number;
  toBuyQty: number;
}

export interface TontinePackBreakdownRow {
  packId: number;
  code: string;
  name: string;
  status: TontinePackStatus;
  enrolledCount: number;
  quota?: number | null;
  packPrice: number;
  retailValue: number;
  totalCommittedRevenue: number;
  totalDiscountGranted: number;
  estimatedTotalMargin?: number | null;
}

export interface TontinePackDashboardView {
  sessionId?: number | null;
  totalPacks: number;
  publishedPacks: number;
  packEnrolledMembers: number;
  freeFormulaMembers: number;
  reachedCount: number;
  onTrackCount: number;
  behindCount: number;
  totalPackCommittedRevenue: number;
  totalDiscountGranted: number;
  estimatedTotalMargin?: number | null;
  packs: TontinePackBreakdownRow[];
}

export interface TontineMemberPackView {
  packId: number;
  packName: string | null;
  dailyStake: number;
  startDate: string;
  slots?: TontinePackSlotView[];
  /** Faux dès qu'une commande existe : les choix restent visibles. */
  editable?: boolean;
}

/** Composition effective d'un poste d'un pack suivi ou demandé. */
export interface TontinePackSlotView {
  packItemId: number;
  slotLabel: string;
  quantity: number;
  articleId: number;
  articleName: string;
  defaultArticleId: number;
  defaultArticleName: string;
  customized: boolean;
  customizable: boolean;
  variants: TontinePackVariantView[];
}

export interface TontinePackChange {
  memberName?: string | null;
  oldPackName?: string | null;
  newPackName?: string | null;
  id: number;
  tontineMemberId: number;
  oldPackId: number | null;
  newPackId: number | null;
  reason: string | null;
  status: 'APPLIED' | 'PENDING_APPROVAL' | 'PENDING_REGULARIZATION' | 'REJECTED';
  requestedBy: string | null;
  occurredAt: string;
  regularizationAmount: number | null;
}

export interface TontinePackSubstitution {
  memberName?: string | null;
  originalArticleName?: string | null;
  replacementArticleName?: string | null;
  id: number;
  deliveryId: number;
  originalArticleId: number;
  replacementArticleId: number;
  quantity: number;
  reason: string | null;
  status: string;
  requestedBy: string | null;
}

export interface TontineHandoverPreview {
  packName: string | null;
  packPrice: number;
  availableContribution: number;
  surplusAmount: number;
  topupRequired: number;
  surplusPayoutMode: string;
  packs: Array<{ packId: number; packName: string; packPrice: number; ownBalance: number; receivedFromOthers: number; missing: number }>;
}

@Injectable({ providedIn: 'root' })
export class TontinePackV2Service {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/api/v2/tontine/packs`;

  private get<T>(path: string): Observable<T> {
    return this.http.get<ApiEnvelope<T>>(`${this.baseUrl}/${path}`).pipe(map((r) => r.data));
  }

  private post<T>(path: string, body: unknown): Observable<T> {
    return this.http.post<ApiEnvelope<T>>(`${this.baseUrl}/${path}`, body).pipe(map((r) => r.data));
  }

  memberPackList(memberId: number): Observable<TontineMemberPackView[]> {
    return this.get(`members/${memberId}/packs`);
  }

  updateChoices(
    memberId: number,
    packId: number,
    choices: Array<{ packItemId: number; articleId: number }>,
  ): Observable<TontinePackSlotView[]> {
    return this.http
      .put<ApiEnvelope<TontinePackSlotView[]>>(`${this.baseUrl}/members/${memberId}/packs/${packId}/choices`, {
        choices: choices.map((c) => ({ packId, ...c })),
      })
      .pipe(map((r) => r.data ?? []));
  }

  memberHistory(memberId: number): Observable<TontinePackChange[]> {
    return this.get(`members/${memberId}/history`);
  }

  changePack(memberId: number, newPackId: number | null, reason: string): Observable<TontinePackChange> {
    return this.post(`members/${memberId}/change`, { newPackId, reason });
  }

  pendingChanges(): Observable<TontinePackChange[]> {
    return this.get('changes/pending');
  }

  decideChange(historyId: number, approve: boolean): Observable<unknown> {
    return this.post(`changes/${historyId}/decide`, { approve });
  }

  regularizeChange(historyId: number, amount: number, reference: string): Observable<unknown> {
    return this.post(`changes/${historyId}/regularize`, { amount, reference });
  }

  handoverPreview(memberId: number): Observable<TontineHandoverPreview> {
    return this.get(`members/${memberId}/handover-preview`);
  }

  requestSubstitution(
    deliveryId: number,
    body: { originalArticleId: number; replacementArticleId: number; quantity: number; reason: string },
  ): Observable<unknown> {
    return this.post(`deliveries/${deliveryId}/substitutions`, body);
  }

  pendingSubstitutions(): Observable<TontinePackSubstitution[]> {
    return this.get('substitutions/pending');
  }

  decideSubstitution(id: number, approve: boolean): Observable<unknown> {
    return this.post(`substitutions/${id}/decide`, { approve });
  }

  listPacks(sessionId?: number | null, status?: TontinePackStatus | null, page = 0, size = 20): Observable<ElyPage<TontinePackView>> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size));
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (status) params = params.set('status', status);
    return this.http.get<ApiEnvelope<ElyPage<TontinePackView>>>(this.baseUrl, { params }).pipe(map((r) => r.data));
  }

  memberPacks(memberId: number): Observable<TontineMemberPackView[]> {
    return this.http
      .get<ApiEnvelope<TontineMemberPackView[]>>(`${this.baseUrl}/members/${memberId}/packs`)
      .pipe(map((r) => r.data ?? []));
  }

  listPublished(sessionId?: number | null, agencyId?: number | null): Observable<TontinePackView[]> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (agencyId) params = params.set('agencyId', String(agencyId));
    return this.http.get<ApiEnvelope<TontinePackView[]>>(`${this.baseUrl}/published`, { params }).pipe(map((r) => r.data ?? []));
  }

  previewOffer(catalogPackId: number, packPrice?: number | null, agencyId?: number | null): Observable<TontineOfferPreview> {
    let params = new HttpParams().set('catalogPackId', String(catalogPackId));
    if (packPrice) params = params.set('packPrice', String(packPrice));
    if (agencyId) params = params.set('agencyId', String(agencyId));
    return this.http.get<ApiEnvelope<TontineOfferPreview>>(`${this.baseUrl}/offers/preview`, { params }).pipe(map((r) => r.data));
  }

  createOffer(req: SaveTontineOfferRequest): Observable<TontinePackView> {
    return this.http.post<ApiEnvelope<TontinePackView>>(`${this.baseUrl}/offers`, req).pipe(map((r) => r.data));
  }

  updateOffer(id: number, req: SaveTontineOfferRequest): Observable<TontinePackView> {
    return this.http.put<ApiEnvelope<TontinePackView>>(`${this.baseUrl}/offers/${id}`, req).pipe(map((r) => r.data));
  }

  carryOverOffers(sourceSessionId: number, targetSessionId: number): Observable<TontineCarryOverResult> {
    return this.http
      .post<ApiEnvelope<TontineCarryOverResult>>(`${this.baseUrl}/offers/carry-over`, { sourceSessionId, targetSessionId })
      .pipe(map((r) => r.data));
  }

  /** @deprecated utiliser {@link createOffer}. */
  createPack(req: SaveTontinePackRequest): Observable<TontinePackView> {
    return this.http.post<ApiEnvelope<TontinePackView>>(this.baseUrl, req).pipe(map((r) => r.data));
  }

  publishPack(id: number): Observable<TontinePackView> {
    return this.http.post<ApiEnvelope<TontinePackView>>(`${this.baseUrl}/${id}/publish`, {}).pipe(map((r) => r.data));
  }

  closePack(id: number, reason: string): Observable<TontinePackView> {
    return this.http.post<ApiEnvelope<TontinePackView>>(`${this.baseUrl}/${id}/close`, { reason }).pipe(map((r) => r.data));
  }

  /** @deprecated utiliser {@link carryOverOffers}. */
  duplicatePack(id: number): Observable<TontinePackView> {
    return this.http.post<ApiEnvelope<TontinePackView>>(`${this.baseUrl}/${id}/duplicate`, {}).pipe(map((r) => r.data));
  }

  deletePack(id: number): Observable<boolean> {
    return this.http.delete<ApiEnvelope<boolean>>(`${this.baseUrl}/${id}`).pipe(map((r) => Boolean(r.data)));
  }

  listTracking(sessionId?: number | null, commercialUsername?: string | null, packId?: number | null): Observable<TontineMemberProgressRow[]> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (commercialUsername) params = params.set('commercialUsername', commercialUsername);
    if (packId) params = params.set('packId', String(packId));
    return this.http.get<ApiEnvelope<TontineMemberProgressRow[]>>(`${this.baseUrl}/tracking`, { params }).pipe(map((r) => r.data ?? []));
  }

  listNeeds(sessionId?: number | null, agencyId?: number | null): Observable<TontineNeedArticleRow[]> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (agencyId) params = params.set('agencyId', String(agencyId));
    return this.http.get<ApiEnvelope<TontineNeedArticleRow[]>>(`${this.baseUrl}/needs`, { params }).pipe(map((r) => r.data ?? []));
  }

  refreshNeeds(sessionId?: number | null, agencyId?: number | null): Observable<TontineNeedArticleRow[]> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    if (agencyId) params = params.set('agencyId', String(agencyId));
    return this.http.post<ApiEnvelope<TontineNeedArticleRow[]>>(`${this.baseUrl}/needs/refresh`, {}, { params }).pipe(map((r) => r.data ?? []));
  }

  getControlReport(sessionId: number): Observable<TontineControlReport> {
    const params = new HttpParams().set('sessionId', String(sessionId));
    return this.http
      .get<ApiEnvelope<TontineControlReport>>(`${this.baseUrl}/reports/control`, { params })
      .pipe(map((r) => r.data));
  }

  getPackLife(packId: number): Observable<TontinePackLife> {
    return this.http.get<ApiEnvelope<TontinePackLife>>(`${this.baseUrl}/${packId}/life`).pipe(map((r) => r.data));
  }

  getDashboard(sessionId?: number | null): Observable<TontinePackDashboardView> {
    let params = new HttpParams();
    if (sessionId) params = params.set('sessionId', String(sessionId));
    return this.http.get<ApiEnvelope<TontinePackDashboardView>>(`${this.baseUrl}/dashboard`, { params }).pipe(map((r) => r.data));
  }
}
