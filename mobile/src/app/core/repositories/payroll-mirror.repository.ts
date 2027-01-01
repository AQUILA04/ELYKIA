import { capSQLiteSet } from '@capacitor-community/sqlite';
import { Injectable, inject } from '@angular/core';
import { DatabaseService } from '../services/database.service';
import { DayVolumes, estimateCommissionLikeServer } from '../utils/payroll-offline-estimator';

export interface PayrollSummaryCopy {
  commercialUsername: string;
  payrollMonth: string;
  staffMemberId?: number | null;
  matricule?: string | null;
  fullName?: string | null;
  baseSalary: number;
  variableEarningsMtd: number;
  /** Volumes du jour connus du serveur à la dernière lecture (JSON {date, volumes, counts}). */
  dayVolumes?: string | null;
  syncedAt?: string | null;
}

export interface PayrollActiveScaleRuleCopy {
  scaleCode: string;
  activityType: string;
  calcMode: 'PERCENTAGE' | 'FLAT_PER_OP' | 'TIERED';
  ratePercent: number;
  flatAmount: number;
  minThreshold: number;
  maxCap?: number | null;
  overrideRate?: number | null;
  overrideFlat?: number | null;
}

export interface PayrollDailyEarningCopy {
  id: number;
  commercialUsername: string;
  businessDate: string;
  grossVariable: number;
  adjustmentsTotal: number;
  netVariable: number;
  status: string;
  pendingAmount?: number;
  syncedAt?: string | null;
}

export interface PayrollPayslipCopy {
  id: number;
  commercialUsername: string;
  payrollMonth: string;
  grossTotal: number;
  deductionsTotal: number;
  netPayable: number;
  paidAmount: number;
  paymentStatus: string;
  authenticityCode?: string | null;
  pdfPath?: string | null;
  syncedAt?: string | null;
}

export interface PayrollStaffProfileCopy {
  commercialUsername: string;
  staffMemberId?: number | null;
  matricule?: string | null;
  fullName?: string | null;
  jobRoleCode?: string | null;
  phoneNumber?: string | null;
  email?: string | null;
  status?: string | null;
  contractNumber?: string | null;
  contractTypeCode?: string | null;
  remunerationMode?: string | null;
  baseSalary?: number | null;
  contractStartDate?: string | null;
  contractEndDate?: string | null;
  contractStatus?: string | null;
  syncedAt?: string | null;
}

export interface LocalAdvanceRequest {
  localId: string;
  commercialUsername: string;
  payrollMonth: string;
  amount: number;
  reason?: string | null;
  syncStatus: 'PENDING' | 'SYNCED' | 'ERROR';
  createdAt: string;
  lastError?: string | null;
}

/** Contestation d'un gain : saisie sur le téléphone ou relue du serveur. */
export interface PayrollDisputeCopy {
  localId: string;
  commercialUsername: string;
  serverId?: number | null;
  dailyEarningId: number;
  businessDate?: string | null;
  reason: string;
  expectedAmount?: number | null;
  status: 'OPEN' | 'APPROVED' | 'REJECTED';
  resolutionNote?: string | null;
  adjustmentAmount?: number | null;
  syncStatus: 'PENDING' | 'SYNCED' | 'ERROR';
  lastError?: string | null;
  createdAt: string;
}

/**
 * Dépôt local-first du miroir rémunération/paie du collaborateur connecté.
 * Toutes les lectures sont filtrées sur commercialUsername.
 */
@Injectable({ providedIn: 'root' })
export class PayrollMirrorRepository {
  private readonly dbService = inject(DatabaseService);

  private requireDb() {
    const db = this.dbService.getDb();
    if (!db) {
      throw new Error('Base SQLite locale non initialisée.');
    }
    return db;
  }

