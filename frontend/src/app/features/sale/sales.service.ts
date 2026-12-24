import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

export interface SaleListItem {
  id: number;
  reference: string;
  type: string | null;
  channel: string | null;
  status: string | null;
  clientName: string | null;
  commercial: string | null;
  date: string | null;
  totalAmount: number;
  remaining: number;
  pendingWarehouseDelivery: boolean;
}

export interface SaleSummary {
  count: number;
  totalAmount: number;
  remaining: number;
}

export interface SaleSheet {
  id: number;
  reference: string;
  type: string | null;
  channel: string | null;
  status: string | null;
  clientName: string | null;
  commercial: string | null;
  date: string | null;
  totalAmount: number;
  paid: number;
  remaining: number;
  discount: number;
  authenticityCode: string | null;
  pendingWarehouseDelivery: boolean;
  lines: { articleId: number | null; article: string; quantity: number; unitPrice: number; amount: number }[];
  payments: { mode: string; amount: number; reference: string | null }[];
}

export interface SaleDashboard {
  from: string;
  to: string;
  byType: { type: string; count: number; amount: number }[];
  awaitingDelivery: number;
}

export interface PosArticle {
  id: number;
  name: string;
  unitPrice: number;
  availableQuantity: number;
}

export interface PosSaleResult {
  id: number;
  reference: string;
  authenticityCode: string;
  totalAmount: number;
  clientName: string;
  pendingWarehouseDelivery: boolean;
}

export interface CashSession {
  id: number;
  sessionDate: string;
  cashierUsername: string;
  status: 'OPEN' | 'CLOSED';
  openingFloat: number;
  totalReceipts: number;
  totalReversals: number;
  expectedClosing: number;
  countedClosing?: number;
  discrepancy?: number;
  closingNotes?: string;
}

export interface CashRegisterReport {
  sessions: CashSession[];
  netSalesAmount: number;
  openSessionsCount: number;
}

export interface ZReport {
  sessionId: number;
  cashier: string;
  sessionDate: string;
  status: string;
  openingFloat: number;
  cashAmount: number;
  floozAmount: number;
  mixxByYasAmount: number;
  /** Total électronique (Flooz + Mixx by Yas + anciennes saisies Mobile Money). */
  mobileMoneyAmount: number;
  /** « Dont remises » : brut − net, indicateur hors tiroir. */
  discountAmount: number;
  reversals: number;
  expectedClosing: number;
  countedClosing: number | null;
  discrepancy: number | null;
  closingNotes: string | null;
}

@Injectable({ providedIn: 'root' })
export class SalesService {
  private readonly http = inject(HttpClient);
  private readonly sales = `${environment.apiUrl}/api/v2/sales`;
  private readonly cash = `${environment.apiUrl}/api/v2/cash-sales`;
  private readonly register = `${environment.apiUrl}/api/v1/cash-sales-register`;

  list(params: {
    type?: string;
    status?: string;
    page: number;
    size: number;
  }): Observable<ElyPage<SaleListItem>> {
    let httpParams = new HttpParams().set('page', params.page).set('size', params.size);
    if (params.type) {
      httpParams = httpParams.set('type', params.type);
    }
    if (params.status) {
      httpParams = httpParams.set('status', params.status);
    }
    return this.http.get<ElyPage<SaleListItem>>(this.sales, { params: httpParams });
  }

  summary(type?: string, status?: string): Observable<SaleSummary> {
    let httpParams = new HttpParams();
    if (type) {
      httpParams = httpParams.set('type', type);
    }
    if (status) {
      httpParams = httpParams.set('status', status);
    }
    return this.http.get<SaleSummary>(`${this.sales}/summary`, { params: httpParams });
  }

  sheet(id: number): Observable<SaleSheet> {
    return this.http.get<SaleSheet>(`${this.sales}/${id}`);
  }

  dashboard(): Observable<SaleDashboard> {
    return this.http.get<SaleDashboard>(`${this.sales}/dashboard`);
  }

  searchArticles(query: string): Observable<PosArticle[]> {
    return this.http.get<PosArticle[]>(`${this.cash}/articles`, { params: { q: query } });
  }

