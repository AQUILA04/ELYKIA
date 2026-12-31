import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@env/environment';
import {
  AmendmentPayload,
  StaffContractAmendment,
  ContractCreatePayload,
  MyRemunerationView,
  PayrollActivityType,
  PayrollDailyEarning,
  PayrollDispute,
  PayrollDisputeStatus,
  PayrollPayslip,
  PayrollRateOverride,
  PayrollRoleScale,
  PayrollRun,
  PayrollSalaryAdvance,
  PayrollScaleRule,
  SimulationResult,
  StaffContract,
  StaffMember,
  StaffPaymentMode,
  StaffReferences,
  StaffStatus,
  StaffWritePayload,
} from '../models/staff-payroll.models';

@Injectable({ providedIn: 'root' })
export class StaffPayrollApiService {
  private readonly http = inject(HttpClient);
  private readonly staffBase = `${environment.apiUrl}/api/v2/staff`;
  private readonly payrollBase = `${environment.apiUrl}/api/v2/payroll`;

  getReferences(): Observable<StaffReferences> {
    return this.http.get<StaffReferences>(`${this.staffBase}/references`);
  }

  listStaff(filters?: { status?: StaffStatus; jobRoleCode?: string; search?: string }): Observable<StaffMember[]> {
    let params = new HttpParams();
    if (filters?.status) params = params.set('status', filters.status);
    if (filters?.jobRoleCode) params = params.set('jobRoleCode', filters.jobRoleCode);
    if (filters?.search?.trim()) params = params.set('search', filters.search.trim());
    return this.http.get<StaffMember[]>(this.staffBase, { params });
  }

  findStaffByUserId(userId: number): Observable<StaffMember | null> {
    return this.http.get<StaffMember | null>(`${this.staffBase}/by-user/${userId}`);
  }

  createStaff(payload: StaffWritePayload): Observable<StaffMember> {
    return this.http.post<StaffMember>(this.staffBase, payload);
  }

  suspendStaff(id: number, reason: string): Observable<StaffMember> {
    return this.http.post<StaffMember>(`${this.staffBase}/${id}/suspend`, { reason });
  }

  reactivateStaff(id: number, reason?: string): Observable<StaffMember> {
    return this.http.post<StaffMember>(`${this.staffBase}/${id}/reactivate`, { reason });
  }

  listContracts(staffMemberId?: number): Observable<StaffContract[]> {
    let params = new HttpParams();
    if (staffMemberId != null) params = params.set('staffMemberId', staffMemberId);
    return this.http.get<StaffContract[]>(`${this.staffBase}/contracts`, { params });
  }

  createContract(staffMemberId: number, payload: ContractCreatePayload): Observable<StaffContract> {
    return this.http.post<StaffContract>(`${this.staffBase}/${staffMemberId}/contracts`, payload);
  }

  validateContract(contractId: number): Observable<StaffContract> {
    return this.http.post<StaffContract>(`${this.staffBase}/contracts/${contractId}/validate`, {});
  }

