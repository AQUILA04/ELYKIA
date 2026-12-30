import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

export interface CommercialDayRow {
  commercialUsername: string;
  businessDate: string;
  state: string;
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
}

export interface CommercialDaySummary {
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
  unsettledDays: number;
  settledDays: number;
}

export interface CommercialDayDetail {
  day: CommercialDayRow;
  entries: { category: string; amount: number; sourceType: string; sourceId: string; businessDate: string }[];
}

export interface DaySheet {
  signed: boolean;
  commercialUsername: string;
  businessDate: string;
  credit: number;
  tontine: number;
  adhesion: number;
  fieldControl: number;
  tontineMembershipFee: number;
  note: string | null;
  signedAt: string | null;
}

export interface OpenCommercial {
  commercialUsername: string;
  amountDue: number;
  amountDeposited: number;
  gapAmount: number;
}

export interface DepositDayRemaining {
  businessDate: string;
  state: string;
  credit: number;
  tontine: number;
  adhesion: number;
  tontineMembershipFee: number;
  fieldControl: number;
  remaining: number;
}

export interface DepositAllocation {
  businessDate: string;
  category: string;
  amount: number;
}

export interface DepositPreview {
  commercialUsername: string;
  expected: number;
  counted: number;
  surplusAmount: number;
  days: DepositDayRemaining[];
  proposed: DepositAllocation[];
}

export interface FinanceDeposit {
  id: number;
  receiptNumber: string;
  authenticityCode: string;
  commercialUsername: string;
  businessDate: string;
  receivedAt: string;
  receivedBy: string;
  status: string;
  amount: number;
  surplusAmount: number;
  cancellationReason: string | null;
}

export interface FinanceDepositDetail {
  deposit: FinanceDeposit;
  payments: { mode: string; amount: number; reference: string | null }[];
  bills: { faceValue: number; kind: string; quantity: number; amount: number }[];
  allocations: DepositAllocation[];
}

export interface DepositVerification {
  authentic: boolean;
  message: string;
  deposit: FinanceDepositDetail | null;
}

export interface ReceiveDepositPayload {
  commercialUsername: string;
  idempotencyKey: string;
  bills: { faceValue: number; kind: string; quantity: number }[];
  mobilePayments: { mode: string; amount: number; reference: string }[];
  allocations: DepositAllocation[];
}

@Injectable({ providedIn: 'root' })
export class FinanceDeskService {
  private readonly http = inject(HttpClient);
  private readonly days = `${environment.apiUrl}/api/v2/finance/commercial-days`;
  private readonly deposits = `${environment.apiUrl}/api/v2/finance/deposits`;
  private readonly treasury = `${environment.apiUrl}/api/v2/finance/treasury`;
  private readonly api = `${environment.apiUrl}/api/v2/finance`;

  listDays(date: string, page: number, size: number): Observable<ElyPage<CommercialDayRow>> {
    const params = new HttpParams().set('date', date).set('page', page).set('size', size);
    return this.http.get<ElyPage<CommercialDayRow>>(this.days, { params });
  }

  daySummary(date: string): Observable<CommercialDaySummary> {
    return this.http.get<CommercialDaySummary>(`${this.days}/summary`, { params: { date } });
  }

  day(username: string, date: string): Observable<CommercialDayDetail> {
    return this.http.get<CommercialDayDetail>(`${this.days}/${encodeURIComponent(username)}/${date}`);
  }

  daySheet(username: string, date: string): Observable<DaySheet> {
    const params = new HttpParams().set('username', username).set('date', date);
    return this.http.get<DaySheet>(`${this.api}/day-sheets`, { params });
  }

  openCommercials(): Observable<OpenCommercial[]> {
    return this.http.get<OpenCommercial[]>(`${this.deposits}/open-commercials`);
  }

  preview(payload: ReceiveDepositPayload): Observable<DepositPreview> {
    return this.http.post<DepositPreview>(`${this.deposits}/preview`, payload);
  }

