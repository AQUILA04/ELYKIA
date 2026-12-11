import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from 'src/environments/environment';
import { TokenStorageService } from 'src/app/shared/service/token-storage.service';
import { ApiResponse } from '../types/tontine.types';
import {
  BoardFilters,
  BoardMemberFilter,
  BoardPage,
  BoardPdfSection,
  TontineDeliveryBoardMember,
  TontineDeliveryBoardSummary
} from '../models/tontine-delivery-board.model';

/** Droit d'accès au board (gestionnaire, admin et super admin par défaut). */
export const TONTINE_DELIVERY_BOARD_ROLE = 'ROLE_TONTINE_DELIVERY_BOARD';

@Injectable({ providedIn: 'root' })
export class TontineDeliveryBoardService {
  private readonly apiUrl = `${environment.apiUrl}/api/v1/tontines/delivery-board`;

  constructor(private http: HttpClient, private tokenStorage: TokenStorageService) { }

  getSummary(filters: Pick<BoardFilters, 'commercial' | 'locality'>): Observable<TontineDeliveryBoardSummary> {
    const params = this.filterParams(filters);
    return this.http.get<ApiResponse<TontineDeliveryBoardSummary>>(`${this.apiUrl}/summary`, {
      headers: this.headers(), params
    }).pipe(map(response => response.data as TontineDeliveryBoardSummary));
  }

  getMembers(stage: BoardMemberFilter, filters: BoardFilters, page: number, size: number)
    : Observable<BoardPage<TontineDeliveryBoardMember>> {
    let params = this.filterParams(filters)
      .set('stage', stage)
      .set('page', page)
      .set('size', size);
    if (filters.search?.trim()) {
      params = params.set('search', filters.search.trim());
    }
    params = this.plannedParams(params, filters);
    return this.http.get<ApiResponse<BoardPage<TontineDeliveryBoardMember>>>(`${this.apiUrl}/members`, {
      headers: this.headers(), params
    }).pipe(map(response => response.data as BoardPage<TontineDeliveryBoardMember>));
  }

  /** PDF d'une catégorie du board ; les filtres commercial, localité et recherche s'appliquent. */
  downloadPdf(section: BoardPdfSection, filters: BoardFilters): Observable<Blob> {
    let params = this.filterParams(filters).set('section', section);
    if (filters.search?.trim()) {
      params = params.set('search', filters.search.trim());
    }
    params = this.plannedParams(params, filters);
    return this.http.get(`${this.apiUrl}/pdf`, {
      headers: this.headers(), params, responseType: 'blob'
    });
  }

  /** Date de livraison prévue : réservée aux listes de membres et au PDF, pas au résumé. */
  private plannedParams(params: HttpParams, filters: BoardFilters): HttpParams {
    if (filters.plannedFrom) {
      params = params.set('plannedFrom', filters.plannedFrom);
    }
    if (filters.plannedTo) {
      params = params.set('plannedTo', filters.plannedTo);
    }
    return params;
  }

  private filterParams(filters: Pick<BoardFilters, 'commercial' | 'locality'>): HttpParams {
    let params = new HttpParams();
    if (filters.commercial) {
      params = params.set('commercial', filters.commercial);
    }
    if (filters.locality) {
      params = params.set('locality', filters.locality);
    }
    return params;
  }

  private headers(): HttpHeaders {
    return new HttpHeaders({ Authorization: `Bearer ${this.tokenStorage.getToken()}` });
  }
}
