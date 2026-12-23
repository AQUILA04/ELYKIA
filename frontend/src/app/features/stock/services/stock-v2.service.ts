import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map, of, switchMap } from 'rxjs';
import { saveDownload } from '../utils/stock-download';
import { environment } from '@env/environment';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { StockAgencyScopeService } from './stock-agency-scope.service';

export interface PositionRow {
  id: number;
  agencyId: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  articleType: string | null;
  onHand: number;
  reserved: number;
  available: number;
  inTransit: number;
  quarantine: number;
  pendingOrdered: number;
  minQuantity: number | null;
  maxQuantity: number | null;
  coverageDays: number | null;
  fifoValue: number;
  stockState: string;
  abcClass: string | null;
  binLocation: string | null;
  frozen: boolean;
  frozenByCountId: number | null;
}

export interface PositionsSummary {
  countsByState: Record<string, number>;
  totalArticles: number;
  totalOnHand: number;
  totalReserved: number;
  totalAvailable: number;
  totalInTransit: number;
  totalQuarantine: number;
  outOfStockCount: number;
  reorderCount: number;
  dormantCount: number;
}

export interface LedgerEntry {
  id: number;
  agencyId: number;
  articleId: number;
  movementType: string;
  quantityDelta: number;
  onHandBefore: number;
  onHandAfter: number;
  reservedBefore: number;
  reservedAfter: number;
  unitCost: number | null;
  totalCost: number | null;
  referenceType: string | null;
  referenceCode: string | null;
  documentType: string | null;
  reasonCode: string | null;
  beneficiary: string | null;
  reason: string | null;
  performedBy: string | null;
  operationDate: string;
  occurredAt: string;
}

export interface LedgerSummary {
  totalEntriesQty: number;
  totalReleasesQty: number;
  totalMovements: number;
  totalEntriesValue: number;
  totalReleasesValue: number;
}

export interface ReplenishmentSuggestion {
  articleId: number;
  articleCode: string | null;
  articleName: string;
  available: number;
  inTransit: number;
  pendingOrdered: number;
  shortage: number;
  reorderPoint: number;
  maxLevel: number;
  suggestedQuantity: number;
  estimatedUnitCost: number;
  estimatedTotal: number;
  reason: string;
  transferHint: string | null;
}

export interface PurchaseOrder {
  id: number;
  reference: string;
  agencyId: number;
  supplier: Supplier;
  status: string;
  orderDate: string;
  expectedDeliveryDate: string | null;
  totalAmount: number;
  notes: string | null;
  createdBy: string | null;
}

export interface Supplier {
  id?: number;
  code?: string;
  name: string;
  contactName?: string;
  phone?: string;
  email?: string;
  address?: string;
  defaultLeadTimeDays?: number;
  paymentTerms?: string;
  active?: boolean;
}

export interface StockCount {
  id: number;
  reference: string;
  agencyId: number;
  countType: string;
  status: string;
  plannedDate: string;
  blindCount: boolean;
  secondCountEnabled: boolean;
  freezePositions: boolean;
  scopeDescription: string | null;
  createdBy: string | null;
}

export interface StockCountLine {
  id: number;
  countId: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  binLocation: string | null;
  systemQuantity: number | null;
  firstCountQuantity: number | null;
  firstCountedBy: string | null;
  secondCountRequired: boolean;
  secondCountQuantity: number | null;
  finalQuantity: number | null;
  discrepancyQuantity: number | null;
  unitCost: number | null;
  discrepancyValue: number | null;
  decision: string | null;
  status: string;
  note: string | null;
}

export interface StockAdjustment {
  id: number;
  reference: string;
  agencyId: number;
  reasonCode: string;
  originType: string;
  status: string;
  totalValue: number;
  notes: string | null;
  createdBy: string | null;
  createdAt: string;
}

export interface StockPeriod {
  id: number;
  agencyId: number;
  periodYear: number;
  periodMonth: number;
  status: string;
  totalValuation: number;
  totalArticles: number;
  closedAt: string | null;
  closedBy: string | null;
}

export interface StockSettings {
  id?: number;
  agencyId?: number | null;
  blindCountDefault: boolean;
  secondCountEnabled: boolean;
  freezeOnCountDefault: boolean;
  toleranceQty: number;
  tolerancePercent: number;
  toleranceAmount: number;
  managerApprovalThreshold: number;
  poManagerApprovalThreshold: number;
  reservationExpiryDays: number;
  defaultLeadTimeDays: number;
  /** Écart de prix (%) au-delà duquel une réception exige un commentaire. */
  priceTolerancePercent?: number;
}

export interface StockReasonCode {
  id?: number;
  code: string;
  label: string;
  direction: string;
  imputable: boolean;
  approvalThreshold?: number | null;
  active: boolean;
}