  sell(body: {
    clientId?: number | null;
    counterCustomerName?: string;
    counterCustomerPhone?: string;
    /** Remise au ticket, répartie au prorata des lignes. Exige ROLE_CASH_SALE_DISCOUNT et un motif. */
    discountAmount?: number;
    discountReason?: string;
    lines: { articleId: number; quantity: number; discountAmount?: number; substitutedFromArticleId?: number | null }[];
    payments: { mode: PaymentMode; amount: number; externalReference?: string }[];
  }): Observable<PosSaleResult> {
    return this.http.post<PosSaleResult>(this.cash, body);
  }

  /** Ventes caisse payées que le magasin doit remettre. */
  pendingDeliveries(page: number, size: number): Observable<ElyPage<PosDelivery>> {
    return this.http.get<ElyPage<PosDelivery>>(`${this.cash}/deliveries`, { params: { page, size } });
  }

  deliver(saleId: number): Observable<PosDelivery> {
    return this.http.post<PosDelivery>(`${this.cash}/${saleId}/deliver`, {});
  }

  settings(): Observable<SaleSettings> {
    return this.http.get<SaleSettings>(`${this.sales}/settings`);
  }

  commercialLimits(): Observable<CommercialLimit[]> {
    return this.http.get<CommercialLimit[]>(`${this.sales}/settings/commercial-limits`);
  }

  saveCommercialLimit(commercial: string, maxOutstanding: number, note: string): Observable<CommercialLimit> {
    return this.http.put<CommercialLimit>(
      `${this.sales}/settings/commercial-limits/${encodeURIComponent(commercial)}`,
      { maxOutstanding, note },
    );
  }

  removeCommercialLimit(commercial: string): Observable<void> {
    return this.http.delete<void>(`${this.sales}/settings/commercial-limits/${encodeURIComponent(commercial)}`);
  }

  currentSession(): Observable<CashSession | null> {
    return new Observable((subscriber) => {
      this.http.get<CashSession>(`${this.register}/current`, { observe: 'response' }).subscribe({
        next: (response) => {
          subscriber.next(response.status === 204 ? null : response.body);
          subscriber.complete();
        },
        error: (err) => subscriber.error(err),
      });
    });
  }

  openSession(openingFloat: number): Observable<CashSession> {
    return this.http.post<CashSession>(`${this.register}/open`, { openingFloat });
  }

  closeSession(sessionId: number, countedClosing: number, closingNotes: string): Observable<CashSession> {
    return this.http.post<CashSession>(`${this.register}/close`, { sessionId, countedClosing, closingNotes });
  }

  report(startDate: string, endDate: string): Observable<CashRegisterReport> {
    return this.http.get<CashRegisterReport>(`${this.register}/report`, {
      params: { startDate, endDate },
    });
  }

  zReport(sessionId: number): Observable<ZReport> {
    return this.http.get<ZReport>(`${this.register}/sessions/${sessionId}/z`);
  }

  zPdf(sessionId: number): Observable<Blob> {
    return this.http.get(`${this.register}/sessions/${sessionId}/z.pdf`, { responseType: 'blob' });
  }

  cancelRequests(status = 'PENDING'): Observable<SaleRequest[]> {
    return this.http.get<SaleRequest[]>(`${this.sales}/inbox/cancel-requests`, { params: { status } });
  }

  customerReturns(status = 'PENDING'): Observable<SaleRequest[]> {
    return this.http.get<SaleRequest[]>(`${this.sales}/inbox/customer-returns`, { params: { status } });
  }

  syncFailures(): Observable<SaleSyncFailure[]> {
    return this.http.get<{ content: SaleSyncFailure[] }>(`${this.sales}/sync-failures`, {
      params: { page: 0, size: 50 },
    }).pipe(map((page) => page.content ?? []));
  }

