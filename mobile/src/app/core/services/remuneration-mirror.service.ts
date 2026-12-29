import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { Directory, Filesystem } from '@capacitor/filesystem';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import {
  LocalAdvanceRequest,
  PayrollActiveScaleRuleCopy,
  PayrollDailyEarningCopy,
  PayrollMirrorRepository,
  PayrollPayslipCopy,
} from '../repositories/payroll-mirror.repository';
import { lomePayrollMonth } from '../utils/lome-business-date.util';
import { toUserErrorMessage } from '../utils/user-error-message.util';

interface MyRemunerationPayload {
  staffMemberId: number;
  matricule: string;
  fullName: string;
  payrollMonth: string;
  baseSalary: number;
  variableEarningsMtd: number;
  dailyEarnings: Array<{
    id: number;
    businessDate: string;
    grossVariable: number;
    adjustmentsTotal: number;
    netVariable: number;
    pendingAmount?: number;
    status: string;
  }>;
  volumesDate?: string | null;
  dayVolumes?: Array<{ activityType: string; amount: number; operationCount: number }>;
  payslips: Array<{
    id: number;
    payrollMonth: string;
    grossTotal: number;
    deductionsTotal: number;
    netPayable: number;
    paidAmount: number;
    paymentStatus: string;
    authenticityCode?: string | null;
  }>;
  scaleRules?: Array<{
    scaleCode: string;
    activityType: string;
    calcMode: PayrollActiveScaleRuleCopy['calcMode'];
    ratePercent: number;
    flatAmount: number;
    minThreshold: number;
    maxCap?: number | null;
    overrideRate?: number | null;
    overrideFlat?: number | null;
  }>;
}

interface MyProfilePayload {
  member: {
    id: number;
    matricule: string;
    fullName: string;
    jobRoleCode: string;
    phoneNumber?: string | null;
    email?: string | null;
    status: string;
  };
  activeContract: {
    contractNumber: string;
    contractTypeCode: string;
    remunerationMode: string;
    baseSalary: number;
    startDate: string;
    endDate?: string | null;
    status: string;
  } | null;
}

@Injectable({ providedIn: 'root' })
export class RemunerationMirrorService {
  private readonly payrollApi = `${environment.apiUrl}/api/v2/payroll`;
  private readonly staffApi = `${environment.apiUrl}/api/v2/staff`;

  constructor(
    private readonly http: HttpClient,
    private readonly auth: AuthService,
    private readonly mirror: PayrollMirrorRepository,
  ) {}

