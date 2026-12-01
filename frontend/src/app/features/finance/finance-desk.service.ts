import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

export interface CommercialDayRow {
  commercialUsername: string;
  businessDate: string;
  state: string;
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
}

export interface CommercialDaySummary {
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
  unsettledDays: number;
  settledDays: number;
}

export interface CommercialDayDetail {
  day: CommercialDayRow;
  entries: { category: string; amount: number; sourceType: string; sourceId: string; businessDate: string }[];
}

export interface OpenCommercial {
  commercialUsername: string;
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
}

export interface DepositDayRemaining {
  businessDate: string;
  state: string;
  credit: number;
  tontine: number;
  adhesion: number;
  fieldControl: number;
  remaining: number;
}

export interface DepositAllocation {
  businessDate: string;
  category: string;
  amount: number;
}

export interface DepositPreview {
  commercialUsername: string;
  expected: number;
  counted: number;
  surplusAmount: number;
  days: DepositDayRemaining[];
  proposed: DepositAllocation[];
}

export interface FinanceDeposit {
  id: number;
  receiptNumber: string;
  authenticityCode: string;
  commercialUsername: string;
  businessDate: string;
  receivedAt: string;
  receivedBy: string;
  status: string;
  amount: number;
  surplusAmount: number;
  cancellationReason: string | null;
}

export interface FinanceDepositDetail {
  deposit: FinanceDeposit;
  payments: { mode: string; amount: number; reference: string | null }[];
  bills: { faceValue: number; kind: string; quantity: number; amount: number }[];
  allocations: DepositAllocation[];
}

export interface DepositVerification {
  authentic: boolean;
  message: string;
  deposit: FinanceDepositDetail | null;
}

export interface ReceiveDepositPayload {
  commercialUsername: string;
  idempotencyKey: string;
  bills: { faceValue: number; kind: string; quantity: number }[];
  mobilePayments: { mode: string; amount: number; reference: string }[];
  allocations: DepositAllocation[];
}

@Injectable({ providedIn: 'root' })
export class FinanceDeskService {
  private readonly http = inject(HttpClient);
  private readonly days = `${environment.apiUrl}/api/v2/finance/commercial-days`;
  private readonly deposits = `${environment.apiUrl}/api/v2/finance/deposits`;

  listDays(date: string, page: number, size: number): Observable<ElyPage<CommercialDayRow>> {
    const params = new HttpParams().set('date', date).set('page', page).set('size', size);
    return this.http.get<ElyPage<CommercialDayRow>>(this.days, { params });
  }

  daySummary(date: string): Observable<CommercialDaySummary> {
    return this.http.get<CommercialDaySummary>(`${this.days}/summary`, { params: { date } });
  }

  day(username: string, date: string): Observable<CommercialDayDetail> {
    return this.http.get<CommercialDayDetail>(`${this.days}/${encodeURIComponent(username)}/${date}`);
  }

  openCommercials(): Observable<OpenCommercial[]> {
    return this.http.get<OpenCommercial[]>(`${this.deposits}/open-commercials`);
  }

  preview(payload: ReceiveDepositPayload): Observable<DepositPreview> {
    return this.http.post<DepositPreview>(`${this.deposits}/preview`, payload);
  }

  receive(payload: ReceiveDepositPayload): Observable<FinanceDepositDetail> {
    return this.http.post<FinanceDepositDetail>(this.deposits, payload);
  }

  listDeposits(date: string | null, page: number, size: number): Observable<ElyPage<FinanceDeposit>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (date) {
      params = params.set('date', date);
    }
    return this.http.get<ElyPage<FinanceDeposit>>(this.deposits, { params });
  }

  deposit(id: number): Observable<FinanceDepositDetail> {
    return this.http.get<FinanceDepositDetail>(`${this.deposits}/${id}`);
  }

  receiptPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.deposits}/${id}/receipt.pdf`, { responseType: 'blob' });
  }

  cancel(id: number, reason: string): Observable<FinanceDepositDetail> {
    return this.http.post<FinanceDepositDetail>(`${this.deposits}/${id}/cancellations`, { reason });
  }

  verify(code: string): Observable<DepositVerification> {
    return this.http.get<DepositVerification>(`${this.deposits}/verify`, { params: { code } });
  }
}

export function fcfa(value: number | null | undefined): string {
  return `${new Intl.NumberFormat('fr-FR').format(Math.round(value ?? 0))} F`;
}

export function apiMessage(error: unknown, fallback: string): string {
  const body = (error as { error?: { message?: string } | string })?.error;
  if (typeof body === 'string' && body.trim()) {
    return body;
  }
  if (body && typeof body === 'object' && body.message) {
    return body.message;
  }
  return fallback;
}

export const CATEGORY_LABEL: Record<string, string> = {
  CREDIT: 'Crédit',
  TONTINE: 'Tontine',
  ADHESION: 'Adhésions',
  FIELD_CONTROL: 'Contrôle terrain',
};

export const DENOMINATIONS: { faceValue: number; kind: 'BILL' | 'COIN'; label: string; image: string }[] = [
  { faceValue: 10000, kind: 'BILL', label: '10 000', image: 'assets/images/money/b10000.jpg' },
  { faceValue: 5000, kind: 'BILL', label: '5 000', image: 'assets/images/money/b5000.jpg' },
  { faceValue: 2000, kind: 'BILL', label: '2 000', image: 'assets/images/money/b2000.jpg' },
  { faceValue: 1000, kind: 'BILL', label: '1 000', image: 'assets/images/money/b1000.jpg' },
  { faceValue: 500, kind: 'BILL', label: '500', image: 'assets/images/money/b500.jpg' },
  { faceValue: 500, kind: 'COIN', label: '500', image: 'assets/images/money/p500.jpg' },
  { faceValue: 250, kind: 'COIN', label: '250', image: 'assets/images/money/p250.jpg' },
  { faceValue: 200, kind: 'COIN', label: '200', image: 'assets/images/money/p200.jpg' },
  { faceValue: 100, kind: 'COIN', label: '100', image: 'assets/images/money/p100.jpg' },
  { faceValue: 50, kind: 'COIN', label: '50', image: 'assets/images/money/p50.jpg' },
  { faceValue: 25, kind: 'COIN', label: '25', image: 'assets/images/money/p25.jpg' },
];
