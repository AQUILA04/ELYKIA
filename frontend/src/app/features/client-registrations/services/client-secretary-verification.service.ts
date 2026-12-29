import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';

export type SecretaryVerificationStatus = 'NOT_REQUIRED' | 'PENDING' | 'VERIFIED' | 'REJECTED';

export interface SecretaryVerificationClient {
  id: number;
  firstname: string;
  lastname: string;
  phone: string;
  quarter?: string;
  collector?: string;
  registrationSource?: 'STAFF' | 'CUSTOMER_SPACE';
  activationStatus?: string;
  secretaryVerificationStatus: SecretaryVerificationStatus;
  secretaryVerifiedAt?: string;
  secretaryVerifiedBy?: string;
  secretaryVerificationNote?: string;
  createdAt?: string;
}

export interface SecretaryVerificationPage {
  content: SecretaryVerificationClient[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface SecretaryVerificationHistoryRow {
  id: number;
  clientId: number;
  actor: string;
  changedAt: string;
  previousStatus: SecretaryVerificationStatus;
  newStatus: SecretaryVerificationStatus;
  reason?: string;
}

@Injectable({ providedIn: 'root' })
export class ClientSecretaryVerificationService {
  private readonly apiUrl = `${environment.apiUrl}/v1/clients/secretary-verification`;

  constructor(private readonly http: HttpClient) {}

  list(
    status: SecretaryVerificationStatus = 'PENDING',
    search = '',
    page = 0,
    size = 20,
  ): Observable<SecretaryVerificationPage> {
    let params = new HttpParams()
      .set('status', status)
      .set('page', String(page))
      .set('size', String(size));
    if (search.trim()) {
      params = params.set('search', search.trim());
    }
    return this.http.get<any>(this.apiUrl, { params }).pipe(
      map((res) => res?.data ?? { content: [], totalElements: 0, totalPages: 0, number: page, size }),
    );
  }

  pendingCount(): Observable<number> {
    return this.http.get<any>(`${this.apiUrl}/pending-count`).pipe(
      map((res) => Number(res?.data?.count ?? 0)),
    );
  }

  verify(clientId: number, note?: string): Observable<SecretaryVerificationClient> {
    return this.http.post<any>(`${this.apiUrl}/${clientId}/verify`, { note: note ?? '' }).pipe(
      map((res) => res?.data),
    );
  }

  reject(clientId: number, reason: string): Observable<SecretaryVerificationClient> {
    return this.http.post<any>(`${this.apiUrl}/${clientId}/reject`, { reason }).pipe(
      map((res) => res?.data),
    );
  }

  review(
    clientId: number,
    outcome: 'PENDING' | 'VERIFIED',
    reason: string,
  ): Observable<SecretaryVerificationClient> {
    return this.http.post<any>(`${this.apiUrl}/${clientId}/review`, { outcome, reason }).pipe(
      map((res) => res?.data),
    );
  }

  history(clientId: number): Observable<SecretaryVerificationHistoryRow[]> {
    return this.http.get<any>(`${this.apiUrl}/${clientId}/history`).pipe(
      map((res) => res?.data ?? []),
    );
  }
}
