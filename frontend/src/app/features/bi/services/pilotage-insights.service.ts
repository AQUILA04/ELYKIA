import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';

export interface ApiEnvelope<T> {
  status?: string;
  message?: string;
  data: T;
}

export interface CommercialClientStatus {
  commercialUsername: string;
  active: number;
  dormant: number;
  archived: number;
  pending: number;
  total: number;
  renewedThisCycle: number;
  renewalRatePercent: number;
}

export interface ClientStatusInsights {
  global: CommercialClientStatus;
  perCommercial: CommercialClientStatus[];
}

export interface PackBreakdownRow {
  packId: number;
  code: string;
  name: string;
  status: string;
  enrolledCount: number;
  quota: number | null;
  packPrice: number;
  retailValue: number;
  totalCommittedRevenue: number;
  totalDiscountGranted: number;
  estimatedTotalMargin: number | null;
}

export interface PackDashboardSummary {
  sessionId: number | null;
  totalPacks: number;
  publishedPacks: number;
  packEnrolledMembers: number;
  freeFormulaMembers: number;
  reachedCount: number;
  onTrackCount: number;
  behindCount: number;
  totalPackCommittedRevenue: number;
  totalDiscountGranted: number;
  estimatedTotalMargin: number | null;
  packs: PackBreakdownRow[];
}

export interface ContractDeadline {
  contractId: number;
  contractNumber: string;
  staffMemberId: number;
  staffFullName: string;
  agencyId: number | null;
  kind: 'CONTRACT_END' | 'PROBATION_END' | string;
  dueDate: string;
  daysLeft: number;
}

export interface PayrollLedgerRun {
  runId: number;
  reference: string;
  agencyId: number | null;
  status: string;
  staffCount: number;
  totalGross: number;
  totalDeductions: number;
  totalNet: number;
  totalPaid: number;
}

export interface PayrollLedgerSummary {
  payrollMonth: string;
  runCount: number;
  staffCount: number;
  totalGross: number;
  totalDeductions: number;
  totalNet: number;
  totalPaid: number;
  remainingToPay: number;
  runs: PayrollLedgerRun[];
}

export interface PayrollOutstandingSummary {
  advancesCount: number;
  advancesAmount: number;
  loansCount: number;
  loansRemainingAmount: number;
  totalOutstanding: number;
}

export interface AgentProfitability {
  rank: number;
  commercialUsername: string;
  salesAmount: number;
  collectedAmount: number;
  generatedMargin: number;
  variableCost: number | null;
  netContribution: number | null;
  marginToCostRatio: number | null;
}

@Injectable({
  providedIn: 'root',
})
export class PilotageInsightsApiService {
  private readonly http = inject(HttpClient);
  private readonly insightsUrl = `${environment.apiUrl}/api/v1/pilotage/insights`;
  private readonly biAgentsUrl = `${environment.apiUrl}/api/v1/bi/agents`;

  getClientStatusInsights(agencyId?: number): Observable<ClientStatusInsights> {
    let params = new HttpParams();
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<ApiEnvelope<ClientStatusInsights>>(`${this.insightsUrl}/clients`, { params })
      .pipe(map((res) => res.data));
  }

  getPackSummary(sessionId?: number): Observable<PackDashboardSummary> {
    let params = new HttpParams();
    if (sessionId != null) {
      params = params.set('sessionId', String(sessionId));
    }
    return this.http
      .get<ApiEnvelope<PackDashboardSummary>>(`${this.insightsUrl}/packs`, { params })
      .pipe(map((res) => res.data));
  }

  getContractSchedule(horizonDays = 90, agencyId?: number): Observable<ContractDeadline[]> {
    let params = new HttpParams().set('horizonDays', String(horizonDays));
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<ApiEnvelope<ContractDeadline[]>>(`${this.insightsUrl}/staff/contracts`, { params })
      .pipe(map((res) => res.data));
  }

  getPayrollLedger(month?: string, agencyId?: number): Observable<PayrollLedgerSummary> {
    let params = new HttpParams();
    if (month) {
      params = params.set('month', month);
    }
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<ApiEnvelope<PayrollLedgerSummary>>(`${this.insightsUrl}/payroll/ledger`, { params })
      .pipe(map((res) => res.data));
  }

  getPayrollOutstanding(agencyId?: number): Observable<PayrollOutstandingSummary> {
    let params = new HttpParams();
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<ApiEnvelope<PayrollOutstandingSummary>>(`${this.insightsUrl}/payroll/outstanding`, { params })
      .pipe(map((res) => res.data));
  }

  getAgentProfitability(startDate?: string, endDate?: string, agencyId?: number): Observable<AgentProfitability[]> {
    let params = new HttpParams();
    if (startDate) {
      params = params.set('startDate', startDate);
    }
    if (endDate) {
      params = params.set('endDate', endDate);
    }
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<ApiEnvelope<AgentProfitability[]>>(`${this.biAgentsUrl}/profitability`, { params })
      .pipe(map((res) => res.data));
  }
}