  decideCancellation(saleId: number, requestId: number, decision: string, note: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/cancel-requests/${requestId}/decision`, { decision, note });
  }

  decideReturn(saleId: number, requestId: number, decision: string, note: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/customer-returns/${requestId}/decision`, { decision, note });
  }

  askCancellation(saleId: number, reason: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/cancel-requests`, { reason });
  }

  /** Échange à l'identique d'articles défectueux (pas de remboursement ni d'avoir). */
  askReturn(saleId: number, body: { reason: string; refundMode?: 'EXCHANGE'; lines: { articleId: number; quantity: number }[] }): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/customer-returns`, body);
  }

  aging(): Observable<SaleAging> {
    return this.http.get<SaleAging>(`${this.sales}/portfolio/aging`);
  }

  lateSales(page: number, size: number): Observable<ElyPage<SaleLateItem>> {
    return this.http.get<ElyPage<SaleLateItem>>(`${this.sales}/late`, { params: { page, size } });
  }

  promises(saleId: number): Observable<RecoveryPromise[]> {
    return this.http.get<RecoveryPromise[]>(`${this.sales}/${saleId}/promises`);
  }

  addPromise(saleId: number, body: { amount: number; promisedOn: string; channel: string; note: string }): Observable<RecoveryPromise> {
    return this.http.post<RecoveryPromise>(`${this.sales}/${saleId}/promises`, body);
  }

  closePromise(saleId: number, promiseId: number, decision: string): Observable<RecoveryPromise> {
    return this.http.post<RecoveryPromise>(`${this.sales}/${saleId}/promises/${promiseId}/outcome`, { decision, note: '' });
  }

  dayClosure(date: string): Observable<SaleDayClosure> {
    return this.http.get<SaleDayClosure>(`${this.sales}/day-closures`, { params: { date } });
  }

  closeDay(date: string, note: string): Observable<SaleDayClosure> {
    return this.http.post<SaleDayClosure>(`${this.sales}/day-closures/${date}/close`, { note });
  }

  dayClosurePdf(date: string): Observable<Blob> {
    return this.http.get(`${this.sales}/day-closures/${date}/pdf`, { responseType: 'blob' });
  }
}

export interface SaleRequest {
  kind: string;
  id: number;
  saleId: number;
  reference: string | null;
  amount: number | null;
  refundMode: string | null;
  reason: string;
  status: string;
  requestedBy: string;
  requestedAt: string;
}

export interface SaleSyncFailure {
  id: number;
  saleReference: string | null;
  commercial: string | null;
  message: string;
  occurredAt: string;
}

export interface SaleAging {
  buckets: { bucket: string; count: number; outstanding: number }[];
  outstanding: number;
  par30: number;
  openPromises: number;
}

export interface SaleLateItem {
  id: number;
  reference: string | null;
  commercial: string | null;
  expectedEnd: string | null;
  daysLate: number;
  remaining: number;
}

export interface RecoveryPromise {
  id: number;
  saleId: number;
  amount: number;
  promisedOn: string;
  channel: string;
  status: string;
  note: string | null;
  createdBy: string;
}

export interface SaleDayClosure {
  date: string;
  status: string;
  checks: { code: string; label: string; blocking: boolean; ok: boolean; detail: string }[];
  salesByType: { type: string | null; count: number; amount: number }[];
  cashAmount: number;
  floozAmount: number;
  mixxByYasAmount: number;
  mobileMoneyAmount: number;
  discountAmount: number;
  /** Chiffre d'affaires marchandises du jour, tous canaux (caisse, crédit, tontine). */
  merchandiseRevenue: number;
  closeDeadline: string;
  pastDeadline: boolean;
  closedBy: string | null;
  waiverNote: string | null;
}

export type PaymentMode = 'CASH' | 'FLOOZ' | 'MIXX_BY_YAS';

export const PAYMENT_MODE_LABELS: Record<PaymentMode, string> = {
  CASH: 'Espèces',
  FLOOZ: 'Flooz',
  MIXX_BY_YAS: 'Mixx by Yas',
};

export interface PosDelivery {
  saleId: number;
  reference: string;
  authenticityCode: string | null;
  customerName: string;
  saleDate: string;
  amount: number;
  lines: string[];
}

export interface SaleSettings {
  distributionOrderOnly: boolean;
  orderStockReservation: 'NONE' | 'WAREHOUSE' | 'COMMERCIAL';
  mixedPaymentAllowed: boolean;
  paymentModes: PaymentMode[];
  discountMaxPercent: number;
  allowBelowCost: boolean;
  customerExchangeEnabled: boolean;
  dayCloseTime: string;
  maxRecoveryDays: number;
}

export interface CommercialLimit {
  commercialUsername: string;
  maxOutstanding: number;
  outstanding: number;
  note: string | null;
  updatedBy: string | null;
  updatedAt: string | null;
}
