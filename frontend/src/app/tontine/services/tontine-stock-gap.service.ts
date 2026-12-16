import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from 'src/environments/environment';
import { TokenStorageService } from 'src/app/shared/service/token-storage.service';
import { ApiResponse } from '../types/tontine.types';

export const TONTINE_WAREHOUSE_GAP_ROLE = 'ROLE_TONTINE_WAREHOUSE_GAP';
export const ORDER_STOCK_REQUEST_ROLE = 'ROLE_ORDER_STOCK_REQUEST';

export interface StockGapLine {
  commercial: string;
  articleId: number;
  articleName: string;
  need: number;
  available: number;
  promisedBefore: number;
  pending: number;
  validated: number;
  gap: number;
  requestable: number;
  warehouseAvailable: number;
  warehouseStockout?: boolean;
}

export interface OpenStockRequest {
  id: number;
  reference: string;
  status: string;
  requestDate: string | null;
  ageDays: number;
  stale: boolean;
}

export interface StockGapReport {
  date: string | null;
  unplanned: boolean;
  commercial: string | null;
  statuses: string[];
  year: number;
  truncated: boolean;
  totalGap: number;
  totalRequestable: number;
  lines: StockGapLine[];
  openRequests: OpenStockRequest[];
  openRequestMessage: string;
}

export interface WarehouseGapLine {
  articleId: number;
  articleName: string;
  quantity: number;
  warehouseAvailable: number;
  shortage: number;
}

export interface WarehouseGapReport {
  date: string | null;
  unplanned: boolean;
  statuses: string[];
  truncated: boolean;
  requested: WarehouseGapLine[];
  preventive: WarehouseGapLine[];
}

export interface StockGapCreated {
  id: number;
  reference: string;
  commercial: string;
  articles: number;
  units: number;
}

export interface ShortMemberArticle {
  articleId: number;
  name: string;
  orderedQuantity: number;
  missingQuantity: number;
}

export interface ShortMemberOrder {
  deliveryId: number;
  reference: string;
  memberId: number;
  memberName: string;
  commercial: string;
  status: string;
  plannedDate: string | null;
  missingArticleCount: number;
  articles: ShortMemberArticle[];
}

export interface ShortMemberPage {
  date: string | null;
  unplanned: boolean;
  page: number;
  size: number;
  total: number;
  truncated: boolean;
  orders: ShortMemberOrder[];
  available: { articleId: number; articleName: string; availableQuantity: number }[];
}

export interface StockGapQuery {
  date: string | null;
  unplanned: boolean;
  commercial: string | null;
  statuses: string[];
}

@Injectable({ providedIn: 'root' })
export class TontineStockGapService {
  private readonly boardUrl = `${environment.apiUrl}/api/v1/tontines/delivery-board`;
  private readonly warehouseUrl = `${environment.apiUrl}/api/v1/tontines/warehouse-gap`;
  private readonly requestUrl = `${environment.apiUrl}/api/v1/stock-tontine-request`;

  constructor(private http: HttpClient, private tokenStorage: TokenStorageService) { }

  gap(query: StockGapQuery): Observable<StockGapReport> {
    return this.http.get<ApiResponse<StockGapReport>>(`${this.boardUrl}/stock-gap`, {
      headers: this.headers(), params: this.params(query, true)
    }).pipe(map(response => response.data as StockGapReport));
  }

  warehouse(query: Pick<StockGapQuery, 'date' | 'unplanned' | 'statuses'>): Observable<WarehouseGapReport> {
    return this.http.get<ApiResponse<WarehouseGapReport>>(this.warehouseUrl, {
      headers: this.headers(), params: this.params(query, false)
    }).pipe(map(response => response.data as WarehouseGapReport));
  }

  create(query: StockGapQuery): Observable<StockGapCreated[]> {
    return this.http.post<StockGapCreated[]>(`${this.requestUrl}/from-stock-gap`, null, {
      headers: this.headers(), params: this.params(query, true)
    });
  }

  downloadGap(kind: 'pdf' | 'excel', query: StockGapQuery): Observable<Blob> {
    return this.http.get(`${this.boardUrl}/stock-gap/${kind}`, {
      headers: this.headers(), params: this.params(query, true), responseType: 'blob'
    });
  }

  shortMembers(query: StockGapQuery, page: number, size: number, warehouse: boolean): Observable<ShortMemberPage> {
    const base = warehouse ? this.warehouseUrl : this.boardUrl;
    const path = warehouse ? '/members' : '/stock-gap/members';
    return this.http.get<ApiResponse<ShortMemberPage>>(`${base}${path}`, {
      headers: this.headers(),
      params: this.params(query, true)
        .set('page', String(page))
        .set('size', String(size))
    }).pipe(map(response => response.data as ShortMemberPage));
  }

  downloadMembers(kind: 'pdf' | 'excel', query: StockGapQuery, warehouse: boolean): Observable<Blob> {
    const base = warehouse ? this.warehouseUrl : this.boardUrl;
    const path = warehouse ? `/members/${kind}` : `/stock-gap/members/${kind}`;
    return this.http.get(`${base}${path}`, {
      headers: this.headers(), params: this.params(query, true), responseType: 'blob'
    });
  }

  downloadWarehouse(kind: 'pdf' | 'excel', query: Pick<StockGapQuery, 'date' | 'unplanned' | 'statuses'>): Observable<Blob> {
    return this.http.get(`${this.warehouseUrl}/${kind}`, {
      headers: this.headers(), params: this.params(query, false), responseType: 'blob'
    });
  }

  private params(query: Partial<StockGapQuery>, withCommercial: boolean): HttpParams {
    let params = new HttpParams().set('unplanned', String(!!query.unplanned));
    if (!query.unplanned && query.date) {
      params = params.set('date', query.date);
    }
    if (withCommercial && query.commercial) {
      params = params.set('commercial', query.commercial);
    }
    if (query.statuses && query.statuses.length) {
      params = params.set('statuses', query.statuses.join(','));
    }
    return params;
  }

  private headers() {
    return { Authorization: `Bearer ${this.tokenStorage.getToken()}` };
  }
}
