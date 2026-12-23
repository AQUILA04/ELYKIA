export interface ClockState {
  instant: string;
  localDate: string;
  zoneId: string;
  fixed: boolean;
  offsetSeconds: number;
}

export interface StoredOtp {
  phone: string;
  code: string;
  sessionId: string;
  expiresAt: string;
  reference: string;
}

export interface StubPaygatePayment {
  paymentId: string;
  merchantReference: string;
  network: string;
  phone: string;
  amountDue: number;
  gatewayFee: number;
  amountCharged: number;
  status: string;
  operatorReference: string | null;
}

export interface WarehouseStockSnapshot {
  onHandQuantity: number;
  reservedQuantity: number;
  availableQuantity: number;
  inTransitQuantity: number;
  frozenByCountId: number;
  lotCount: number;
  lotRemainingSum: number;
  reservationCount: number;
  activeReservedSum: number;
  ledgerCount: number;
  recentLedger: Array<Record<string, unknown>>;
}

export interface CommercialStockSnapshot {
  quantityOnHand: number;
  layerCount: number;
  layerRemainingSum: number;
  layersWithOriginLotCount: number;
  ledgerCount: number;
  requestCount: number;
  returnCount: number;
  recentLedger: Array<Record<string, unknown>>;
}

export interface StockAuditSnapshot {
  agencyId: number;
  articleId: number;
  commercialUsername: string;
  activityType: string;
  warehouse: WarehouseStockSnapshot;
  commercial: CommercialStockSnapshot;
}

export interface SaleAuditSnapshot {
  credit: Record<string, unknown>;
  timelineCount: number;
  timelineSum: number;
  clientAccountBalance: number;
  creditCountForClient: number;
  commercialCashEntryCount: number;
  commercialCashEntrySum: number;
  debtCount: number;
  debtRemainingSum: number;
  layerConsumptionCount: number;
}

export interface TontineAuditSnapshot {
  session: Record<string, unknown>;
  member: Record<string, unknown>;
  collectionCount: number;
  collectionSum: number;
  deliveryCount: number;
  pack: Record<string, unknown>;
  accountMovementCount: number;
  accountMovementSum: number;
}

export interface FinanceAuditSnapshot {
  financeDay: Record<string, unknown>;
  treasuryCount: number;
  treasurySum: number;
  depositCount: number;
  expenseCount: number;
  expenseSum: number;
}

export interface PayrollAuditSnapshot {
  run: Record<string, unknown>;
  payslipCount: number;
  payrollTreasuryCount: number;
  contractCount: number;
  debtRemainingSum: number;
}

export interface ClientAuditSnapshot {
  client: Record<string, unknown>;
  statusHistoryCount: number;
  activeCreditCount: number;
  tontineMemberCount: number;
}

/**
 * Typed client for backend `/api/e2e-control/**` endpoints (active ONLY under `@Profile("e2e-system")`).
 */
export class E2eControlClient {
  constructor(private readonly baseUrl: string = process.env['E2E_API_URL'] ?? 'http://localhost:8081') {}

  // --- Clock ---
  async getClock(): Promise<ClockState> {
    return this.getJson<ClockState>('/api/e2e-control/clock');
  }

  async advanceClock(delta: { days?: number; hours?: number; minutes?: number }): Promise<ClockState> {
    return this.postJson<ClockState>('/api/e2e-control/clock/advance', delta);
  }

  async setClock(instantIso: string): Promise<ClockState> {
    return this.postJson<ClockState>('/api/e2e-control/clock/set', { instant: instantIso });
  }

  async resetClock(): Promise<ClockState> {
    return this.postJson<ClockState>('/api/e2e-control/clock/reset', {});
  }

  // --- OTP ---
  async getLastOtp(phone: string): Promise<StoredOtp> {
    return this.getJson<StoredOtp>(`/api/e2e-control/otp/last?phone=${encodeURIComponent(phone)}`);
  }

  async setFixedOtpCode(code: string): Promise<void> {
    await this.postJson('/api/e2e-control/otp/fixed-code', { code });
  }

  async clearOtps(): Promise<void> {
    await fetch(`${this.baseUrl}/api/e2e-control/otp/clear`, { method: 'POST' });
  }

  // --- PayGate ---
  async listPaygatePayments(): Promise<StubPaygatePayment[]> {
    return this.getJson<StubPaygatePayment[]>('/api/e2e-control/paygate/payments');
  }

