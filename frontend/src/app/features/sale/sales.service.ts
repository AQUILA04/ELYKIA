import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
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
  mobileMoneyAmount: number;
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
    discountAmount?: number;
    lines: { articleId: number; quantity: number }[];
    payments: { mode: string; amount: number; externalReference?: string }[];
  }): Observable<PosSaleResult> {
    return this.http.post<PosSaleResult>(this.cash, body);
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

  discountRequests(status = 'PENDING'): Observable<SaleRequest[]> {
    return this.http.get<SaleRequest[]>(`${this.sales}/inbox/discount-requests`, { params: { status } });
  }

  cancelRequests(status = 'PENDING'): Observable<SaleRequest[]> {
    return this.http.get<SaleRequest[]>(`${this.sales}/inbox/cancel-requests`, { params: { status } });
  }

  customerReturns(status = 'PENDING'): Observable<SaleRequest[]> {
    return this.http.get<SaleRequest[]>(`${this.sales}/inbox/customer-returns`, { params: { status } });
  }

  disputes(status = 'OPEN'): Observable<SaleDispute[]> {
    return this.http.get<SaleDispute[]>(`${this.sales}/sync-disputes`, { params: { status } });
  }

  decideDiscount(saleId: number, requestId: number, decision: string, note: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/discount-requests/${requestId}/decision`, { decision, note });
  }

  decideCancellation(saleId: number, requestId: number, decision: string, note: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/cancel-requests/${requestId}/decision`, { decision, note });
  }

  decideReturn(saleId: number, requestId: number, decision: string, note: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/customer-returns/${requestId}/decision`, { decision, note });
  }

  decideDispute(disputeId: number, decision: string, note: string): Observable<SaleDispute> {
    return this.http.post<SaleDispute>(`${this.sales}/sync-disputes/${disputeId}/decision`, { decision, note });
  }

  askDiscount(saleId: number, amount: number, reason: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/discount-requests`, { amount, reason });
  }

  askCancellation(saleId: number, reason: string): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/cancel-requests`, { reason });
  }

  askReturn(saleId: number, body: { reason: string; refundMode: string; lines: { articleId: number; quantity: number }[] }): Observable<SaleRequest> {
    return this.http.post<SaleRequest>(`${this.sales}/${saleId}/customer-returns`, body);
  }

  openDispute(body: { saleReference: string; commercialUsername: string; reason: string }): Observable<SaleDispute> {
    return this.http.post<SaleDispute>(`${this.sales}/sync-disputes`, body);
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

export interface SaleDispute {
  id: number;
  saleReference: string;
  commercial: string | null;
  reason: string;
  status: string;
  openedAt: string;
  decisionNote: string | null;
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
  mobileMoneyAmount: number;
  closedBy: string | null;
  waiverNote: string | null;
}