interface ApiResponse<T> {
  data: T;
}

export interface StockAgency {
  id: number;
  code: string | null;
  name: string;
}

@Injectable({ providedIn: 'root' })
export class StockV2Service {
  private readonly http = inject(HttpClient);
  private readonly agencyScope = inject(StockAgencyScopeService);
  private readonly base = `${environment.apiUrl}/api/v2/stock`;

  private buildParams(obj: Record<string, string | number | boolean | null | undefined>): HttpParams {
    let params = new HttpParams();
    Object.entries(obj).forEach(([k, v]) => {
      if (v !== null && v !== undefined && v !== '') {
        params = params.set(k, String(v));
      }
    });
    return params;
  }

  /** Joint l'agence courante quand l'appelant ne l'a pas déjà choisie. */
  private paramsFor(
    query: Record<string, string | number | boolean | null | undefined>,
  ): Observable<HttpParams> {
    if (query['agencyId'] !== null && query['agencyId'] !== undefined && query['agencyId'] !== '') {
      return of(this.buildParams(query));
    }
    return this.agencyScope.currentAgencyId().pipe(
      map((agencyId) => this.buildParams(agencyId != null ? { ...query, agencyId } : query)),
    );
  }

  getAgencies(): Observable<StockAgency[]> {
    return this.http.get<ApiResponse<StockAgency[]>>(`${this.base}/agencies`).pipe(map((r) => r?.data ?? []));
  }

  getPositions(query: {
    agencyId?: number | null;
    q?: string;
    state?: string;
    bin?: string;
    page?: number;
    size?: number;
    sort?: string;
  }): Observable<ElyPage<PositionRow>> {
    return this.paramsFor(query).pipe(
      switchMap((params) => this.http.get<ApiResponse<ElyPage<PositionRow>>>(`${this.base}/positions`, { params })),
      map((r) => r?.data ?? emptyElyPage<PositionRow>(query.size ?? 20)),
    );
  }

  getPositionsSummary(query: {
    agencyId?: number | null;
    q?: string;
    bin?: string;
  }): Observable<PositionsSummary> {
    return this.paramsFor(query).pipe(
      switchMap((params) => this.http.get<ApiResponse<PositionsSummary>>(`${this.base}/positions/summary`, { params })),
      map((r) => r.data),
    );
  }

  /**
   * Téléchargement authentifié d'un document du stock (PDF, Excel) : le jeton part avec la requête,
   * contrairement à un simple lien. `path` est relatif à `/api/v2/stock`.
   */
  download(
    path: string,
    fallbackName: string,
    query: Record<string, string | number | boolean | null | undefined> = {},
  ): Observable<void> {
    return this.paramsFor(query).pipe(
      switchMap((params) =>
        this.http.get(`${this.base}${path}`, { params, responseType: 'blob', observe: 'response' }),
      ),
      map((response) => saveDownload(response, fallbackName)),
    );
  }

  exportPositions(query: { agencyId?: number | null; q?: string; state?: string; bin?: string }): Observable<void> {
    return this.download('/positions/export', 'stock-magasin.xlsx', { ...query, format: 'xlsx' });
  }

  exportLedger(query: {
    agencyId?: number | null;
    articleId?: number | null;
    q?: string;
    movementType?: string;
    documentType?: string;
    from?: string;
    to?: string;
  }): Observable<void> {
    return this.download('/ledger/export', 'journal-stock.xlsx', { ...query, format: 'xlsx' });
  }

  getArticleStock(articleId: number, agencyId?: number | null): Observable<any> {
    return this.paramsFor({ agencyId }).pipe(
      switchMap((params) => this.http.get<ApiResponse<any>>(`${this.base}/articles/${articleId}/stock`, { params })),
      map((r) => r.data),
    );
  }

  getArticlePositions(articleId: number): Observable<any[]> {
    return this.http
      .get<ApiResponse<any[]>>(`${this.base}/articles/${articleId}/positions`)
      .pipe(map((r) => r?.data ?? []));
  }

  getArticleLots(articleId: number, page = 0, size = 20): Observable<ElyPage<any>> {
    return this.http
      .get<ApiResponse<ElyPage<any>>>(`${this.base}/articles/${articleId}/lots`, {
        params: this.buildParams({ page, size }),
      })
      .pipe(map((r) => r?.data ?? emptyElyPage<any>(size)));
  }

  getLedger(query: {
    agencyId?: number | null;
    articleId?: number | null;
    q?: string;
    movementType?: string;
    documentType?: string;
    from?: string;
    to?: string;
    page?: number;
    size?: number;
  }): Observable<ElyPage<LedgerEntry>> {
    return this.paramsFor(query).pipe(
      switchMap((params) => this.http.get<ApiResponse<ElyPage<LedgerEntry>>>(`${this.base}/ledger`, { params })),
      map((r) => r?.data ?? emptyElyPage<LedgerEntry>(query.size ?? 20)),
    );
  }