  async replaceRemunerationMirror(
    commercialUsername: string,
    summary: PayrollSummaryCopy,
    dailyEarnings: PayrollDailyEarningCopy[],
    payslips: PayrollPayslipCopy[],
    scaleRules: PayrollActiveScaleRuleCopy[] = [],
  ): Promise<void> {
    const db = this.requireDb();
    const now = new Date().toISOString();
    // Un seul lot : `execute('BEGIN')` ouvre déjà sa transaction, la copie échouait à chaque lecture.
    const set: capSQLiteSet[] = [];

    set.push({
      statement: `INSERT OR REPLACE INTO payroll_remuneration_summary_copy
       (commercialUsername, payrollMonth, staffMemberId, matricule, fullName, baseSalary, variableEarningsMtd, dayVolumes, syncedAt)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      values: [
        commercialUsername,
        summary.payrollMonth,
        summary.staffMemberId ?? null,
        summary.matricule ?? null,
        summary.fullName ?? null,
        summary.baseSalary,
        summary.variableEarningsMtd,
        summary.dayVolumes ?? null,
        now,
      ],
    });

    set.push({
      statement: `DELETE FROM payroll_daily_earning_copy WHERE commercialUsername = ?`,
      values: [commercialUsername],
    });
    for (const e of dailyEarnings) {
      set.push({
        statement: `INSERT INTO payroll_daily_earning_copy
         (id, commercialUsername, businessDate, grossVariable, adjustmentsTotal, netVariable, status, pendingAmount, syncedAt)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        values: [e.id, commercialUsername, e.businessDate, e.grossVariable, e.adjustmentsTotal, e.netVariable, e.status,
          e.pendingAmount ?? 0, now],
      });
    }

    const existingSlips = await this.listPayslips(commercialUsername);
    const pdfById = new Map(existingSlips.map(p => [p.id, p.pdfPath ?? null]));
    set.push({
      statement: `DELETE FROM payroll_payslip_copy WHERE commercialUsername = ?`,
      values: [commercialUsername],
    });
    for (const p of payslips) {
      set.push({
        statement: `INSERT INTO payroll_payslip_copy
         (id, commercialUsername, payrollMonth, grossTotal, deductionsTotal, netPayable, paidAmount, paymentStatus, authenticityCode, pdfPath, syncedAt)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        values: [
          p.id,
          commercialUsername,
          p.payrollMonth,
          p.grossTotal,
          p.deductionsTotal,
          p.netPayable,
          p.paidAmount,
          p.paymentStatus,
          p.authenticityCode ?? null,
          p.pdfPath ?? pdfById.get(p.id) ?? null,
          now,
        ],
      });
    }

    set.push({
      statement: `DELETE FROM payroll_active_scale_copy WHERE commercialUsername = ?`,
      values: [commercialUsername],
    });
    for (const rule of scaleRules) {
      set.push({
        statement: `INSERT INTO payroll_active_scale_copy
         (commercialUsername, scaleCode, activityType, calcMode, ratePercent, flatAmount, minThreshold, maxCap, overrideRate, overrideFlat, syncedAt)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        values: [
          commercialUsername,
          rule.scaleCode,
          rule.activityType,
          rule.calcMode,
          rule.ratePercent,
          rule.flatAmount,
          rule.minThreshold,
          rule.maxCap ?? null,
          rule.overrideRate ?? null,
          rule.overrideFlat ?? null,
          now,
        ],
      });
    }