  async simulatePaygateStatus(
    paymentId: string,
    status: 'SUCCESS' | 'FAILED',
    operatorReference?: string,
    triggerCallback = true,
  ): Promise<StubPaygatePayment> {
    return this.postJson<StubPaygatePayment>(
      `/api/e2e-control/paygate/payments/${encodeURIComponent(paymentId)}/status`,
      { status, operatorReference, triggerCallback },
    );
  }

  // --- ACID Audit Snapshots ---
  async snapshotStock(params: {
    agencyId: number;
    articleId: number;
    commercialUsername?: string;
    activityType?: 'CREDIT' | 'TONTINE';
  }): Promise<StockAuditSnapshot> {
    const qs = new URLSearchParams({
      agencyId: String(params.agencyId),
      articleId: String(params.articleId),
      activityType: params.activityType ?? 'CREDIT',
    });
    if (params.commercialUsername) qs.set('commercialUsername', params.commercialUsername);
    return this.getJson<StockAuditSnapshot>(`/api/e2e-control/audit/stock?${qs.toString()}`);
  }

  async snapshotSale(params: {
    creditId?: number;
    clientId?: number;
    commercialUsername?: string;
    agencyId?: number;
  }): Promise<SaleAuditSnapshot> {
    const qs = new URLSearchParams();
    if (params.creditId != null) qs.set('creditId', String(params.creditId));
    if (params.clientId != null) qs.set('clientId', String(params.clientId));
    if (params.commercialUsername) qs.set('commercialUsername', params.commercialUsername);
    if (params.agencyId != null) qs.set('agencyId', String(params.agencyId));
    return this.getJson<SaleAuditSnapshot>(`/api/e2e-control/audit/sale?${qs.toString()}`);
  }

  async snapshotTontine(params: {
    sessionId?: number;
    memberId?: number;
    clientId?: number;
    packId?: number;
  }): Promise<TontineAuditSnapshot> {
    const qs = new URLSearchParams();
    if (params.sessionId != null) qs.set('sessionId', String(params.sessionId));
    if (params.memberId != null) qs.set('memberId', String(params.memberId));
    if (params.clientId != null) qs.set('clientId', String(params.clientId));
    if (params.packId != null) qs.set('packId', String(params.packId));
    return this.getJson<TontineAuditSnapshot>(`/api/e2e-control/audit/tontine?${qs.toString()}`);
  }

  async snapshotFinance(params: { agencyId?: number; businessDate?: string }): Promise<FinanceAuditSnapshot> {
    const qs = new URLSearchParams();
    if (params.agencyId != null) qs.set('agencyId', String(params.agencyId));
    if (params.businessDate) qs.set('businessDate', params.businessDate);
    return this.getJson<FinanceAuditSnapshot>(`/api/e2e-control/audit/finance?${qs.toString()}`);
  }

  async snapshotPayroll(params: {
    runId?: number;
    staffMemberId?: number;
    commercialUsername?: string;
  }): Promise<PayrollAuditSnapshot> {
    const qs = new URLSearchParams();
    if (params.runId != null) qs.set('runId', String(params.runId));
    if (params.staffMemberId != null) qs.set('staffMemberId', String(params.staffMemberId));
    if (params.commercialUsername) qs.set('commercialUsername', params.commercialUsername);
    return this.getJson<PayrollAuditSnapshot>(`/api/e2e-control/audit/payroll?${qs.toString()}`);
  }

  async snapshotClient(clientId: number): Promise<ClientAuditSnapshot> {
    return this.getJson<ClientAuditSnapshot>(`/api/e2e-control/audit/client?clientId=${clientId}`);
  }

  private async getJson<T>(path: string): Promise<T> {
    const res = await fetch(`${this.baseUrl}${path}`);
    if (!res.ok) {
      const text = await res.text().catch(() => '');
      throw new Error(`GET ${path} failed (${res.status}): ${text}`);
    }
    return (await res.json()) as T;
  }

  private async postJson<T>(path: string, body: unknown): Promise<T> {
    const res = await fetch(`${this.baseUrl}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    if (!res.ok) {
      const text = await res.text().catch(() => '');
      throw new Error(`POST ${path} failed (${res.status}): ${text}`);
    }
    return (await res.json()) as T;
  }
}
