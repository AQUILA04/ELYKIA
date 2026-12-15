import { Injectable, inject } from '@angular/core';
import { DatabaseService } from '../services/database.service';

export interface PayrollSummaryCopy {
  commercialUsername: string;
  payrollMonth: string;
  staffMemberId?: number | null;
  matricule?: string | null;
  fullName?: string | null;
  baseSalary: number;
  variableEarningsMtd: number;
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
}

export interface PayrollDailyEarningCopy {
  id: number;
  commercialUsername: string;
  businessDate: string;
  grossVariable: number;
  adjustmentsTotal: number;
  netVariable: number;
  status: string;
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

/**
 * Dépôt local-first (SQLite v49) pour le miroir rémunération/paie du commercial connecté.
 * Toutes les lectures sont filtrées sur commercialUsername (règle user-specific-data-access).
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
  ): Promise<void> {
    const db = this.requireDb();
    const now = new Date().toISOString();
    await db.execute('BEGIN TRANSACTION;');
    try {
      await db.run(
        `INSERT OR REPLACE INTO payroll_remuneration_summary_copy
         (commercialUsername, payrollMonth, staffMemberId, matricule, fullName, baseSalary, variableEarningsMtd, syncedAt)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
        [
          commercialUsername,
          summary.payrollMonth,
          summary.staffMemberId ?? null,
          summary.matricule ?? null,
          summary.fullName ?? null,
          summary.baseSalary,
          summary.variableEarningsMtd,
          now,
        ],
      );

      await db.run(`DELETE FROM payroll_daily_earning_copy WHERE commercialUsername = ?`, [commercialUsername]);
      for (const e of dailyEarnings) {
        await db.run(
          `INSERT OR REPLACE INTO payroll_daily_earning_copy
           (id, commercialUsername, businessDate, grossVariable, adjustmentsTotal, netVariable, status, syncedAt)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
          [e.id, commercialUsername, e.businessDate, e.grossVariable, e.adjustmentsTotal, e.netVariable, e.status, now],
        );
      }

      await db.run(`DELETE FROM payroll_payslip_copy WHERE commercialUsername = ?`, [commercialUsername]);
      for (const p of payslips) {
        await db.run(
          `INSERT OR REPLACE INTO payroll_payslip_copy
           (id, commercialUsername, payrollMonth, grossTotal, deductionsTotal, netPayable, paidAmount, paymentStatus, authenticityCode, syncedAt)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
          [
            p.id,
            commercialUsername,
            p.payrollMonth,
            p.grossTotal,
            p.deductionsTotal,
            p.netPayable,
            p.paidAmount,
            p.paymentStatus,
            p.authenticityCode ?? null,
            now,
          ],
        );
      }
      await db.execute('COMMIT;');
    } catch (err) {
      await db.execute('ROLLBACK;');
      throw err;
    }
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

  async listPayslips(commercialUsername: string): Promise<PayrollPayslipCopy[]> {
    const db = this.requireDb();
    const res = await db.query(
      `SELECT * FROM payroll_payslip_copy WHERE commercialUsername = ? ORDER BY payrollMonth DESC`,
      [commercialUsername],
    );
    return (res.values as PayrollPayslipCopy[]) ?? [];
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

  /**
   * Estimateur local hors ligne basé sur les règles du barème actif mis en cache (CH-11 = B).
   */
  estimateOfflineCommission(
    rules: PayrollActiveScaleRuleCopy[],
    volumesByActivity: Record<string, number>,
    opCountsByActivity: Record<string, number> = {},
  ): number {
    let total = 0;
    for (const rule of rules) {
      const volume = volumesByActivity[rule.activityType] ?? 0;
      if (volume < (rule.minThreshold ?? 0)) {
        continue;
      }
      let earned = 0;
      if (rule.calcMode === 'FLAT_PER_OP') {
        const count = Math.max(opCountsByActivity[rule.activityType] ?? 0, 0);
        earned = rule.flatAmount * count;
      } else {
        earned = (volume * rule.ratePercent) / 100;
      }
      if (rule.maxCap != null && earned > rule.maxCap) {
        earned = rule.maxCap;
      }
      total += Math.round(earned * 100) / 100;
    }
    return Math.round(total * 100) / 100;
  }
}
