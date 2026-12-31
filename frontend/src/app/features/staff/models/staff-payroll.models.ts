export type StaffStatus = 'ACTIVE' | 'SUSPENDED' | 'ON_LEAVE' | 'EXITED';
export type StaffPaymentMode = 'CASH' | 'MOBILE_MONEY' | 'BANK_TRANSFER';
export type StaffRemunerationMode = 'FIXED_ONLY' | 'VARIABLE_ONLY' | 'FIXED_PLUS_VARIABLE' | 'STIPEND';
export type StaffContractStatus = 'DRAFT' | 'PENDING_VALIDATION' | 'ACTIVE' | 'EXPIRING_SOON' | 'SUSPENDED' | 'EXPIRED' | 'EXPIRED_NO_DECISION' | 'TERMINATED' | 'RENEWED';
export type PayrollScaleStatus = 'DRAFT' | 'ACTIVE' | 'ARCHIVED';
export type PayrollActivityType = 'CREDIT_RECOVERY' | 'RM_LATE_RECOVERY' | 'TONTINE_COLLECTION' | 'CASH_SALE' | 'CREDIT_SALE' | 'FIXED_BONUS' | 'RM_SHARED_RECOVERY' | 'TONTINE_ONLINE' | 'MEMBERSHIP_FEE';
export type PayrollRunStatus = 'DRAFT' | 'PREPARED' | 'VALIDATED' | 'PARTIALLY_PAID' | 'PAID' | 'CLOSED';

export interface StaffJobRoleRef {
  code: string;
  label: string;
  category: string;
}

export interface StaffContractTypeRef {
  code: string;
  label: string;
  requiresEndDate: boolean;
  defaultNoticeDays: number;
}

export interface StaffReferences {
  jobRoles: StaffJobRoleRef[];
  contractTypes: StaffContractTypeRef[];
}

export interface StaffMember {
  id: number;
  matricule: string;
  promoterId?: number | null;
  userId?: number | null;
  agencyId?: number | null;
  firstName: string;
  lastName: string;
  fullName: string;
  phoneNumber?: string | null;
  email?: string | null;
  jobRoleCode: string;
  hireDate?: string | null;
  status: StaffStatus;
  preferredPaymentMode: StaffPaymentMode;
  mobileMoneyNumber?: string | null;
  suspensionReason?: string | null;
  notes?: string | null;
}

export interface StaffContract {
  id: number;
  contractNumber: string;
  staffMemberId: number;
  agencyId?: number | null;
  contractTypeCode: string;
  jobRoleCode: string;
  remunerationMode: StaffRemunerationMode;
  baseSalary: number;
  currency: string;
  startDate: string;
  endDate?: string | null;
  probationEndDate?: string | null;
  status: StaffContractStatus;
  validatedBy?: string | null;
}

export interface StaffContractAmendment {
  id: number;
  staffContractId: number;
  amendmentNumber: number;
  effectiveDate: string;
  reason: string;
  newBaseSalary?: number | null;
  newJobRoleCode?: string | null;
  newRemunerationMode?: StaffRemunerationMode | null;
  newEndDate?: string | null;
  status: 'PENDING_VALIDATION' | 'APPROVED' | 'REJECTED';
  requestedBy: string;
  decidedBy?: string | null;
  decisionNote?: string | null;
}

export type AmendmentPayload = Pick<
  StaffContractAmendment,
  'effectiveDate' | 'reason' | 'newBaseSalary' | 'newJobRoleCode' | 'newRemunerationMode' | 'newEndDate'
>;

export interface StaffWritePayload {
  matricule?: string;
  agencyId?: number | null;
  firstName: string;
  lastName: string;
  phoneNumber?: string;
  email?: string;
  jobRoleCode: string;
  hireDate?: string;
  preferredPaymentMode?: StaffPaymentMode;
  mobileMoneyNumber?: string;
  notes?: string;
}

export interface ContractCreatePayload {
  contractTypeCode: string;
  jobRoleCode: string;
  remunerationMode: StaffRemunerationMode;
  baseSalary: number;
  startDate: string;
  endDate?: string | null;
  probationEndDate?: string | null;
  notes?: string;
}

export interface PayrollScaleRule {
  id?: number;
  activityType: PayrollActivityType;
  calcMode: 'PERCENTAGE' | 'FLAT_PER_OP' | 'TIERED';
  ratePercent: number;
  flatAmount: number;
  minThreshold: number;
  maxCap?: number | null;
}

export interface PayrollRoleScale {
  id: number;
  code: string;
  name: string;
  jobRoleCode: string;
  agencyId?: number | null;
  effectiveFrom: string;
  effectiveTo?: string | null;
  status: PayrollScaleStatus;
  lateGraceDays?: number | null;
  rules: PayrollScaleRule[];
}

export interface PayrollRateOverride {
  id: number;
  staffContractId: number;
  activityType: PayrollActivityType;
  overrideRate?: number | null;
  overrideFlat?: number | null;
  effectiveFrom: string;
  effectiveTo?: string | null;
  reason?: string | null;
}

export interface SimulationResult {
  scaleCode: string;
  scaleName: string;
  lines: Array<{
    activityType: PayrollActivityType;
    baseAmount: number;
    appliedRate: number;
    earnedAmount: number;
  }>;
  totalEarned: number;
}

export interface PayrollDailyEarning {
  id: number;
  staffMemberId: number;
  businessDate: string;
  grossVariable: number;
  adjustmentsTotal: number;
  netVariable: number;
  status: 'PROVISIONAL' | 'FROZEN';
  /** Part qui attend le versement à la caisse. */
  pendingAmount?: number;
}

export interface PayrollSalaryAdvance {
  id: number;
  staffMemberId: number;
  payrollMonth: string;
  amount: number;
  reason?: string | null;
  status: string;
  requestedBy: string;
}

export interface PayrollRun {
  id: number;
  reference: string;
  agencyId?: number | null;
  payrollMonth: string;
  status: PayrollRunStatus;
  staffCount: number;
  totalGross: number;
  totalDeductions: number;
  totalNet: number;
  totalPaid: number;
  preparedBy: string;
  validatedBy?: string | null;
}

export interface PayrollPayslip {
  id: number;
  payrollRunId: number;
  staffMemberId: number;
  payrollMonth: string;
  matricule: string;
  staffFullName: string;
  jobRoleCode: string;
  authenticityCode: string;
  baseSalaryProrated: number;
  variableEarnings: number;
  grossTotal: number;
  deductionsTotal: number;
  carriedOverDeductions: number;
  netPayable: number;
  paidAmount: number;
  paymentStatus: 'UNPAID' | 'PARTIAL' | 'PAID';
}

export type PayrollDisputeStatus = 'OPEN' | 'APPROVED' | 'REJECTED';

export interface PayrollDispute {
  id: number;
  dailyEarningId: number;
  staffMemberId: number;
  matricule?: string | null;
  staffFullName?: string | null;
  businessDate?: string | null;
  netVariable?: number | null;
  reason: string;
  expectedAmount?: number | null;
  status: PayrollDisputeStatus;
  resolutionNote?: string | null;
  adjustmentAmount?: number | null;
  resolvedBy?: string | null;
  resolvedAt?: string | null;
  createdAt: string;
}

export interface MyRemunerationView {
  staffMemberId: number;
  matricule: string;
  fullName: string;
  payrollMonth: string;
  baseSalary: number;
  variableEarningsMtd: number;
  pendingVariableMtd?: number;
  dailyEarnings: PayrollDailyEarning[];
  advances: PayrollSalaryAdvance[];
  payslips: PayrollPayslip[];
}