  async pull(month: string = lomePayrollMonth()): Promise<void> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      throw new Error('Connectez-vous pour synchroniser votre rémunération.');
    }
    const view = await firstValueFrom(
      this.http.get<MyRemunerationPayload>(`${this.payrollApi}/my-remuneration`, { params: { month } }),
    );
    const daily: PayrollDailyEarningCopy[] = (view.dailyEarnings ?? []).map(e => ({
      id: e.id,
      commercialUsername: username,
      businessDate: String(e.businessDate).slice(0, 10),
      grossVariable: Number(e.grossVariable) || 0,
      adjustmentsTotal: Number(e.adjustmentsTotal) || 0,
      netVariable: Number(e.netVariable) || 0,
      pendingAmount: Number(e.pendingAmount) || 0,
      status: e.status,
    }));
    const payslips: PayrollPayslipCopy[] = (view.payslips ?? []).map(p => ({
      id: p.id,
      commercialUsername: username,
      payrollMonth: p.payrollMonth,
      grossTotal: Number(p.grossTotal) || 0,
      deductionsTotal: Number(p.deductionsTotal) || 0,
      netPayable: Number(p.netPayable) || 0,
      paidAmount: Number(p.paidAmount) || 0,
      paymentStatus: p.paymentStatus,
      authenticityCode: p.authenticityCode ?? null,
    }));
    const rules: PayrollActiveScaleRuleCopy[] = (view.scaleRules ?? []).map(r => ({
      scaleCode: r.scaleCode,
      activityType: r.activityType,
      calcMode: r.calcMode,
      ratePercent: Number(r.ratePercent) || 0,
      flatAmount: Number(r.flatAmount) || 0,
      minThreshold: Number(r.minThreshold) || 0,
      maxCap: r.maxCap ?? null,
      overrideRate: r.overrideRate ?? null,
      overrideFlat: r.overrideFlat ?? null,
    }));
    await this.mirror.replaceRemunerationMirror(
      username,
      {
        commercialUsername: username,
        payrollMonth: view.payrollMonth || month,
        staffMemberId: view.staffMemberId,
        matricule: view.matricule,
        fullName: view.fullName,
        baseSalary: Number(view.baseSalary) || 0,
        variableEarningsMtd: Number(view.variableEarningsMtd) || 0,
        dayVolumes: toDayVolumesJson(view),
      },
      daily,
      payslips,
      rules,
    );

    const profile = await firstValueFrom(this.http.get<MyProfilePayload>(`${this.staffApi}/my-profile`));
    await this.mirror.replaceStaffProfile({
      commercialUsername: username,
      staffMemberId: profile.member?.id,
      matricule: profile.member?.matricule,
      fullName: profile.member?.fullName,
      jobRoleCode: profile.member?.jobRoleCode,
      phoneNumber: profile.member?.phoneNumber,
      email: profile.member?.email,
      status: profile.member?.status,
      contractNumber: profile.activeContract?.contractNumber,
      contractTypeCode: profile.activeContract?.contractTypeCode,
      remunerationMode: profile.activeContract?.remunerationMode,
      baseSalary: profile.activeContract?.baseSalary,
      contractStartDate: profile.activeContract?.startDate,
      contractEndDate: profile.activeContract?.endDate,
      contractStatus: profile.activeContract?.status,
    });

    await this.pushPendingAdvances(username);
  }

  async requestAdvance(amount: number, reason: string, month: string = lomePayrollMonth()): Promise<'SENT' | 'QUEUED'> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      throw new Error('Connectez-vous pour demander une avance.');
    }
    if (!(amount > 0)) {
      throw new Error('Le montant de l\'avance doit être supérieur à zéro.');
    }
    if (!reason?.trim()) {
      throw new Error('Le motif de l\'avance est obligatoire.');
    }
    const cleanReason = reason.trim();
    // Une demande identique encore en attente garde sa clé : la ressaisir ne la double pas.
    const pending = (await this.mirror.listPendingLocalAdvances(username)).find(
      req => req.payrollMonth === month && req.amount === amount && req.reason === cleanReason);
    const localId = pending?.localId ?? `adv-${createRequestKey()}`;
    const request: LocalAdvanceRequest = {
      localId,
      commercialUsername: username,
      payrollMonth: month,
      amount,
      reason: cleanReason,
      syncStatus: 'PENDING',
      createdAt: pending?.createdAt ?? new Date().toISOString(),
    };
    // Gardée avant l'envoi : une réponse perdue la fait repartir avec la même clé.
    await this.mirror.queueLocalAdvanceRequest(request);
    try {
      await this.postAdvance(request);
    } catch (error) {
      if (isRefusal(error)) {
        const message = toUserErrorMessage(error, 'Le serveur a refusé la demande d\'avance.');
        await this.mirror.markAdvanceError(localId, username, message);
        throw new Error(message);
      }
      return 'QUEUED';
    }
    await this.mirror.markAdvanceSynced(localId, username);
    // La demande est enregistrée : un rafraîchissement raté ne doit pas la remettre en file.
    await this.pull(month).catch(() => undefined);
    return 'SENT';
  }

  private async postAdvance(req: LocalAdvanceRequest): Promise<void> {
    await firstValueFrom(this.http.post(`${this.payrollApi}/my-remuneration/advances`, {
      payrollMonth: req.payrollMonth,
      amount: req.amount,
      reason: req.reason,
      clientRequestId: req.localId,
    }));
  }

  async openPayslipPdf(payslipId: number): Promise<string> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      throw new Error('Connectez-vous pour ouvrir le bulletin.');
    }
    const slips = await this.mirror.listPayslips(username);
    const slip = slips.find(s => s.id === payslipId);
    if (!slip) {
      throw new Error('Ce bulletin n\'est pas disponible sur ce téléphone.');
    }
    if (slip.pdfPath) {
      return slip.pdfPath;
    }
    const blob = await firstValueFrom(this.http.get(
      `${this.payrollApi}/my-remuneration/payslips/${payslipId}/pdf`,
      { responseType: 'blob' },
    ));
    const base64 = await blobToBase64(blob);
    const path = `payroll/bulletin-${slip.payrollMonth}-${payslipId}.pdf`;
    await Filesystem.writeFile({
      path,
      data: base64,
      directory: Directory.Data,
      recursive: true,
    });
    await this.mirror.markPayslipPdfPath(username, payslipId, path);
    return path;
  }

  private async pushPendingAdvances(username: string): Promise<void> {
    const pending = await this.mirror.listPendingLocalAdvances(username);
    for (const req of pending) {
      try {
        await this.postAdvance(req);
        await this.mirror.markAdvanceSynced(req.localId, username);
      } catch (error) {
        if (isRefusal(error)) {
          await this.mirror.markAdvanceError(req.localId, username, toUserErrorMessage(error, 'Avance refusée.'));
          continue;
        }
        throw error;
      }
    }
  }
}

function toDayVolumesJson(view: MyRemunerationPayload): string | null {
  if (!view.volumesDate) {
    return null;
  }
  const volumes: Record<string, number> = {};
  const counts: Record<string, number> = {};
  for (const item of view.dayVolumes ?? []) {
    volumes[item.activityType] = Number(item.amount) || 0;
    counts[item.activityType] = Number(item.operationCount) || 0;
  }
  return JSON.stringify({ date: String(view.volumesDate).slice(0, 10), volumes, counts });
}

/** Clé d'idempotence d'une demande, stable tant qu'elle n'est pas partie. */
function createRequestKey(): string {
  if (typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('');
}

function isRefusal(error: unknown): boolean {
  const status = (error as { status?: number })?.status;
  return status != null && status >= 400 && status < 500 && status !== 401 && status !== 408 && status !== 429;
}

async function blobToBase64(blob: Blob): Promise<string> {
  const buffer = await blob.arrayBuffer();
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (const b of bytes) {
    binary += String.fromCharCode(b);
  }
  return btoa(binary);
}