  getLedgerSummary(query: {
    agencyId?: number | null;
    articleId?: number | null;
    q?: string;
    movementType?: string;
    documentType?: string;
    from?: string;
    to?: string;
  }): Observable<LedgerSummary> {
    return this.paramsFor(query).pipe(
      switchMap((params) => this.http.get<ApiResponse<LedgerSummary>>(`${this.base}/ledger/summary`, { params })),
      map((r) => r.data),
    );
  }

  getSuggestions(query: { agencyId?: number | null; reason?: string; page?: number; size?: number }): Observable<ElyPage<ReplenishmentSuggestion>> {
    return this.paramsFor(query).pipe(
      switchMap((params) =>
        this.http.get<ApiResponse<ElyPage<ReplenishmentSuggestion>>>(`${this.base}/replenishment/suggestions`, { params }),
      ),
      map((r) => r?.data ?? emptyElyPage<ReplenishmentSuggestion>(query.size ?? 20)),
    );
  }

  getSuggestionsSummary(agencyId?: number | null): Observable<any> {
    return this.paramsFor({ agencyId }).pipe(
      switchMap((params) =>
        this.http.get<ApiResponse<any>>(`${this.base}/replenishment/suggestions/summary`, { params }),
      ),
      map((r) => r.data),
    );
  }

  getPurchaseOrders(query: {
    agencyId?: number | null;
    status?: string;
    q?: string;
    page?: number;
    size?: number;
  }): Observable<ElyPage<PurchaseOrder>> {
    return this.paramsFor(query).pipe(
      switchMap((params) =>
        this.http.get<ApiResponse<ElyPage<PurchaseOrder>>>(`${this.base}/purchase-orders`, { params }),
      ),
      map((r) => r?.data ?? emptyElyPage<PurchaseOrder>(query.size ?? 20)),
    );
  }

  getPurchaseOrderKpis(): Observable<any> {
    return this.paramsFor({}).pipe(
      switchMap((params) => this.http.get<ApiResponse<any>>(`${this.base}/purchase-orders/kpis`, { params })),
      map((r) => r.data),
    );
  }

  transitionPurchaseOrder(id: number, action: string): Observable<PurchaseOrder> {
    return this.http.post<ApiResponse<PurchaseOrder>>(`${this.base}/purchase-orders/${id}/${action}`, {}).pipe(map((r) => r.data));
  }

  getCounts(query: {
    agencyId?: number | null;
    status?: string;
    type?: string;
    page?: number;
    size?: number;
  }): Observable<ElyPage<StockCount>> {
    return this.paramsFor(query).pipe(
      switchMap((params) => this.http.get<ApiResponse<ElyPage<StockCount>>>(`${this.base}/counts`, { params })),
      map((r) => r?.data ?? emptyElyPage<StockCount>(query.size ?? 20)),
    );
  }

  createCount(payload: Record<string, unknown>): Observable<StockCount> {
    return this.http.post<ApiResponse<StockCount>>(`${this.base}/counts`, payload).pipe(map((r) => r.data));
  }

  countAction(id: number, action: string): Observable<StockCount> {
    return this.http.post<ApiResponse<StockCount>>(`${this.base}/counts/${id}/${action}`, {}).pipe(map((r) => r.data));
  }

  getCountLines(id: number, query: { status?: string; bin?: string; page?: number; size?: number }): Observable<ElyPage<StockCountLine>> {
    return this.http
      .get<ApiResponse<ElyPage<StockCountLine>>>(`${this.base}/counts/${id}/lines`, { params: this.buildParams(query) })
      .pipe(map((r) => r?.data ?? emptyElyPage<StockCountLine>(query.size ?? 50)));
  }

  recordLineCount(countId: number, lineId: number, round: number, quantity: number, note?: string): Observable<StockCountLine> {
    return this.http
      .put<ApiResponse<StockCountLine>>(`${this.base}/counts/${countId}/lines/${lineId}/count`, { round, quantity, note })
      .pipe(map((r) => r.data));
  }

  getCountDiscrepancies(id: number, query: { page?: number; size?: number; sort?: string }): Observable<ElyPage<StockCountLine>> {
    return this.http
      .get<ApiResponse<ElyPage<StockCountLine>>>(`${this.base}/counts/${id}/discrepancies`, { params: this.buildParams(query) })
      .pipe(map((r) => r?.data ?? emptyElyPage<StockCountLine>(query.size ?? 50)));
  }