  receive(payload: ReceiveDepositPayload): Observable<FinanceDepositDetail> {
    return this.http.post<FinanceDepositDetail>(this.deposits, payload);
  }

  listDeposits(date: string | null, page: number, size: number): Observable<ElyPage<FinanceDeposit>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (date) {
      params = params.set('date', date);
    }
    return this.http.get<ElyPage<FinanceDeposit>>(this.deposits, { params });
  }

  deposit(id: number): Observable<FinanceDepositDetail> {
    return this.http.get<FinanceDepositDetail>(`${this.deposits}/${id}`);
  }

  receiptPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.deposits}/${id}/receipt.pdf`, { responseType: 'blob' });
  }

  cancel(id: number, reason: string): Observable<FinanceDepositDetail> {
    return this.http.post<FinanceDepositDetail>(`${this.deposits}/${id}/cancellations`, { reason });
  }

  verify(code: string): Observable<DepositVerification> {
    return this.http.get<DepositVerification>(`${this.deposits}/verify`, { params: { code } });
  }

  accounts(): Observable<TreasuryAccount[]> {
    return this.http.get<TreasuryAccount[]>(`${this.treasury}/accounts`);
  }

  openBank(label: string, externalReference: string): Observable<TreasuryAccount> {
    return this.http.post<TreasuryAccount>(`${this.treasury}/accounts`, { label, externalReference });
  }

  movements(page: number, size: number): Observable<ElyPage<TreasuryMovement>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ElyPage<TreasuryMovement>>(`${this.treasury}/movements`, { params });
  }

  transfer(payload: TreasuryTransfer, file: File | null): Observable<TreasuryMovement> {
    return this.http.post<TreasuryMovement>(`${this.treasury}/transfers`, formData(payload, file));
  }

  countCash(payload: CashCountPayload): Observable<CashCountResult> {
    return this.http.post<CashCountResult>(`${this.treasury}/counts`, payload);
  }

  pendingSessions(): Observable<SessionRemittance[]> {
    return this.http.get<SessionRemittance[]>(`${this.api}/session-remittances/pending`);
  }

  receiveSession(id: number, payload: ReceiveSessionPayload): Observable<SessionRemittance> {
    return this.http.post<SessionRemittance>(`${this.api}/session-remittances/${id}/receive`, payload);
  }

  previewRemittance(start: string, end: string): Observable<RemittancePreview> {
    const params = new HttpParams().set('start', start).set('end', end);
    return this.http.get<RemittancePreview>(`${this.api}/remittances/preview`, { params });
  }

  remittances(page: number, size: number): Observable<ElyPage<ManagerRemittance>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ElyPage<ManagerRemittance>>(`${this.api}/remittances`, { params });
  }

  submitRemittance(payload: SubmitRemittancePayload): Observable<ManagerRemittance> {
    return this.http.post<ManagerRemittance>(`${this.api}/remittances`, payload);
  }

  receiveRemittance(id: number, recountedAmount: number, note: string): Observable<ManagerRemittance> {
    return this.http.post<ManagerRemittance>(`${this.api}/remittances/${id}/receive`, { recountedAmount, note });
  }

  declareRemittance(payload: DeclareRemittancePayload): Observable<ManagerRemittance> {
    return this.http.post<ManagerRemittance>(`${this.api}/remittances/declared`, payload);
  }

  agencySheet(date: string): Observable<AgencyClosureSheet> {
    return this.http.get<AgencyClosureSheet>(`${this.api}/agency-closure`, { params: { date } });
  }

  closeCashAccount(payload: CloseCashAccountPayload): Observable<CashAccountClosure> {
    return this.http.post<CashAccountClosure>(`${this.api}/agency-closure/accounts`, payload);
  }

  agencyPdf(date: string): Observable<Blob> {
    return this.http.get(`${this.api}/agency-closure/sheet.pdf`, { params: { date }, responseType: 'blob' });
  }

  closeAgencyDay(date: string, note: string): Observable<unknown> {
    return this.http.post(`${environment.apiUrl}/api/v2/sales/day-closures/${date}/close`, { note });
  }

  gaps(page: number, size: number): Observable<ElyPage<CashGap>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ElyPage<CashGap>>(`${this.api}/gaps`, { params });
  }

  decideGap(id: number, decision: string, deferUntil: string, note: string): Observable<CashGap> {
    return this.http.post<CashGap>(`${this.api}/gaps/${id}/decisions`, { decision, deferUntil: deferUntil || null, note });
  }

  creditBalances(): Observable<CreditBalance[]> {
    return this.http.get<CreditBalance[]>(`${this.api}/credit-balances`);
  }

  refundCredit(payload: RefundCreditPayload): Observable<CreditBalance> {
    return this.http.post<CreditBalance>(`${this.api}/credit-balances/refunds`, payload);
  }

  expenseTypes(): Observable<ExpenseTypeRow[]> {
    return this.http.get<ExpenseTypeRow[]>(`${this.api}/expense-types`);
  }

  expenses(page: number, size: number): Observable<ElyPage<PaidExpense>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ElyPage<PaidExpense>>(`${this.api}/expenses`, { params });
  }

  payExpense(payload: PayExpensePayload, file: File | null): Observable<PaidExpense> {
    return this.http.post<PaidExpense>(`${this.api}/expenses`, formData(payload, file));
  }

  openDocument(url: string): Observable<Blob> {
    return this.http.get(url, { responseType: 'blob' });
  }

  expenseReceiptUrl(id: number): string {
    return `${this.api}/expenses/${id}/receipt`;
  }

  slipUrl(id: number): string {
    return `${this.treasury}/movements/${id}/slip`;
  }

  updateExpenseType(id: number, payload: ExpenseTypeSettings): Observable<ExpenseTypeRow> {
    return this.http.put<ExpenseTypeRow>(`${this.api}/expense-types/${id}`, payload);
  }

  cancelExpense(id: number, reason: string): Observable<PaidExpense> {
    return this.http.post<PaidExpense>(`${this.api}/expenses/${id}/cancellations`, { reason });
  }

  dashboard(): Observable<FinanceDashboard> {
    return this.http.get<FinanceDashboard>(`${this.api}/dashboard`);
  }

  monthClosure(month: string): Observable<MonthClosure> {
    return this.http.get<MonthClosure>(`${this.api}/month-closures/${month}`);
  }

  closeMonth(month: string, statementBalance: number, note: string): Observable<MonthClosure> {
    return this.http.post<MonthClosure>(`${this.api}/month-closures/${month}/close`, { statementBalance, note });
  }

  reopenMonth(month: string, reason: string): Observable<MonthClosure> {
    return this.http.post<MonthClosure>(`${this.api}/month-closures/${month}/reopen`, { reason });
  }

  monthPdfUrl(month: string): string {
    return `${this.api}/month-closures/${month}/sheet.pdf`;
  }

  monthExcelUrl(month: string): string {
    return `${this.api}/month-closures/${month}/sheet.xlsx`;
  }
}

export function fcfa(value: number | null | undefined): string {
  return `${new Intl.NumberFormat('fr-FR').format(Math.round(value ?? 0))} F`;
}

export function apiMessage(error: unknown, fallback: string): string {
  const body = (error as { error?: { message?: string } | string })?.error;
  if (typeof body === 'string' && body.trim()) {
    return body;
  }
  if (body && typeof body === 'object' && body.message) {
    return body.message;
  }
  return fallback;
}

export const CATEGORY_LABEL: Record<string, string> = {
  CREDIT: 'Crédit',
  TONTINE: 'Tontine',
  ADHESION: 'Adhésions',
  TONTINE_MEMBERSHIP_FEE: "Droit d'entrée tontine",
  FIELD_CONTROL: 'Contrôle terrain',
};

export const DENOMINATIONS: { faceValue: number; kind: 'BILL' | 'COIN'; label: string; image: string }[] = [
  { faceValue: 10000, kind: 'BILL', label: '10 000', image: 'assets/images/money/b10000.jpg' },
  { faceValue: 5000, kind: 'BILL', label: '5 000', image: 'assets/images/money/b5000.jpg' },
  { faceValue: 2000, kind: 'BILL', label: '2 000', image: 'assets/images/money/b2000.jpg' },
  { faceValue: 1000, kind: 'BILL', label: '1 000', image: 'assets/images/money/b1000.jpg' },
  { faceValue: 500, kind: 'BILL', label: '500', image: 'assets/images/money/b500.jpg' },
  { faceValue: 500, kind: 'COIN', label: '500', image: 'assets/images/money/p500.jpg' },
  { faceValue: 250, kind: 'COIN', label: '250', image: 'assets/images/money/p250.jpg' },
  { faceValue: 200, kind: 'COIN', label: '200', image: 'assets/images/money/p200.jpg' },
  { faceValue: 100, kind: 'COIN', label: '100', image: 'assets/images/money/p100.jpg' },
  { faceValue: 50, kind: 'COIN', label: '50', image: 'assets/images/money/p50.jpg' },
  { faceValue: 25, kind: 'COIN', label: '25', image: 'assets/images/money/p25.jpg' },
];

export interface TreasuryAccount {
  id: number;
  kind: string;
  label: string;
  externalReference: string | null;
  balance: number;
  attention: boolean;
  attentionMessage: string | null;
}

export interface TreasuryMovement {
  id: number;
  businessDate: string;
  fromLabel: string | null;
  toLabel: string | null;
  amount: number;
  nature: string;
  reference: string | null;
  note: string | null;
  recordedBy: string;
  slipStored: boolean;
}

export interface TreasuryTransfer {
  fromAccountId: number;
  toAccountId: number;
  amount: number;
  nature: string;
  reference: string;
  note: string;
}

export interface CashCountPayload {
  accountId: number;
  businessDate: string;
  lines: { faceValue: number; kind: string; quantity: number }[];
  countedAmount: number | null;
  note: string;
}

export interface CashCountResult {
  countedAmount: number;
  calculatedAmount: number;
  gapAmount: number;
}

export interface SessionRemittance {
  id: number;
  sessionId: number;
  cashierUsername: string;
  businessDate: string;
  expectedCash: number;
  expectedFlooz: number;
  expectedMixx: number;
  status: string;
}

export interface ReceiveSessionPayload {
  recountedCash: number;
  recountedFlooz: number;
  recountedMixx: number;
  note: string;
}

export interface RemittancePreview {
  periodStart: string;
  periodEnd: string;
  calculatedAmount: number;
  expenseAmount: number;
  expenses: RemittanceExpenseLine[];
}

export interface RemittanceExpenseLine {
  expenseId: number;
  typeName: string;
  amount: number;
  beneficiary: string;
  receiptStored: boolean;
}

export interface ManagerRemittance {
  id: number;
  periodStart: string;
  periodEnd: string;
  calculatedAmount: number;
  countedAmount: number;
  recountedAmount: number | null;
  gapNote: string | null;
  status: string;
  declaredByManager: boolean;
  submittedBy: string;
  receivedBy: string | null;
  documentNumber?: string | null;
}

export interface SubmitRemittancePayload {
  periodStart: string;
  periodEnd: string;
  countedAmount: number;
  note: string;
}

export interface DeclareRemittancePayload extends SubmitRemittancePayload {
  remitterUsername: string;
}

export const MOVEMENT_LABEL: Record<string, string> = {
  COMMERCIAL_DEPOSIT: 'Versement commercial',
  DEPOSIT_REVERSAL: 'Annulation de versement',
  RM_CASH_REMITTANCE: 'Remise chef de recouvrement',
  SESSION_REMITTANCE: 'Remise de caisse',
  MANAGER_REMITTANCE: 'Remise au coffre',
  BANK_DEPOSIT: 'Versement banque',
  BANK_WITHDRAWAL: 'Retrait banque',
  TRANSFER: 'Virement',
  COUNT_ADJUSTMENT: 'Ajustement de comptage',
  EXPENSE_PAYMENT: 'Dépense',
  EXPENSE_REVERSAL: 'Annulation de dépense',
  CREDIT_BALANCE_REFUND: 'Restitution d’avoir',
};

export const ACCOUNT_LABEL: Record<string, string> = {
  GUICHET: 'Guichet',
  COFFRE: 'Coffre',
  BANQUE: 'Banque',
  FLOOZ: 'Flooz',
  MIXX_BY_YAS: 'Mixx by Yas',
};

export interface AgencyDayCheck {
  code: string;
  label: string;
  blocking: boolean;
  ok: boolean;
  detail: string;
}

export interface CashAccountClosure {
  accountId: number;
  kind: string;
  label: string;
  calculatedAmount: number;
  countedAmount: number | null;
  gapAmount: number | null;
  closed: boolean;
  closedByAgency: boolean;
  note: string | null;
}

export interface AgencyClosureSheet {
  date: string;
  status: string;
  total: number;
  accounts: CashAccountClosure[];
  checks: AgencyDayCheck[];
}

export interface CloseCashAccountPayload {
  accountId: number;
  businessDate: string;
  countedAmount: number | null;
  lines: { faceValue: number; kind: string; quantity: number }[] | null;
  note: string;
}

export interface CashGap {
  id: number;
  commercialUsername: string;
  businessDate: string;
  amount: number;
  coveredAmount: number;
  remaining: number;
  status: string;
  decision: string | null;
  deferUntil: string | null;
  debtReference: string | null;
  note: string | null;
  overdue: boolean;
}

export interface CreditBalance {
  commercialUsername: string;
  balance: number;
}

export interface RefundCreditPayload {
  commercialUsername: string;
  amount: number;
  reason: string;
  note: string;
}

export interface ExpenseTypeRow {
  id: number;
  name: string;
  code: string;
  category: string;
  monthlyBudget: number | null;
  attachmentRequiredAbove: number | null;
  countsAsAgencyCharge: boolean;
}

export interface PaidExpense {
  id: number;
  typeName: string;
  amount: number;
  expenseDate: string;
  beneficiary: string;
  description: string;
  status: string;
  paidFromKind: string | null;
  receiptReference: string | null;
  remittanceId: number | null;
  receiptStored: boolean;
  budgetWarning: string | null;
  documentNumber?: string | null;
}

export interface PayExpensePayload {
  expenseTypeId: number;
  amount: number;
  expenseDate: string;
  beneficiary: string;
  description: string;
  accountKind: string;
  receiptReference: string;
}

export interface ExpenseTypeSettings {
  category: string;
  monthlyBudget: number | null;
  attachmentRequiredAbove: number | null;
  countsAsAgencyCharge: boolean;
}

export interface FinanceAttention {
  label: string;
  route: string;
}

export interface TreasuryBalance {
  kind: string;
  label: string;
  balance: number;
  countGap: number | null;
}

export interface FinanceDashboard {
  dueToday: number;
  depositedToday: number;
  unsettledCommercials: number;
  openGaps: number;
  openGapAmount: number;
  pendingSessions: number;
  pendingRemittances: number;
  yesterdayClosed: boolean;
  previousMonthClosed: boolean;
  accounts: TreasuryBalance[];
  attentions: FinanceAttention[];
}

export interface MonthCheck {
  code: string;
  label: string;
  blocking: boolean;
  passed: boolean;
}

export interface MonthClosure {
  month: string;
  status: string;
  bankBalance: number;
  statementBalance: number | null;
  gapAmount: number | null;
  gapNote: string | null;
  checks: MonthCheck[];
}

function formData(payload: object, file: File | null): FormData {
  const body = new FormData();
  body.append('request', new Blob([JSON.stringify(payload)], { type: 'application/json' }));
  if (file) {
    body.append('file', file, file.name);
  }
  return body;
}

export function openBlob(blob: Blob): void {
  const url = URL.createObjectURL(blob);
  window.open(url, '_blank');
  // L'onglet a déjà reçu le document : on libère la mémoire un peu plus tard.
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
