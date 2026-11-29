import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, throwError, BehaviorSubject, of } from 'rxjs';
import { map, catchError, tap, finalize } from 'rxjs/operators';
import { environment } from '@env/environment';
import { TokenStorageService } from '@shared/service/token-storage.service';
import {
  TontineSession,
  TontineMember,
  TontineCollection,
  TontineMemberAmountHistory,
  TontineMemberAmountHistoryArchive,
  TontineClient,
  TontineKPI,
  CreateTontineMemberDto,
  CreateTontineCollectionDto,
  UpdateSessionDto,
  CreateTontineSessionDto,
  TontineFilters,
  ApiResponse,
  PaginatedResponse,
  TontineState,
  TONTINE_CONSTANTS,
  TontineMemberDeliveryStatus,
  TontineMemberQueryParams,
  SessionStats,
  TontineCatchupPreview,
  TontineMemberContributionByCommercial,
  AdjustTontineSocietyShareRequest,
  TontineSocietyShareAdjustment
} from '../types/tontine.types';
import { TontineAllocationMigrationStatus } from '../types/tontine-allocation-migration.types';
import {AuthService} from "@features/auth/service/auth.service";
import {
  CreateTontineMemberFieldControlPayload,
  TontineMemberFieldControlDto
} from '../models/tontine-member-field-control.model';

@Injectable({
  providedIn: 'root'
})
export class TontineService {
  private readonly apiUrl = `${environment.apiUrl}/api/v1/tontines`;
  private readonly sessionApiUrl = `${environment.apiUrl}/api/v1/tontines/sessions`;

  private stateSubject = new BehaviorSubject<TontineState>({
    members: [],
    filteredMembers: [],
    filters: {},
    loading: false,
    error: null,
    kpis: null,
    currentSession: null
  });

  public state$ = this.stateSubject.asObservable();
  private allocationMigrationRunningSubject = new BehaviorSubject<boolean>(false);
  public allocationMigrationRunning$ = this.allocationMigrationRunningSubject.asObservable();

  constructor(
    private http: HttpClient,
    private tokenStorage: TokenStorageService,
    private authService: AuthService
  ) { }

  private updateState(partialState: Partial<TontineState>): void {
    const currentState = this.stateSubject.value;
    this.stateSubject.next({ ...currentState, ...partialState });
  }

  getCurrentState(): TontineState {
    return this.stateSubject.value;
  }

  private setLoading(loading: boolean): void {
    this.updateState({ loading });
  }

  private setError(error: string | null): void {
    this.updateState({ error, loading: false });
  }

  resetState(): void {
    this.stateSubject.next({
      members: [],
      filteredMembers: [],
      filters: {},
      loading: false,
      error: null,
      kpis: null,
      currentSession: null
    });
  }

  private getHeaders(): HttpHeaders {
    const token = this.tokenStorage.getToken();
    return new HttpHeaders({
      'Authorization': `Bearer ${token}`,
      'Content-Type': 'application/json'
    });
  }

  getMembers(
    queryParams: TontineMemberQueryParams
  ): Observable<ApiResponse<PaginatedResponse<TontineMember>>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    let params = new HttpParams();
    if (queryParams.page !== undefined) {
      params = params.set('page', queryParams.page.toString());
    }
    if (queryParams.size !== undefined) {
      params = params.set('size', queryParams.size.toString());
    }
    if (queryParams.search) {
      params = params.set('search', queryParams.search);
    }
    if (queryParams.deliveryStatus) {
      params = params.set('deliveryStatus', queryParams.deliveryStatus);
    }
    if (queryParams.sort) {
      params = params.set('sort', queryParams.sort);
    }
    if (queryParams.commercial) {
      params = params.set('commercial', queryParams.commercial);
    }
    if (queryParams.carnetVerified !== undefined) {
      params = params.set('carnetVerified', String(queryParams.carnetVerified));
    }
    if (queryParams.registrationSource) {
      params = params.set('registrationSource', queryParams.registrationSource);
    }
    if (queryParams.sessionId != null) {
      params = params.set('sessionId', queryParams.sessionId.toString());
    }

