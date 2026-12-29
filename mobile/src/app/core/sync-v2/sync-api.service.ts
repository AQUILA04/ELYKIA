import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../models/api-response.model';
import { AuthService } from '../services/auth.service';
import {
  BootstrapResponse,
  PullResponse,
  PushMutationResult,
  PushRequest,
  PushResponse,
  SyncCapabilitiesResponse,
  SyncEntityType
} from './sync-v2.models';

@Injectable({
  providedIn: 'root'
})
export class SyncV2ApiService {
  private readonly baseUrl = `${environment.apiUrl}/api/v2/mobile/sync`;

  constructor(
    private readonly http: HttpClient,
    private readonly authService: AuthService
  ) {}

  async getCapabilities(): Promise<SyncCapabilitiesResponse> {
    const res = await firstValueFrom(
      this.http.get<ApiResponse<SyncCapabilitiesResponse>>(`${this.baseUrl}/capabilities`, {
        headers: this.authHeaders()
      })
    );
    const caps = res?.data;
    if (
      !caps ||
      typeof caps.protocolVersion !== 'number' ||
      caps.protocolVersion < 2 ||
      !Array.isArray(caps.bootstrapOrder) ||
      caps.bootstrapOrder.length === 0
    ) {
      const err: any = new Error('Sync Engine v2 capabilities unavailable');
      err.status = 404;
      err.code = 'SYNC_V2_UNAVAILABLE';
      throw err;
    }
    return caps;
  }

  async bootstrapPage(
    entityType: SyncEntityType,
    afterId: number = 0,
    limit: number = 300,
    snapshotCursor?: number
  ): Promise<BootstrapResponse> {
    let params = new HttpParams()
      .set('entityType', entityType)
      .set('afterId', String(afterId))
      .set('limit', String(limit));
    if (snapshotCursor && snapshotCursor > 0) {
      params = params.set('snapshotCursor', String(snapshotCursor));
    }
    const res = await firstValueFrom(
      this.http.get<ApiResponse<BootstrapResponse>>(`${this.baseUrl}/bootstrap`, {
        headers: this.authHeaders(),
        params
      })
    );
    return res.data;
  }

  async pullDelta(cursor: number, limit: number = 300): Promise<PullResponse> {
    const params = new HttpParams()
      .set('cursor', String(cursor))
      .set('limit', String(limit));
    const res = await firstValueFrom(
      this.http.get<ApiResponse<PullResponse>>(`${this.baseUrl}/pull`, {
        headers: this.authHeaders(),
        params
      })
    );
    return res.data;
  }

  async pushBatch(request: PushRequest): Promise<PushResponse> {
    let headers = this.authHeaders();
    const attemptIds = new Set(
      (request.mutations ?? [])
        .map(m => m.payload?.['localRenewalAttemptId'])
        .filter((value): value is string => typeof value === 'string' && value.trim().length > 0)
        .map(value => value.trim())
    );
    if (attemptIds.size === 1) {
      headers = headers.set('X-Local-Renewal-Attempt-Id', [...attemptIds][0]);
    }
    const res = await firstValueFrom(
      this.http.post<ApiResponse<PushResponse>>(`${this.baseUrl}/push`, request, { headers })
    );
    return res.data;
  }

  async pushClientMedia(
    mutationId: string,
    body: {
      clientUid: string;
      profilPhoto?: string | null;
      cardPhoto?: string | null;
      cardType?: string | null;
      cardNumber?: string | null;
    }
  ): Promise<PushMutationResult> {
    const headers = this.authHeaders().set('Idempotency-Key', mutationId);
    const res = await firstValueFrom(
      this.http.post<ApiResponse<PushMutationResult>>(`${this.baseUrl}/media`, body, { headers })
    );
    return res.data;
  }

  private authHeaders(): HttpHeaders {
    const token = this.authService.currentUser?.accessToken;
    let headers = new HttpHeaders({ 'Content-Type': 'application/json' });
    if (token) {
      headers = headers.set('Authorization', `Bearer ${token}`);
    }
    return headers;
  }
}