    await db.executeSet(set);
  }

  async replaceStaffProfile(profile: PayrollStaffProfileCopy): Promise<void> {
    const db = this.requireDb();
    const now = new Date().toISOString();
    await db.run(
      `INSERT OR REPLACE INTO payroll_staff_profile_copy
       (commercialUsername, staffMemberId, matricule, fullName, jobRoleCode, phoneNumber, email, status,
        contractNumber, contractTypeCode, remunerationMode, baseSalary, contractStartDate, contractEndDate, contractStatus, syncedAt)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        profile.commercialUsername,
        profile.staffMemberId ?? null,
        profile.matricule ?? null,
        profile.fullName ?? null,
        profile.jobRoleCode ?? null,
        profile.phoneNumber ?? null,
        profile.email ?? null,
        profile.status ?? null,
        profile.contractNumber ?? null,
        profile.contractTypeCode ?? null,
        profile.remunerationMode ?? null,
        profile.baseSalary ?? null,
        profile.contractStartDate ?? null,
        profile.contractEndDate ?? null,
        profile.contractStatus ?? null,
        now,
      ],
    );
  }

  async getStaffProfile(commercialUsername: string): Promise<PayrollStaffProfileCopy | null> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_staff_profile_copy WHERE commercialUsername = ? LIMIT 1`,
      [commercialUsername],
    );
    return (res.values?.[0] as PayrollStaffProfileCopy) ?? null;
  }

  async getSummary(commercialUsername: string, payrollMonth: string): Promise<PayrollSummaryCopy | null> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_remuneration_summary_copy WHERE commercialUsername = ? AND payrollMonth = ? LIMIT 1`,
      [commercialUsername, payrollMonth],
    );
    return (res.values?.[0] as PayrollSummaryCopy) ?? null;
  }

  async listDailyEarnings(commercialUsername: string): Promise<PayrollDailyEarningCopy[]> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_daily_earning_copy WHERE commercialUsername = ? ORDER BY businessDate DESC`,
      [commercialUsername],
    );
    return (res.values as PayrollDailyEarningCopy[]) ?? [];
  }

  async getDailyEarning(commercialUsername: string, businessDate: string): Promise<PayrollDailyEarningCopy | null> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_daily_earning_copy WHERE commercialUsername = ? AND businessDate = ? LIMIT 1`,
      [commercialUsername, businessDate],
    );
    return (res.values?.[0] as PayrollDailyEarningCopy) ?? null;
  }

  async listPayslips(commercialUsername: string): Promise<PayrollPayslipCopy[]> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_payslip_copy WHERE commercialUsername = ? ORDER BY payrollMonth DESC`,
      [commercialUsername],
    );
    return (res.values as PayrollPayslipCopy[]) ?? [];
  }

  async markPayslipPdfPath(commercialUsername: string, payslipId: number, pdfPath: string): Promise<void> {
    const db = this.requireDb();
    await db.run(
      `UPDATE payroll_payslip_copy SET pdfPath = ? WHERE commercialUsername = ? AND id = ?`,
      [pdfPath, commercialUsername, payslipId],
    );
  }

  async listScaleRules(commercialUsername: string): Promise<PayrollActiveScaleRuleCopy[]> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_active_scale_copy WHERE commercialUsername = ?`,
      [commercialUsername],
    );
    return (res.values as PayrollActiveScaleRuleCopy[]) ?? [];
  }

  async queueLocalAdvanceRequest(req: LocalAdvanceRequest): Promise<void> {
    const db = this.requireDb();
    await db.run(
      `INSERT OR REPLACE INTO payroll_advance_request_local
       (localId, commercialUsername, payrollMonth, amount, reason, syncStatus, createdAt, lastError)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        req.localId,
        req.commercialUsername,
        req.payrollMonth,
        req.amount,
        req.reason ?? null,
        req.syncStatus,
        req.createdAt,
        req.lastError ?? null,
      ],
    );
  }

  async listPendingLocalAdvances(commercialUsername: string): Promise<LocalAdvanceRequest[]> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_advance_request_local
       WHERE commercialUsername = ? AND syncStatus = 'PENDING'
       ORDER BY createdAt DESC`,
      [commercialUsername],
    );
    return (res.values as LocalAdvanceRequest[]) ?? [];
  }

  async markAdvanceSynced(localId: string, commercialUsername: string): Promise<void> {
    const db = this.requireDb();
    await db.run(
      `UPDATE payroll_advance_request_local SET syncStatus = 'SYNCED', lastError = NULL
       WHERE localId = ? AND commercialUsername = ?`,
      [localId, commercialUsername],
    );
  }

  async markAdvanceError(localId: string, commercialUsername: string, lastError: string): Promise<void> {
    const db = this.requireDb();
    await db.run(
      `UPDATE payroll_advance_request_local SET syncStatus = 'ERROR', lastError = ?
       WHERE localId = ? AND commercialUsername = ?`,
      [lastError, localId, commercialUsername],
    );
  }

  async saveDispute(dispute: PayrollDisputeCopy): Promise<void> {
    await this.requireDb().run(
      `INSERT OR REPLACE INTO payroll_dispute_local
       (localId, commercialUsername, serverId, dailyEarningId, businessDate, reason, expectedAmount, status,
        resolutionNote, adjustmentAmount, syncStatus, lastError, createdAt)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        dispute.localId,
        dispute.commercialUsername,
        dispute.serverId ?? null,
        dispute.dailyEarningId,
        dispute.businessDate ?? null,
        dispute.reason,
        dispute.expectedAmount ?? null,
        dispute.status,
        dispute.resolutionNote ?? null,
        dispute.adjustmentAmount ?? null,
        dispute.syncStatus,
        dispute.lastError ?? null,
        dispute.createdAt,
      ],
    );
  }

  async listDisputes(commercialUsername: string): Promise<PayrollDisputeCopy[]> {
    const res = await this.requireDb().query(
      `SELECT * FROM payroll_dispute_local WHERE commercialUsername = ? ORDER BY createdAt DESC`,
      [commercialUsername],
    );
    return (res.values as PayrollDisputeCopy[]) ?? [];
  }

  async deleteDispute(localId: string, commercialUsername: string): Promise<void> {
    await this.requireDb().run(
      `DELETE FROM payroll_dispute_local WHERE localId = ? AND commercialUsername = ?`,
      [localId, commercialUsername],
    );
  }

  /** Remplace la copie des contestations connues du serveur ; les envois en attente ou refusés restent. */
  async replaceServerDisputes(commercialUsername: string, disputes: PayrollDisputeCopy[]): Promise<void> {
    await this.requireDb().run(
      `DELETE FROM payroll_dispute_local WHERE commercialUsername = ? AND syncStatus = 'SYNCED'`,
      [commercialUsername],
    );
    for (const dispute of disputes) {
      await this.saveDispute(dispute);
    }
  }

  async localUnsyncedVolumes(commercialUsername: string, businessDate: string): Promise<DayVolumes & {
    hasUnsynced: boolean;
  }> {
    const found = await this.localVolumes(commercialUsername, businessDate, true);
    const hasUnsynced = Object.values(found.counts).some(count => count > 0);
    return { ...found, hasUnsynced };
  }

  /** Toutes les opérations du jour présentes sur le téléphone, parties ou non. */
  async localDayVolumes(commercialUsername: string, businessDate: string): Promise<DayVolumes> {
    return this.localVolumes(commercialUsername, businessDate, false);
  }

  private async localVolumes(commercialUsername: string, businessDate: string, unsyncedOnly: boolean): Promise<DayVolumes> {
    const syncFilter = unsyncedOnly ? 'AND IFNULL(isSync, 0) = 0' : '';
    const db = this.requireDb();
    const credit = await db.query(
      `SELECT COALESCE(SUM(totalAmount), 0) AS amount, COUNT(*) AS cnt
       FROM distributions
       WHERE commercialId = ? AND substr(COALESCE(startDate, createdAt), 1, 10) = ?
         AND status IN ('VALIDATED', 'INPROGRESS', 'DELIVERED', 'ENDED', 'SETTLED')
         ${syncFilter}`,
      [commercialUsername, businessDate],
    );
    const recoveries = await db.query(
      `SELECT COALESCE(SUM(amount), 0) AS amount, COUNT(*) AS cnt
       FROM recoveries
       WHERE commercialId = ? AND substr(COALESCE(paymentDate, createdAt), 1, 10) = ?
         ${syncFilter}`,
      [commercialUsername, businessDate],
    );
    const tontine = await db.query(
      `SELECT COALESCE(SUM(amount), 0) AS amount, COUNT(*) AS cnt
       FROM tontine_collections
       WHERE commercialUsername = ?
         AND substr(COALESCE(cotisationDate, collectionDate), 1, 10) = ?
         ${syncFilter}`,
      [commercialUsername, businessDate],
    );
    const creditRow = credit.values?.[0] ?? { amount: 0, cnt: 0 };
    const recoveryRow = recoveries.values?.[0] ?? { amount: 0, cnt: 0 };
    const tontineRow = tontine.values?.[0] ?? { amount: 0, cnt: 0 };
    const volumes = {
      CREDIT_SALE: Number(creditRow.amount) || 0,
      CREDIT_RECOVERY: Number(recoveryRow.amount) || 0,
      TONTINE_COLLECTION: Number(tontineRow.amount) || 0,
      CASH_SALE: 0,
    };
    const counts = {
      CREDIT_SALE: Number(creditRow.cnt) || 0,
      CREDIT_RECOVERY: Number(recoveryRow.cnt) || 0,
      TONTINE_COLLECTION: Number(tontineRow.cnt) || 0,
      CASH_SALE: 0,
    };
    return { volumes, counts };
  }

  /**
   * Estimateur hors ligne aligné sur le calcul serveur (seuil, HALF_UP, plafond, override).
   */
  estimateOfflineCommission(
    rules: PayrollActiveScaleRuleCopy[],
    volumesByActivity: Record<string, number>,
    opCountsByActivity: Record<string, number> = {},
  ): number {
    return estimateCommissionLikeServer(rules, volumesByActivity, opCountsByActivity);
  }
}