  importContracts(file: File): Observable<{ created: Array<{ id: number; contractNumber: string; matricule: string }>; errors: Array<{ line: number; message: string }> }> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<{ created: Array<{ id: number; contractNumber: string; matricule: string }>; errors: Array<{ line: number; message: string }> }>(
      `${this.staffBase}/contracts/import`,
      body,
    );
  }

  getContract(contractId: number): Observable<StaffContract> {
    return this.http.get<StaffContract>(`${this.staffBase}/contracts/${contractId}`);
  }

  listAmendments(contractId: number): Observable<StaffContractAmendment[]> {
    return this.http.get<StaffContractAmendment[]>(`${this.staffBase}/contracts/${contractId}/amendments`);
  }

  createAmendment(contractId: number, payload: AmendmentPayload): Observable<StaffContractAmendment> {
    return this.http.post<StaffContractAmendment>(`${this.staffBase}/contracts/${contractId}/amendments`, payload);
  }

  decideAmendment(amendmentId: number, approved: boolean, decisionNote: string): Observable<StaffContractAmendment> {
    return this.http.post<StaffContractAmendment>(`${this.staffBase}/contracts/amendments/${amendmentId}/decide`, {
      approved,
      decisionNote,
    });
  }

  // ─── Payroll Scales ────────────────────────────────────────────────────────
  listScales(): Observable<PayrollRoleScale[]> {
    return this.http.get<PayrollRoleScale[]>(`${this.payrollBase}/scales`);
  }

  createScale(payload: {
    code: string;
    name: string;
    jobRoleCode: string;
    effectiveFrom: string;
    lateGraceDays?: number | null;
    rules: PayrollScaleRule[];
  }): Observable<PayrollRoleScale> {
    return this.http.post<PayrollRoleScale>(`${this.payrollBase}/scales`, payload);
  }

  activateScale(id: number): Observable<PayrollRoleScale> {
    return this.http.post<PayrollRoleScale>(`${this.payrollBase}/scales/${id}/activate`, {});
  }

  simulateScale(payload: {
    scaleId?: number;
    jobRoleCode?: string;
    volumes: Partial<Record<PayrollActivityType, number>>;
  }): Observable<SimulationResult> {
    return this.http.post<SimulationResult>(`${this.payrollBase}/scales/simulate`, payload);
  }

  listRateOverrides(contractId: number): Observable<PayrollRateOverride[]> {
    const params = new HttpParams().set('contractId', contractId);
    return this.http.get<PayrollRateOverride[]>(`${this.payrollBase}/scales/overrides`, { params });
  }

  createRateOverride(payload: Omit<PayrollRateOverride, 'id'>): Observable<PayrollRateOverride> {
    return this.http.post<PayrollRateOverride>(`${this.payrollBase}/scales/overrides`, payload);
  }

  stopRateOverride(id: number): Observable<PayrollRateOverride> {
    return this.http.post<PayrollRateOverride>(`${this.payrollBase}/scales/overrides/${id}/stop`, {});
  }

  // ─── Daily Earnings & Advances ─────────────────────────────────────────────
  listDailyEarnings(from?: string, to?: string): Observable<PayrollDailyEarning[]> {
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<PayrollDailyEarning[]>(`${this.payrollBase}/daily-earnings`, { params });
  }

  listAdvances(month?: string): Observable<PayrollSalaryAdvance[]> {
    let params = new HttpParams();
    if (month) params = params.set('month', month);
    return this.http.get<PayrollSalaryAdvance[]>(`${this.payrollBase}/advances`, { params });
  }

  decideAdvance(id: number, approved: boolean): Observable<PayrollSalaryAdvance> {
    return this.http.post<PayrollSalaryAdvance>(`${this.payrollBase}/advances/${id}/decide`, { approved });
  }

  disburseAdvance(id: number): Observable<PayrollSalaryAdvance> {
    return this.http.post<PayrollSalaryAdvance>(`${this.payrollBase}/advances/${id}/disburse`, {});
  }

  listLoans(): Observable<Array<{ id: number; staffMemberId: number; principalAmount: number; remainingAmount: number; status: string }>> {
    return this.http.get<Array<{ id: number; staffMemberId: number; principalAmount: number; remainingAmount: number; status: string }>>(
      `${this.payrollBase}/loans`,
    );
  }

  listDeductions(month?: string): Observable<Array<{ id: number; staffMemberId: number; label: string; amount: number; status: string }>> {
    let params = new HttpParams();
    if (month) params = params.set('month', month);
    return this.http.get<Array<{ id: number; staffMemberId: number; label: string; amount: number; status: string }>>(
      `${this.payrollBase}/deductions`,
      { params },
    );
  }

  scheduleSalaryDeduction(debtId: number, amount?: number, payrollMonth?: string): Observable<unknown> {
    return this.http.post(`${this.payrollBase}/debts/${debtId}/salary-deduction`, { amount, payrollMonth });
  }

  payslipPdf(payslipId: number): Observable<Blob> {
    return this.http.get(`${this.payrollBase}/payslips/${payslipId}/pdf`, { responseType: 'blob' });
  }

  ledgerPdf(runId: number): Observable<Blob> {
    return this.http.get(`${this.payrollBase}/runs/${runId}/ledger.pdf`, { responseType: 'blob' });
  }

  verifyPayslip(code: string): Observable<PayrollPayslip> {
    const params = new HttpParams().set('code', code);
    return this.http.get<PayrollPayslip>(`${this.payrollBase}/payslips/verify`, { params });
  }

  createExitSettlement(payload: {
    staffMemberId: number;
    exitDate: string;
    exitReason: string;
    proratedSalary?: number;
    unpaidCommissions?: number;
    exitIndemnity?: number;
  }): Observable<{ id: number; status: string; netExitAmount: number }> {
    return this.http.post<{ id: number; status: string; netExitAmount: number }>(`${this.payrollBase}/exit-settlements`, {
      ...payload,
      chkContractTerminated: false,
      chkAccountRevoked: false,
      chkStockReturned: false,
      chkCashGapsCleared: false,
      chkCreditBalanceRefunded: false,
      chkLoansAndDebtsSettled: false,
    });
  }

  validateExitSettlement(id: number): Observable<{ id: number; status: string; netExitAmount: number }> {
    return this.http.post<{ id: number; status: string; netExitAmount: number }>(
      `${this.payrollBase}/exit-settlements/${id}/validate`,
      {},
    );
  }

  exitPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.payrollBase}/exit-settlements/${id}/pdf`, { responseType: 'blob' });
  }

  // ─── Payroll Runs & Payslips ───────────────────────────────────────────────
  listRuns(): Observable<PayrollRun[]> {
    return this.http.get<PayrollRun[]>(`${this.payrollBase}/runs`);
  }

  prepareRun(payrollMonth: string, notes?: string): Observable<PayrollRun> {
    return this.http.post<PayrollRun>(`${this.payrollBase}/runs/prepare`, { payrollMonth, notes });
  }

  validateRun(runId: number): Observable<PayrollRun> {
    return this.http.post<PayrollRun>(`${this.payrollBase}/runs/${runId}/validate`, {});
  }

  listPayslips(runId: number): Observable<PayrollPayslip[]> {
    return this.http.get<PayrollPayslip[]>(`${this.payrollBase}/runs/${runId}/payslips`);
  }

  payPayslip(payslipId: number, paymentMode: StaffPaymentMode, amount?: number): Observable<unknown> {
    return this.http.post(`${this.payrollBase}/payslips/${payslipId}/pay`, { paymentMode, amount });
  }

  // ─── Self-Service (RG-28) ──────────────────────────────────────────────────
  getMyProfile(): Observable<{ member: StaffMember; activeContract: StaffContract | null }> {
    return this.http.get<{ member: StaffMember; activeContract: StaffContract | null }>(`${this.staffBase}/my-profile`);
  }

  getMyRemuneration(month?: string): Observable<MyRemunerationView> {
    let params = new HttpParams();
    if (month) params = params.set('month', month);
    return this.http.get<MyRemunerationView>(`${this.payrollBase}/my-remuneration`, { params });
  }

  // ─── Contestations de gain (RG-31) ─────────────────────────────────────────
  listMyDisputes(): Observable<PayrollDispute[]> {
    return this.http.get<PayrollDispute[]>(`${this.payrollBase}/my-remuneration/disputes`);
  }

  openMyDispute(dailyEarningId: number, reason: string, expectedAmount?: number | null): Observable<PayrollDispute> {
    return this.http.post<PayrollDispute>(`${this.payrollBase}/my-remuneration/disputes`, {
      dailyEarningId,
      reason,
      expectedAmount: expectedAmount ?? null,
    });
  }

  listDisputes(status?: PayrollDisputeStatus): Observable<PayrollDispute[]> {
    let params = new HttpParams();
    if (status) params = params.set('status', status);
    return this.http.get<PayrollDispute[]>(`${this.payrollBase}/disputes`, { params });
  }

  resolveDispute(
    id: number,
    decision: { approved: boolean; resolutionNote?: string; adjustmentAmount?: number | null },
  ): Observable<PayrollDispute> {
    return this.http.post<PayrollDispute>(`${this.payrollBase}/disputes/${id}/resolve`, decision);
  }

  requestMyAdvance(payrollMonth: string, amount: number, reason: string): Observable<PayrollSalaryAdvance> {
    return this.http.post<PayrollSalaryAdvance>(`${this.payrollBase}/my-remuneration/advances`, {
      payrollMonth,
      amount,
      reason,
    });
  }
}