    return this.http.get<ApiResponse<PaginatedResponse<TontineMember>>>(`${this.apiUrl}/members`, { headers, params })
      .pipe(
        tap(response => {
          if (response.statusCode === 200 && response.data) {
            this.updateState({
              members: response.data.content,
              filteredMembers: response.data.content,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this)),
        finalize(() => this.setLoading(false))
      );
  }

  getMemberById(memberId: number): Observable<ApiResponse<TontineMember>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.get<ApiResponse<TontineMember>>(`${this.apiUrl}/members/${memberId}`, { headers })
      .pipe(
        tap(() => this.setLoading(false)),
        catchError(this.handleApiError.bind(this))
      );
  }

  getMemberAmountHistory(memberId: number): Observable<ApiResponse<TontineMemberAmountHistory[]>> {
    const headers = this.getHeaders();
    return this.http.get<ApiResponse<TontineMemberAmountHistory[]>>(
      `${this.apiUrl}/members/${memberId}/amount-history`,
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  getMemberAmountHistoryArchives(memberId: number): Observable<ApiResponse<TontineMemberAmountHistoryArchive[]>> {
    const headers = this.getHeaders();
    return this.http.get<ApiResponse<TontineMemberAmountHistoryArchive[]>>(
      `${this.apiUrl}/members/${memberId}/amount-history-archives`,
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  getMemberContributionsByCommercial(
    memberId: number
  ): Observable<ApiResponse<TontineMemberContributionByCommercial[]>> {
    const headers = this.getHeaders();
    return this.http.get<ApiResponse<TontineMemberContributionByCommercial[]>>(
      `${this.apiUrl}/members/${memberId}/contributions-by-commercial`,
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  createMemberFieldControl(
    memberId: number,
    payload: CreateTontineMemberFieldControlPayload
  ): Observable<ApiResponse<TontineMemberFieldControlDto>> {
    const headers = this.getHeaders();
    return this.http.post<ApiResponse<TontineMemberFieldControlDto>>(
      `${this.apiUrl}/members/${memberId}/field-controls`,
      payload,
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  getLatestMemberFieldControl(memberId: number): Observable<ApiResponse<TontineMemberFieldControlDto>> {
    const headers = this.getHeaders();
    return this.http.get<ApiResponse<TontineMemberFieldControlDto>>(
      `${this.apiUrl}/members/${memberId}/field-controls/latest`,
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  getCatchupPreview(memberId: number, collectionDate: string): Observable<ApiResponse<TontineCatchupPreview>> {
    const headers = this.getHeaders();
    const params = new HttpParams().set('collectionDate', collectionDate);
    return this.http.get<ApiResponse<TontineCatchupPreview>>(
      `${this.apiUrl}/members/${memberId}/catchup-preview`,
      { headers, params }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  createMember(memberData: CreateTontineMemberDto): Observable<ApiResponse<TontineMember>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.post<ApiResponse<TontineMember>>(`${this.apiUrl}/members`, memberData, { headers })
      .pipe(
        tap(response => {
          if (response.statusCode === 201 && response.data) {
            const currentState = this.stateSubject.value;
            const updatedMembers = [...currentState.members, response.data];
            this.updateState({
              members: updatedMembers,
              filteredMembers: updatedMembers,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this))
      );
  }

  updateMemberAdhesionDate(memberId: number, registrationDate: string): Observable<ApiResponse<TontineMember>> {
    const headers = this.getHeaders();
    return this.http.patch<ApiResponse<TontineMember>>(
      `${this.apiUrl}/members/${memberId}/adhesion-date`,
      { registrationDate },
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  /** Saisit la part société réelle de l'année : égale, elle est validée ; différente, elle remplace le calcul. */
  adjustMemberSocietyShare(
    memberId: number,
    request: AdjustTontineSocietyShareRequest
  ): Observable<ApiResponse<TontineSocietyShareAdjustment>> {
    return this.http.post<ApiResponse<TontineSocietyShareAdjustment>>(
      `${this.apiUrl}/members/${memberId}/society-share-adjustments`,
      request,
      { headers: this.getHeaders() }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  getMemberSocietyShareAdjustments(memberId: number): Observable<ApiResponse<TontineSocietyShareAdjustment[]>> {
    return this.http.get<ApiResponse<TontineSocietyShareAdjustment[]>>(
      `${this.apiUrl}/members/${memberId}/society-share-adjustments`,
      { headers: this.getHeaders() }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  /** Rend la part société au calcul automatique (administrateur). */
  resetMemberSocietyShare(memberId: number, comment?: string | null): Observable<ApiResponse<TontineSocietyShareAdjustment>> {
    return this.http.post<ApiResponse<TontineSocietyShareAdjustment>>(
      `${this.apiUrl}/members/${memberId}/society-share-adjustments/reset`,
      { comment: comment || null },
      { headers: this.getHeaders() }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  updateMember(memberId: number, memberData: CreateTontineMemberDto): Observable<ApiResponse<TontineMember>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.put<ApiResponse<TontineMember>>(`${this.apiUrl}/members/${memberId}`, memberData, { headers })
      .pipe(
        tap(response => {
          if (response.statusCode === 200 && response.data) {
            const currentState = this.stateSubject.value;
            const updatedMembers = currentState.members.map(m => m.id === memberId ? response.data! : m);
            this.updateState({
              members: updatedMembers,
              filteredMembers: updatedMembers,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this)),
        finalize(() => this.setLoading(false))
      );
  }

  addMembersList(dtos: CreateTontineMemberDto[]): Observable<any> {
    const headers = this.getHeaders();
    return this.http.post(`${this.apiUrl}/members/add-list`, dtos, { headers });
  }

  getCollections(memberId: number, page: number = 0, size: number = 50): Observable<ApiResponse<PaginatedResponse<TontineCollection>>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    let params = new HttpParams()
      .set('page', page.toString())
      .set('size', size.toString());

    return this.http.get<ApiResponse<PaginatedResponse<TontineCollection>>>(`${this.apiUrl}/members/${memberId}/collections`, { headers, params })
      .pipe(
        tap(() => this.setLoading(false)),
        catchError(this.handleApiError.bind(this))
      );
  }

  createCollection(collectionData: CreateTontineCollectionDto): Observable<ApiResponse<TontineCollection>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.post<ApiResponse<TontineCollection>>(`${this.apiUrl}/collections`, collectionData, { headers })
      .pipe(
        tap(response => {
          if (response.statusCode === 201 && response.data) {
            const currentState = this.stateSubject.value;
            const updatedMembers = currentState.members.map(member => {
              if (member.id === collectionData.memberId) {
                return {
                  ...member,
                  totalContribution: member.totalContribution + collectionData.amount
                };
              }
              return member;
            });
            this.updateState({
              members: updatedMembers,
              filteredMembers: updatedMembers,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this))
      );
  }

  cancelCollection(collectionId: number): Observable<ApiResponse<any>> {
    const headers = this.getHeaders();
    return this.http.delete<ApiResponse<any>>(`${this.apiUrl}/collections/${collectionId}`, { headers })
      .pipe(catchError(this.handleApiError.bind(this)));
  }

  /**
   * Loads the current session only. KPIs must be refreshed separately via
   * {@link getSessionStats} with the active commercial filter — nesting stats
   * here caused stale unfiltered KPIs to overwrite a later commercial selection.
   */
  getCurrentSession(): Observable<ApiResponse<TontineSession>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.get<ApiResponse<TontineSession>>(`${this.sessionApiUrl}/current`, { headers })
      .pipe(
        tap(response => {
          if (response.data) {
            this.updateState({
              currentSession: response.data,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this)),
        finalize(() => this.setLoading(false))
      );
  }

  getSessionStats(sessionId: number, commercial?: string): Observable<ApiResponse<SessionStats>> {
    const headers = this.getHeaders();

    let params = new HttpParams();
    if (commercial) {
      params = params.set('commercial', commercial);
    }

    return this.http.get<ApiResponse<SessionStats>>(`${this.sessionApiUrl}/${sessionId}/stats`, { headers, params })
      .pipe(
        tap(response => {
          if (response.data) {
            const stats = response.data;
            this.updateState({
              kpis: {
                totalMembers: stats.totalMembers,
                totalCollected: stats.totalCollected,
                totalRevenue: stats.totalRevenue,
                pendingDeliveries: stats.pendingCount,
                completedDeliveries: stats.deliveredCount,
                averageContribution: stats.averageContribution,
                monthlyGrowth: 0,
                totalDeliveryCollections: stats.totalDeliveryCollections
              },
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this))
      );
  }

  createSession(sessionData: CreateTontineSessionDto): Observable<ApiResponse<TontineSession>> {
    const headers = this.getHeaders();
    return this.http.post<ApiResponse<TontineSession>>(this.sessionApiUrl, sessionData, { headers })
      .pipe(catchError(this.handleApiError.bind(this)));
  }

  updateSession(sessionId: number, sessionData: UpdateSessionDto): Observable<ApiResponse<TontineSession>> {
    const headers = this.getHeaders();
    return this.http.put<ApiResponse<TontineSession>>(`${this.sessionApiUrl}/${sessionId}`, sessionData, { headers })
      .pipe(catchError(this.handleApiError.bind(this)));
  }

  updateCurrentSession(sessionData: UpdateSessionDto): Observable<ApiResponse<TontineSession>> {
    this.setLoading(true);
    const headers = this.getHeaders();

    return this.http.put<ApiResponse<TontineSession>>(`${this.sessionApiUrl}/current`, sessionData, { headers })
      .pipe(
        tap(response => {
          if (response.statusCode === 200 && response.data) {
            this.updateState({
              currentSession: response.data,
              loading: false,
              error: null
            });
          }
        }),
        catchError(this.handleApiError.bind(this))
      );
  }

  searchClients(searchTerm: string = ''): Observable<ApiResponse<TontineClient[]>> {
    const headers = this.getHeaders();
    const currentUser = this.authService.getCurrentUser();

    if (searchTerm && searchTerm.trim() !== '') {
      const searchUrl = `${environment.apiUrl}/api/v1/clients/elasticsearch`;
      const body = { keyword: searchTerm.trim() };
      let params = new HttpParams()
        .set('page', '0')
        .set('size', '100')
        .set('sort', 'id,desc')
        .set('username', currentUser)
        .set('tontine', true);

      return this.http.post<ApiResponse<PaginatedResponse<TontineClient>>>(searchUrl, body, { headers, params })
        .pipe(
          map(response => ({
            ...response,
            data: [...(response.data?.content || [])] as TontineClient[]
          })),
          catchError(this.handleApiError.bind(this))
        );
    } else {
      let params = new HttpParams()
        .set('page', '0')
        .set('size', '20')
        .set('sort', 'id,desc')
        .set('username', currentUser.username)
        .set('tontine', true);

      return this.http.get<ApiResponse<PaginatedResponse<TontineClient>>>(`${environment.apiUrl}/api/v1/clients`, { headers, params })
        .pipe(
          map(response => ({
            ...response,
            data: [...(response.data?.content || [])] as TontineClient[]
          })),
          catchError(this.handleApiError.bind(this))
        );
    }
  }

  exportCommercialMembersPdf(commercial: string): Observable<Blob> {
    const headers = this.getHeaders();
    const params = new HttpParams().set('commercial', commercial);
    return this.http.get(`${this.apiUrl}/members/export/pdf`, {
      headers,
      params,
      responseType: 'blob'
    });
  }

  exportMemberDetailsPdf(memberId: number): Observable<Blob> {
    const headers = this.getHeaders();
    return this.http.get(`${this.apiUrl}/members/${memberId}/export/pdf`, {
      headers,
      responseType: 'blob'
    });
  }

  setMemberCarnetVerification(memberId: number, verified: boolean): Observable<ApiResponse<TontineMember>> {
    const headers = this.getHeaders();
    return this.http.patch<ApiResponse<TontineMember>>(
      `${this.apiUrl}/members/${memberId}/carnet-verification`,
      { verified },
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  bulkSetMemberCarnetVerification(memberIds: number[], verified: boolean): Observable<ApiResponse<{ updated: number; skipped: number; requested: number }>> {
    const headers = this.getHeaders();
    return this.http.post<ApiResponse<{ updated: number; skipped: number; requested: number }>>(
      `${this.apiUrl}/members/carnet-verifications`,
      { memberIds, verified },
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  bulkAssignCollector(memberIds: number[], tontineCollector: string): Observable<ApiResponse<boolean>> {
    const headers = this.getHeaders();
    return this.http.post<ApiResponse<boolean>>(
      `${this.apiUrl}/members/bulk-assign-collector`,
      { memberIds, tontineCollector },
      { headers }
    ).pipe(catchError(this.handleApiError.bind(this)));
  }

  exportCarnetVerificationPdf(verified: boolean, commercial?: string): Observable<Blob> {
    const headers = this.getHeaders();
    let params = new HttpParams().set('verified', String(verified));
    if (commercial) {
      params = params.set('commercial', commercial);
    }
    return this.http.get(`${this.apiUrl}/members/carnet-verifications/export/pdf`, {
      headers,
      params,
      responseType: 'blob'
    });
  }

  private handleApiError = (error: HttpErrorResponse): Observable<never> => {
    let errorMessage = 'Une erreur inattendue s\'est produite.';

    if (error.error && error.error.message) {
      errorMessage = error.error.message;
    } else if (error.error && typeof error.error === 'string') {
      errorMessage = error.error;
    } else {
      switch (error.status) {
        case 400:
          errorMessage = 'Données invalides. Veuillez vérifier votre saisie.';
          break;
        case 401:
          errorMessage = 'Session expirée. Veuillez vous reconnecter.';
          break;
        case 403:
          errorMessage = 'Permissions insuffisantes.';
          break;
        case 404:
          errorMessage = 'Ressource non trouvée.';
          break;
        case 409:
          errorMessage = 'Ce client est déjà inscrit à la session en cours.';
          break;
        case 500:
          errorMessage = 'Erreur serveur. Veuillez réessayer plus tard.';
          break;
        case 0:
          errorMessage = 'Erreur de connexion. Vérifiez votre connexion internet.';
          break;
      }
    }

    console.error('Tontine API Error:', {
      status: error.status,
      message: errorMessage,
      timestamp: new Date().toISOString()
    });

    this.setError(errorMessage);
    return throwError(() => new Error(errorMessage));
  };

  getAllocationMigrationStatus(): Observable<TontineAllocationMigrationStatus> {
    return this.http.get<ApiResponse<TontineAllocationMigrationStatus>>(
      `${this.apiUrl}/allocation-migration/status`,
      { headers: this.getHeaders() }
    ).pipe(
      map(response => response.data ?? { running: false, processedMembers: 0, totalMembers: 0, failedMembers: 0 }),
      catchError(() => of({
        running: false,
        processedMembers: 0,
        totalMembers: 0,
        failedMembers: 0
      }))
    );
  }

  setAllocationMigrationRunning(running: boolean): void {
    this.allocationMigrationRunningSubject.next(running);
  }

  isAllocationMigrationRunning(): boolean {
    return this.allocationMigrationRunningSubject.value;
  }
}
