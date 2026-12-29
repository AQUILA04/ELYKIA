import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { environment } from '@env/environment';
import { Observable, map } from 'rxjs';

export type FiscalYearStatus = 'UPCOMING' | 'OPEN' | 'PREPARING' | 'CLOSING' | 'CLOSED';

export interface FiscalYears {
  years: number[];
  current: number;
}

export interface FiscalCheck {
  code: string;
  label: string;
  blocking: boolean;
  passed: boolean;
  manual: boolean;
  route: string | null;
  confirmedBy: string | null;
  confirmedAt: string | null;
}

export interface FiscalAgency {
  agencyId: number;
  name: string;
  closed: boolean;
  closedBy: string | null;
  closedAt: string | null;
  reopenReason: string | null;
  checks: FiscalCheck[];
}

export interface FiscalOverview {
  year: number;
  status: FiscalYearStatus;
  lastWorkingDay: string;
  daysToLastWorkingDay: number;
  complementaryStart: string;
  complementaryEnd: string;
  closedBy: string | null;
  closedAt: string | null;
  agencyCount: number;
  closedAgencyCount: number;
  agencies: FiscalAgency[];
}

/** Soldes à traiter avant la clôture. Les montants de paie sont `null` sans droit de paie. */
export interface YearEndReadiness {
  agencyId: number | null;
  openStaffDebts: number;
  payrollAdvancesOutstanding: number | null;
  payrollLoansOutstanding: number | null;
  payrollTotalOutstanding: number | null;
  commercialCreditBalances: number;
  clientAccountsBalance: number;
  activeClientsCount: number;
  dormantClientsCount: number;
  archivedClientsCount: number;
}

export interface Holiday {
  id: number;
  date: string;
  label: string;
}

/** « 2027-12-31 » → « 31/12/2027 », sans décalage de fuseau. */
export function frDate(value: string | null): string {
  return value ? value.slice(0, 10).split('-').reverse().join('/') : '';
}

@Injectable({ providedIn: 'root' })
export class FiscalYearService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/api/v2/finance/fiscal-years`;

  readiness(): Observable<YearEndReadiness> {
    return this.http
      .get<{ data: YearEndReadiness }>(`${environment.apiUrl}/api/v1/pilotage/insights/year-end-readiness`)
      .pipe(map((response) => response.data));
  }

  years(): Observable<FiscalYears> {
    return this.http.get<FiscalYears>(this.api);
  }

  overview(year: number): Observable<FiscalOverview> {
    return this.http.get<FiscalOverview>(`${this.api}/${year}`);
  }

  confirm(year: number, agencyId: number, code: string, confirmed: boolean): Observable<FiscalOverview> {
    return this.http.put<FiscalOverview>(`${this.api}/${year}/agencies/${agencyId}/checks/${code}`, { confirmed });
  }

  closeAgency(year: number, agencyId: number): Observable<FiscalOverview> {
    return this.http.post<FiscalOverview>(`${this.api}/${year}/agencies/${agencyId}/close`, {});
  }

  reopenAgency(year: number, agencyId: number, reason: string): Observable<FiscalOverview> {
    return this.http.post<FiscalOverview>(`${this.api}/${year}/agencies/${agencyId}/reopen`, { reason });
  }

  closeCompany(year: number): Observable<FiscalOverview> {
    return this.http.post<FiscalOverview>(`${this.api}/${year}/close`, {});
  }

  reopenCompany(year: number, reason: string): Observable<FiscalOverview> {
    return this.http.post<FiscalOverview>(`${this.api}/${year}/reopen`, { reason });
  }

  updateSettings(year: number, complementaryEnd: string): Observable<FiscalOverview> {
    return this.http.put<FiscalOverview>(`${this.api}/${year}/settings`, { complementaryEnd });
  }

  holidays(year: number): Observable<Holiday[]> {
    return this.http.get<Holiday[]>(`${this.api}/non-working-days`, { params: { year } });
  }

  addHoliday(date: string, label: string): Observable<Holiday[]> {
    return this.http.post<Holiday[]>(`${this.api}/non-working-days`, { date, label });
  }

  deleteHoliday(id: number): Observable<void> {
    return this.http.delete<void>(`${this.api}/non-working-days/${id}`);
  }
}
