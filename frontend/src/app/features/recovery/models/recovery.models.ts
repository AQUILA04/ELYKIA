export type RecoveryVisitChannel = 'FIELD_VISIT' | 'PHONE_CALL' | 'WHATSAPP' | 'SMS';
export type RecoveryVisitOutcome =
  | 'PAID'
  | 'PROMISE_TO_PAY'
  | 'ABSENT'
  | 'REFUSAL'
  | 'UNREACHABLE'
  | 'DISPUTE'
  | 'MOVED'
  | 'OTHER';
export type RecoveryPromiseStatus = 'PENDING' | 'KEPT' | 'PARTIALLY_KEPT' | 'BROKEN' | 'CANCELLED';
export type RecoveryCaseStage =
  | 'NORMAL'
  | 'WATCHLIST'
  | 'PROMISE_ACTIVE'
  | 'UNREACHABLE'
  | 'DISPUTED'
  | 'LITIGATION'
  | 'WRITE_OFF_PROPOSED';
export type RmRemittanceStatus = 'SUBMITTED' | 'VALIDATED' | 'REJECTED';
export type RmCancelRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface AgingBucketView {
  code: string;
  label: string;
  minDays: number;
  maxDays: number | null;
  creditsCount: number;
  remainingAmount: number;
  sharePercent: number;
}

export interface AgingSummaryView {
  totalCreditsCount: number;
  totalRemainingAmount: number;
  buckets: AgingBucketView[];
}

export interface PreDelinquencyItemView {
  creditId: number;
  reference: string;
  clientName: string;
  clientPhone: string | null;
  quarter: string | null;
  commercialUsername: string;
  expectedEndDate: string;
  daysToDue: number;
  totalAmount: number;
  paidAmount: number;
  remainingAmount: number;
  paidRatioPercent: number;
  riskReason: string;
}

export interface RiskMatrixRowView {
  key: string;
  label: string;
  lateCreditsCount: number;
  lateRemainingAmount: number;
  pendingEcartsCount: number;
  brokenPromisesCount: number;
}

export interface RiskMatrixView {
  byCommercial: RiskMatrixRowView[];
  byQuarter: RiskMatrixRowView[];
}

export interface TourHistoryItemView {
  planId: number;
  planDate: string;
  recoveryManagerUsername: string;
  status: string;
  commercialUsernames: string[];
  quarters: string[];
  visitsCount: number;
  operationsCount: number;
  collectedAmount: number;
}

export interface CollectorStatView {
  commercialUsername: string;
  lateCount: number;
  totalRemaining: number;
  hasTontine?: boolean;
}

export interface FieldDayPlanView {
  id: number;
  planDate: string;
  status: string;
  commercialUsernames: string[];
  quarters: string[];
}

export interface CreateVisitRequest {
  creditId: number;
  visitDate?: string;
  channel: RecoveryVisitChannel;
  outcome: RecoveryVisitOutcome;
  note?: string;
  promisedAmount?: number;
  promiseDueDate?: string;
}

export interface VisitView {
  id: number;
  syncUid: string;
  creditId: number;
  recoveryManagerUsername: string;
  commercialUsername: string;
  visitDate: string;
  channel: RecoveryVisitChannel;
  outcome: RecoveryVisitOutcome;
  note: string | null;
  createdPromiseId: number | null;
}

export interface PromiseView {
  id: number;
  creditId: number;
  recoveryManagerUsername: string;
  commercialUsername: string;
  clientName: string;
  creditReference: string;
  promisedAmount: number;
  dueDate: string;
  status: RecoveryPromiseStatus;
  resolvedAt: string | null;
  amountRealized: number;
  note: string | null;
}

export interface CaseStatusView {
  creditId: number;
  clientName: string;
  creditReference: string;
  commercialUsername: string;
  stage: RecoveryCaseStage;
  assignedRmUsername: string | null;
  escalatedAt: string | null;
  escalatedBy: string | null;
  escalationReason: string | null;
  managerDecision: string | null;
  managerDecidedBy: string | null;
  managerDecidedAt: string | null;
}

export interface CommercialBreakdownItem {
  commercialUsername: string;
  operationsCount: number;
  amount: number;
}

export interface PendingOperationItem {
  id: number;
  reference: string;
  receiptNumber: string | null;
  authenticityCode: string | null;
  operationDate: string;
  creditId: number;
  creditReference: string;
  clientName: string;
  commercialUsername: string;
  amountCollected: number;
  partial: boolean;
}

export interface PendingBalanceView {
  recoveryManagerUsername: string;
  agencyId: number | null;
  operationsCount: number;
  totalCashInHand: number;
  byCommercial: CommercialBreakdownItem[];
  operations: PendingOperationItem[];
}

export interface RemittanceView {
  id: number;
  reference: string;
  authenticityCode: string;
  recoveryManagerUsername: string;
  businessDate: string;
  operationsCount: number;
  expectedAmount: number;
  declaredAmount: number;
  receivedAmount: number | null;
  gapAmount: number | null;
  commercialBreakdown: CommercialBreakdownItem[];
  status: RmRemittanceStatus;
  receivedBy: string | null;
  receivedAt: string | null;
  rejectionReason: string | null;
  note: string | null;
}

export interface CancelRequestView {
  id: number;
  operationId: number;
  creditId: number;
  creditReference: string;
  clientName: string;
  amountCollected: number;
  requestedBy: string;
  requestedAt: string;
  reason: string;
  status: RmCancelRequestStatus;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
}

export interface PageResult<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
