import { Injectable, inject } from '@angular/core';
import { BaseHttpService } from '@shared/service/base-http.service';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, switchMap } from 'rxjs';
import { StockAgencyScopeService } from './stock-agency-scope.service';
import { StockRequest, StockRequestItem, StockRequestListItem, StockRequestStatus, PartialDeliveryResponseDTO, StockRequestCreateDto } from '../models/stock-request.model';
import { Page } from '@shared/models/page.model';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ErrorHandlerService } from '@shared/service/error-handler.service';

export interface StockRequestKpis {
  total: number;
  pending: number;
  validated: number;
  delivered: number;
}

export interface StockListFilter {
  collector?: string | null;
  startDate?: string | null;
  endDate?: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class StockRequestService extends BaseHttpService {
  private readonly agencyScope = inject(StockAgencyScopeService);

  constructor(
    protected override http: HttpClient,
    protected override tokenStorage: TokenStorageService,
    protected override errorHandler: ErrorHandlerService
  ) {
    super(http, tokenStorage, errorHandler);
    this.baseUrl += '/api/stock-requests';
  }

  create(request: StockRequestCreateDto): Observable<StockRequest> {
    if (request.request?.agencyId != null) {
      return this.http.post<StockRequest>(`${this.baseUrl}/create`, request);
    }
    return this.agencyScope.currentAgencyId().pipe(
      switchMap((agencyId) =>
        this.http.post<StockRequest>(`${this.baseUrl}/create`, {
          ...request,
          request: { ...request.request, agencyId },
        }),
      ),
    );
  }

  update(id: number, request: StockRequest): Observable<StockRequest> {
    return this.http.put<StockRequest>(`${this.baseUrl}/${id}`, request);
  }

  getById(id: number): Observable<StockRequest> {
    return this.http.get<StockRequest>(`${this.baseUrl}/${id}`);
  }

  getItemsById(id: number): Observable<StockRequestItem[]> {
    return this.http.get<StockRequestItem[]>(`${this.baseUrl}/${id}/items`);
  }

  validate(id: number): Observable<StockRequest> {
    return this.http.put<StockRequest>(`${this.baseUrl}/${id}/validate`, {});
  }

  deliver(id: number): Observable<PartialDeliveryResponseDTO> {
    return this.http.put<PartialDeliveryResponseDTO>(`${this.baseUrl}/${id}/deliver`, {});
  }

  cancel(id: number): Observable<StockRequest> {
    return this.http.put<StockRequest>(`${this.baseUrl}/${id}/cancel`, {});
  }

  refuse(id: number): Observable<StockRequest> {
    return this.http.put<StockRequest>(`${this.baseUrl}/${id}/refuse`, {});
  }

  getByCollector(collector: string, page: number = 0, size: number = 20): Observable<Page<StockRequest>> {
    return this.http.get<Page<StockRequest>>(`${this.baseUrl}/collector/${collector}?page=${page}&size=${size}`);
  }

  getAll(filter: StockListFilter, page: number = 0, size: number = 20): Observable<Page<StockRequestListItem>> {
    let params = new HttpParams()
      .set('page', page)
      .set('size', size);

    if (filter.collector) {
      params = params.set('collector', filter.collector);
    }
    if (filter.startDate) {
      params = params.set('startDate', filter.startDate);
    }
    if (filter.endDate) {
      params = params.set('endDate', filter.endDate);
    }

    return this.http.get<Page<StockRequestListItem>>(`${this.baseUrl}`, { params });
  }

  getKpis(filter: StockListFilter): Observable<StockRequestKpis> {
    let params = new HttpParams();
    if (filter.collector) {
      params = params.set('collector', filter.collector);
    }
    if (filter.startDate) {
      params = params.set('startDate', filter.startDate);
    }
    if (filter.endDate) {
      params = params.set('endDate', filter.endDate);
    }
    return this.http.get<StockRequestKpis>(`${this.baseUrl}/kpis`, { params });
  }

  getByStatus(status: StockRequestStatus, page: number = 0, size: number = 20): Observable<Page<StockRequest>> {
    return this.http.get<Page<StockRequest>>(`${this.baseUrl}/status/${status}?page=${page}&size=${size}`);
  }

  exportPdf(startDate: string, endDate: string, collector: string | null): Observable<Blob> {
    let url = `${this.baseUrl}/export/pdf?startDate=${startDate}&endDate=${endDate}`;
    if (collector) {
      url += `&collector=${collector}`;
    }
    return this.http.get(url, { responseType: 'blob' });
  }

  exportPdfByRequestIds(requestIds: number[]): Observable<Blob> {
    let params = new HttpParams();
    requestIds.forEach(id => {
      params = params.append('requestIds', id);
    });
    return this.http.get(`${this.baseUrl}/export/pdf`, { params, responseType: 'blob' });
  }
}
