import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';

export type AcknowledgementStatus = 'NOT_REQUIRED' | 'PENDING' | 'ACKNOWLEDGED' | 'REJECTED';

export interface RmEnrolmentRow {
  memberId: number;
  sessionName: string;
  clientName: string;
  commercialUsername: string | null;
  enrolledBy: string | null;
  origin: 'CONTROL' | 'OTHER' | null;
  lateEnrolment: boolean;
  status: AcknowledgementStatus;
  rejectedReason: string | null;
  registrationDate: string;
  dailyStake: number | null;
}

export interface NotebookMonth {
  year: number;
  month: number;
  commercialUsername: string;
  notebookAmount: number;
}

export interface RmEnrolmentRequest {
  member: Record<string, unknown>;
  fieldControl?: { reference: string; months: NotebookMonth[] };
}

interface ApiResponse<T> {
  data: T;
}

@Injectable({ providedIn: 'root' })
export class TontineRmEnrolmentService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v2/tontine/rm-enrolments`;

  enrol(request: RmEnrolmentRequest): Observable<unknown> {
    return this.http.post(this.base, request);
  }

  pending(): Observable<RmEnrolmentRow[]> {
    return this.http.get<ApiResponse<RmEnrolmentRow[]>>(this.base).pipe(map((r) => r.data ?? []));
  }

  takeCharge(memberId: number): Observable<unknown> {
    return this.http.post(`${this.base}/${memberId}/take-charge`, {});
  }

  reject(memberId: number, reason: string): Observable<unknown> {
    return this.http.post(`${this.base}/${memberId}/reject`, { reason });
  }

  reassign(memberId: number, commercialUsername: string): Observable<unknown> {
    return this.http.post(`${this.base}/${memberId}/reassign`, { commercialUsername });
  }

  cancel(memberId: number): Observable<unknown> {
    return this.http.delete(`${this.base}/${memberId}`);
  }

  directAcceptance(): Observable<boolean> {
    return this.http
      .get<ApiResponse<{ directAcceptance: boolean }>>(`${this.base}/settings`)
      .pipe(map((r) => r.data.directAcceptance));
  }

  setDirectAcceptance(directAcceptance: boolean): Observable<unknown> {
    return this.http.put(`${this.base}/settings`, { directAcceptance });
  }
}
