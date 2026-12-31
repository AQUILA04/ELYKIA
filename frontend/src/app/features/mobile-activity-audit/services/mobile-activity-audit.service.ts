import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { Page } from '@shared/models/page.model';

export interface MobileActivityLog {
  id: number;
  eventId: string;
  occurredAt: string;
  receivedAt?: string;
  source?: string;
  category?: string;
  eventType?: string;
  username?: string | null;
  actorProfil?: string | null;
  agencyId?: number | null;
  entityType?: string | null;
  entityUid?: string | null;
  offline?: boolean;
  deviceId?: string | null;
  sessionId?: string | null;
  platform?: string | null;
  appVersion?: string | null;
  screen?: string | null;
  httpStatus?: number | null;
  message?: string | null;
  metadata?: Record<string, unknown> | null;
  ip?: string | null;
  userAgent?: string | null;
}

export interface MobileActivityLogSummary {
  from?: string;
  to?: string;
  totalEvents: number;
  errorCount: number;
  syncErrorCount: number;
  authFailureCount: number;
  offlineEventCount: number;
  uniqueUsers: number;
  uniqueDevices: number;
  uniqueSessions: number;
  byProfil?: Record<string, number>;
  byCategory?: Record<string, number>;
  bySource?: Record<string, number>;
  byPlatform?: Record<string, number>;
  topEventTypes?: { name: string; count: number }[];
  byAppVersion?: { appVersion: string; count: number; errorCount: number }[];
}

export interface MobileActivityLogFilters {
  username?: string;
  actorProfil?: string;
  agencyId?: number | null;
  entityType?: string;
  entityUid?: string;
  offline?: boolean | null;
  deviceId?: string;
  sessionId?: string;
  from?: string;
  to?: string;
  category?: string;
  source?: string;
  platform?: string;
  appVersion?: string;
  httpStatus?: number | null;
  q?: string;
  outcome?: string;
  eventType?: string[];
}

interface ApiResponse<T> {
  data: T;
}

@Injectable({ providedIn: 'root' })
export class MobileActivityAuditService {
  private readonly apiUrl = `${environment.apiUrl}/api/v1/mobile-activity-logs`;

  constructor(private readonly http: HttpClient) {}

  search(
    filters: MobileActivityLogFilters,
    page = 0,
    size = 50,
  ): Observable<Page<MobileActivityLog>> {
    const params = this.buildParams(filters)
      .set('page', String(page))
      .set('size', String(size))
      .set('sort', 'occurredAt,desc');
    return this.http
      .get<ApiResponse<Page<MobileActivityLog>>>(this.apiUrl, { params })
      .pipe(map((res) => res?.data ?? emptyPage()));
  }

  summary(filters: MobileActivityLogFilters): Observable<MobileActivityLogSummary> {
    return this.http
      .get<ApiResponse<MobileActivityLogSummary>>(`${this.apiUrl}/summary`, {
        params: this.buildParams(filters),
      })
      .pipe(map((res) => res?.data ?? { ...EMPTY_SUMMARY }));
  }

  sessionTimeline(
    sessionId: string,
    from?: string,
    to?: string,
  ): Observable<MobileActivityLog[]> {
    const params = this.buildParams({ from, to }).set('limit', '500');
    return this.http
      .get<ApiResponse<MobileActivityLog[]>>(
        `${this.apiUrl}/sessions/${encodeURIComponent(sessionId)}`,
        { params },
      )
      .pipe(map((res) => res?.data ?? []));
  }

  private buildParams(filters: MobileActivityLogFilters): HttpParams {
    let params = new HttpParams();
    for (const [key, raw] of Object.entries(filters)) {
      if (raw === null || raw === undefined || raw === '') {
        continue;
      }
      if (Array.isArray(raw)) {
        for (const item of raw) {
          if (item) {
            params = params.append(key, String(item));
          }
        }
      } else {
        params = params.set(key, String(raw));
      }
    }
    return params;
  }
}

const EMPTY_SUMMARY: MobileActivityLogSummary = {
  totalEvents: 0,
  errorCount: 0,
  syncErrorCount: 0,
  authFailureCount: 0,
  offlineEventCount: 0,
  uniqueUsers: 0,
  uniqueDevices: 0,
  uniqueSessions: 0,
};

const EMPTY_PAGE: Page<MobileActivityLog> = {
  content: [],
  totalPages: 0,
  totalElements: 0,
  last: true,
  size: 50,
  number: 0,
  sort: null,
  numberOfElements: 0,
  first: true,
  empty: true,
};

function emptyPage<T>(): Page<T> {
  return { ...(EMPTY_PAGE as unknown as Page<T>), content: [] };
}
