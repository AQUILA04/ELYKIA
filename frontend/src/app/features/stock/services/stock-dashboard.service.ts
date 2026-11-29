import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';

interface ApiResponse<T> {
  data: T;
}

export type DashboardPeriod = 'TODAY' | 'WEEK' | 'MONTH' | 'YEAR';

export interface AwaitedOrder {
  id: number;
  reference: string;
  supplierName: string | null;
  orderDate: string | null;
  status: string | null;
}

export interface DashboardAttention {
  outOfStock: number;
  reorder: number;
  dormant: number;
  quarantineUnits: number;
  receptionsToValidate: number;
  awaitedOrders: number;
  nextOrders: AwaitedOrder[];
  pendingOrderedValue: number;
  transfersInTransit: number;
  transferUnitsInTransit: number;
  openCounts: number;
  adjustmentsToApprove: number;
  adjustmentsValue: number;
  previousMonthClosed: boolean;
  previousMonth: string;
}

export interface DashboardLocation {
  available: number;
  reserved: number;
  inTransit: number;
  quarantine: number;
  warehouseValue: number;
  inTransitValue: number;
}

export interface MonthFlow {
  month: string;
  entries: number;
  releases: number;
}

export interface PeriodFlow {
  period: DashboardPeriod;
  from: string;
  to: string;
  entriesQty: number;
  releasesQty: number;
  entriesValue: number;
  releasesValue: number;
  movements: number;
}

export interface AgencyRow {
  agencyId: number;
  agencyName: string;
  warehouseValue: number;
  articles: number;
  onHand: number;
  outOfStock: number;
  reorder: number;
  quarantine: number;
  previousMonthClosed: boolean;
}

export interface StockDashboard {
  agencyId: number | null;
  agencyName: string | null;
  today: string;
  attention: DashboardAttention;
  location: DashboardLocation;
  periodFlow: PeriodFlow;
  months: MonthFlow[];
  agencies: AgencyRow[];
}

@Injectable({ providedIn: 'root' })
export class StockDashboardService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v2/stock/dashboard`;

  dashboard(period: DashboardPeriod, agencyId: number | null): Observable<StockDashboard> {
    let params = new HttpParams().set('period', period);
    if (agencyId) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http.get<ApiResponse<StockDashboard>>(this.base, { params }).pipe(map((r) => r.data));
  }
}