  /** Décision sur un écart hors tolérance : ACCEPT, RECOUNT ou IMPUTE_STOREKEEPER (motif obligatoire). */
  decideCountLine(
    countId: number,
    lineId: number,
    decision: 'ACCEPT' | 'RECOUNT' | 'IMPUTE_STOREKEEPER',
    reason: string,
    imputeUsername?: string | null,
  ): Observable<StockCountLine> {
    return this.http
      .put<ApiResponse<StockCountLine>>(`${this.base}/counts/${countId}/lines/${lineId}/decision`, {
        decision,
        reason,
        imputeUsername: imputeUsername || null,
      })
      .pipe(map((r) => r.data));
  }

  getCountSummary(id: number): Observable<any> {
    return this.http.get<ApiResponse<any>>(`${this.base}/counts/${id}/summary`).pipe(map((r) => r.data));
  }

  getAdjustments(query: {
    agencyId?: number | null;
    status?: string;
    reasonCode?: string;
    page?: number;
    size?: number;
  }): Observable<ElyPage<StockAdjustment>> {
    return this.paramsFor(query).pipe(
      switchMap((params) =>
        this.http.get<ApiResponse<ElyPage<StockAdjustment>>>(`${this.base}/adjustments`, { params }),
      ),
      map((r) => r?.data ?? emptyElyPage<StockAdjustment>(query.size ?? 20)),
    );
  }

  getAdjustmentKpis(): Observable<any> {
    return this.paramsFor({}).pipe(
      switchMap((params) => this.http.get<ApiResponse<any>>(`${this.base}/adjustments/kpis`, { params })),
      map((r) => r.data),
    );
  }

  createAdjustment(payload: Record<string, unknown>): Observable<StockAdjustment> {
    return this.http.post<ApiResponse<StockAdjustment>>(`${this.base}/adjustments`, payload).pipe(map((r) => r.data));
  }

  adjustmentAction(id: number, action: string, body: Record<string, unknown> = {}): Observable<StockAdjustment> {
    return this.http.post<ApiResponse<StockAdjustment>>(`${this.base}/adjustments/${id}/${action}`, body).pipe(map((r) => r.data));
  }

  getPeriods(page = 0, size = 20): Observable<ElyPage<StockPeriod>> {
    return this.paramsFor({ page, size }).pipe(
      switchMap((params) => this.http.get<ApiResponse<ElyPage<StockPeriod>>>(`${this.base}/periods`, { params })),
      map((r) => r?.data ?? emptyElyPage<StockPeriod>(size)),
    );
  }

  ensureCurrentPeriod(): Observable<StockPeriod> {
    return this.paramsFor({}).pipe(
      switchMap((params) =>
        this.http.post<ApiResponse<StockPeriod>>(`${this.base}/periods/current`, {}, { params }),
      ),
      map((r) => r.data),
    );
  }

  getPeriodChecklist(id: number): Observable<any[]> {
    return this.http.get<ApiResponse<any[]>>(`${this.base}/periods/${id}/checklist`).pipe(map((r) => r?.data ?? []));
  }

  periodAction(id: number, action: string, body: Record<string, unknown> = {}): Observable<StockPeriod> {
    return this.http.post<ApiResponse<StockPeriod>>(`${this.base}/periods/${id}/${action}`, body).pipe(map((r) => r.data));
  }

  getSettings(): Observable<StockSettings> {
    return this.http.get<ApiResponse<StockSettings>>(`${this.base}/settings`).pipe(map((r) => r.data));
  }

  saveSettings(payload: StockSettings): Observable<StockSettings> {
    return this.http.put<ApiResponse<StockSettings>>(`${this.base}/settings`, payload).pipe(map((r) => r.data));
  }

  getReasonCodes(activeOnly = false): Observable<StockReasonCode[]> {
    return this.http
      .get<ApiResponse<StockReasonCode[]>>(`${this.base}/reason-codes`, { params: this.buildParams({ activeOnly }) })
      .pipe(map((r) => r?.data ?? []));
  }

  saveReasonCode(payload: StockReasonCode): Observable<StockReasonCode> {
    return this.http.post<ApiResponse<StockReasonCode>>(`${this.base}/reason-codes`, payload).pipe(map((r) => r.data));
  }

  getSuppliers(q = '', page = 0, size = 20): Observable<ElyPage<Supplier>> {
    return this.http
      .get<ApiResponse<ElyPage<Supplier>>>(`${this.base}/suppliers`, { params: this.buildParams({ q, page, size }) })
      .pipe(map((r) => r?.data ?? emptyElyPage<Supplier>(size)));
  }

  saveSupplier(payload: Supplier): Observable<Supplier> {
    return this.http.post<ApiResponse<Supplier>>(`${this.base}/suppliers`, payload).pipe(map((r) => r.data));
  }
}
