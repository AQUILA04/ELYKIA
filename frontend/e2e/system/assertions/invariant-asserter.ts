import { expect } from '@playwright/test';
import {
  ClientAuditSnapshot,
  E2eControlClient,
  FinanceAuditSnapshot,
  PayrollAuditSnapshot,
  SaleAuditSnapshot,
  StockAuditSnapshot,
  TontineAuditSnapshot,
} from '../helpers/e2e-control-client';

function num(value: unknown, fallback = 0): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof value === 'string' && value.trim() !== '' && !Number.isNaN(Number(value))) return Number(value);
  return fallback;
}

/**
 * Moteur d'assertions ACID & Intégrité des Cascades (Pilier 6).
 *
 * Chaque opération métier à effets de bord exécute :
 *   1. `snapshot(...)` avant l'action UI
 *   2. Action réelle dans le navigateur (Playwright)
 *   3. `assert*Cascade(...)` en cas de succès OU `assertUnchanged(...)` en cas d'échec/rejet.
 */
export class StockInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(params: {
    agencyId: number;
    articleId: number;
    commercialUsername?: string;
    activityType?: 'CREDIT' | 'TONTINE';
  }): Promise<StockAuditSnapshot> {
    return this.control.snapshotStock(params);
  }

  /** Preuve d'atomicité / rollback : 0 delta stock et 0 mouvement parasite. */
  async assertUnchanged(before: StockAuditSnapshot): Promise<StockAuditSnapshot> {
    const after = await this.snapshot({
      agencyId: before.agencyId,
      articleId: before.articleId,
      commercialUsername: before.commercialUsername || undefined,
      activityType: before.activityType as 'CREDIT' | 'TONTINE',
    });

    expect(after.warehouse.onHandQuantity, 'warehouse.onHandQuantity must remain unchanged on failure').toBe(
      before.warehouse.onHandQuantity,
    );
    expect(after.warehouse.reservedQuantity, 'warehouse.reservedQuantity must remain unchanged on failure').toBe(
      before.warehouse.reservedQuantity,
    );
    expect(after.warehouse.availableQuantity, 'warehouse.availableQuantity must remain unchanged on failure').toBe(
      before.warehouse.availableQuantity,
    );
    expect(after.warehouse.inTransitQuantity, 'warehouse.inTransitQuantity must remain unchanged on failure').toBe(
      before.warehouse.inTransitQuantity,
    );
    expect(after.warehouse.lotRemainingSum, 'warehouse.lotRemainingSum must remain unchanged on failure').toBe(
      before.warehouse.lotRemainingSum,
    );
    expect(after.warehouse.ledgerCount, 'warehouse ledger must have 0 new entries on failure').toBe(
      before.warehouse.ledgerCount,
    );
    expect(after.commercial.quantityOnHand, 'commercial.quantityOnHand must remain unchanged on failure').toBe(
      before.commercial.quantityOnHand,
    );
    expect(after.commercial.layerRemainingSum, 'commercial.layerRemainingSum must remain unchanged on failure').toBe(
      before.commercial.layerRemainingSum,
    );
    expect(after.commercial.ledgerCount, 'commercial ledger must have 0 new entries on failure').toBe(
      before.commercial.ledgerCount,
    );
    return after;
  }

  async assertReceptionCascade(before: StockAuditSnapshot, receivedQty: number): Promise<StockAuditSnapshot> {
    const after = await this.snapshot({
      agencyId: before.agencyId,
      articleId: before.articleId,
      commercialUsername: before.commercialUsername || undefined,
      activityType: before.activityType as 'CREDIT' | 'TONTINE',
    });
    expect(after.warehouse.onHandQuantity - before.warehouse.onHandQuantity).toBe(receivedQty);
    expect(after.warehouse.availableQuantity - before.warehouse.availableQuantity).toBe(receivedQty);
    expect(after.warehouse.lotRemainingSum - before.warehouse.lotRemainingSum).toBe(receivedQty);
    expect(after.warehouse.lotCount - before.warehouse.lotCount).toBeGreaterThanOrEqual(1);
    expect(after.warehouse.ledgerCount - before.warehouse.ledgerCount).toBeGreaterThanOrEqual(1);
    return after;
  }

  async assertRequestValidationCascade(before: StockAuditSnapshot, requestedQty: number): Promise<StockAuditSnapshot> {
    const after = await this.snapshot({
      agencyId: before.agencyId,
      articleId: before.articleId,
      commercialUsername: before.commercialUsername || undefined,
      activityType: before.activityType as 'CREDIT' | 'TONTINE',
    });
    expect(after.warehouse.onHandQuantity - before.warehouse.onHandQuantity).toBe(0);
    expect(after.warehouse.reservedQuantity - before.warehouse.reservedQuantity).toBe(requestedQty);
    expect(after.warehouse.availableQuantity - before.warehouse.availableQuantity).toBe(-requestedQty);
    expect(after.warehouse.activeReservedSum - before.warehouse.activeReservedSum).toBe(requestedQty);
    return after;
  }

  /**
   * Livraison magasin → commercial :
   * - Stock physique agence débité (-deliveredQty)
   * - Réservation consommée (-deliveredQty)
   * - Stock commercial incrémenté (+deliveredQty)
   * - Mouvements tracés dans les deux grands livres (warehouse + commercial)
   * - Couche FIFO liée à origin_warehouse_lot_id
   */
  async assertDeliveryCascade(
    before: StockAuditSnapshot,
    options: {
      deliveredQty: number;
      expectedWarehouseAvailableDelta?: number;
      expectFifoLayerWithOriginLot?: boolean;
    },
  ): Promise<StockAuditSnapshot> {
    const after = await this.snapshot({
      agencyId: before.agencyId,
      articleId: before.articleId,
      commercialUsername: before.commercialUsername || undefined,
      activityType: before.activityType as 'CREDIT' | 'TONTINE',
    });
    const q = options.deliveredQty;
    expect(after.warehouse.onHandQuantity - before.warehouse.onHandQuantity, 'warehouse.onHand delta').toBe(-q);
    expect(after.warehouse.reservedQuantity - before.warehouse.reservedQuantity, 'warehouse.reserved delta').toBe(-q);
    expect(after.warehouse.availableQuantity - before.warehouse.availableQuantity, 'warehouse.available delta').toBe(
      options.expectedWarehouseAvailableDelta ?? 0,
    );
    expect(after.warehouse.lotRemainingSum - before.warehouse.lotRemainingSum, 'warehouse lot sum delta').toBe(-q);
    expect(after.commercial.quantityOnHand - before.commercial.quantityOnHand, 'commercial qty delta').toBe(q);
    expect(after.commercial.layerRemainingSum - before.commercial.layerRemainingSum, 'commercial FIFO sum delta').toBe(q);
    expect(after.warehouse.ledgerCount - before.warehouse.ledgerCount, 'warehouse ledger entries added').toBeGreaterThanOrEqual(1);
    expect(after.commercial.ledgerCount - before.commercial.ledgerCount, 'commercial ledger entries added').toBeGreaterThanOrEqual(1);
    if (options.expectFifoLayerWithOriginLot !== false) {
      expect(
        after.commercial.layersWithOriginLotCount - before.commercial.layersWithOriginLotCount,
        'FIFO layer linked to origin_warehouse_lot_id',
      ).toBeGreaterThanOrEqual(1);
    }
    return after;
  }

  async assertReturnCascade(
    before: StockAuditSnapshot,
    options: { returnedTotalQty: number; reintegratedWarehouseQty: number },
  ): Promise<StockAuditSnapshot> {
    const after = await this.snapshot({
      agencyId: before.agencyId,
      articleId: before.articleId,
      commercialUsername: before.commercialUsername || undefined,
      activityType: before.activityType as 'CREDIT' | 'TONTINE',
    });
    expect(after.commercial.quantityOnHand - before.commercial.quantityOnHand).toBe(-options.returnedTotalQty);
    expect(after.warehouse.onHandQuantity - before.warehouse.onHandQuantity).toBe(options.reintegratedWarehouseQty);
    expect(after.commercial.ledgerCount - before.commercial.ledgerCount).toBeGreaterThanOrEqual(1);
    if (options.reintegratedWarehouseQty > 0) {
      expect(after.warehouse.ledgerCount - before.warehouse.ledgerCount).toBeGreaterThanOrEqual(1);
    }
    return after;
  }
}

export class SaleInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(params: {
    creditId?: number;
    clientId?: number;
    commercialUsername?: string;
    agencyId?: number;
  }): Promise<SaleAuditSnapshot> {
    return this.control.snapshotSale(params);
  }

  async assertUnchanged(
    before: SaleAuditSnapshot,
    params: { creditId?: number; clientId?: number; commercialUsername?: string; agencyId?: number },
  ): Promise<SaleAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.creditCountForClient, 'client credit count unchanged on failure').toBe(before.creditCountForClient);
    expect(after.timelineCount, 'credit_timeline count unchanged on failure').toBe(before.timelineCount);
    expect(num(after.timelineSum), 'credit_timeline sum unchanged on failure').toBeCloseTo(num(before.timelineSum), 2);
    expect(num(after.clientAccountBalance), 'client account balance unchanged on failure').toBeCloseTo(
      num(before.clientAccountBalance),
      2,
    );
    expect(after.commercialCashEntryCount, 'commercial_cash_entry count unchanged on failure').toBe(
      before.commercialCashEntryCount,
    );
    expect(after.layerConsumptionCount, 'FIFO consumption count unchanged on failure').toBe(
      before.layerConsumptionCount,
    );
    expect(num(after.debtRemainingSum), 'debt remaining sum unchanged on failure').toBeCloseTo(
      num(before.debtRemainingSum),
      2,
    );
    return after;
  }

  async assertRecoveryCascade(
    before: SaleAuditSnapshot,
    params: { creditId: number; clientId?: number; commercialUsername?: string; agencyId?: number },
    expectedAmount: number,
  ): Promise<SaleAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.timelineCount - before.timelineCount).toBe(1);
    expect(num(after.timelineSum) - num(before.timelineSum)).toBeCloseTo(expectedAmount, 2);
    expect(num(after.credit['total_amount_paid']) - num(before.credit['total_amount_paid'])).toBeCloseTo(
      expectedAmount,
      2,
    );
    expect(num(before.credit['total_amount_remaining']) - num(after.credit['total_amount_remaining'])).toBeCloseTo(
      expectedAmount,
      2,
    );
    return after;
  }
}

export class TontineInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(params: {
    sessionId?: number;
    memberId?: number;
    clientId?: number;
    packId?: number;
  }): Promise<TontineAuditSnapshot> {
    return this.control.snapshotTontine(params);
  }

  async assertUnchanged(
    before: TontineAuditSnapshot,
    params: { sessionId?: number; memberId?: number; clientId?: number; packId?: number },
  ): Promise<TontineAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.collectionCount, 'tontine collection count unchanged on failure').toBe(before.collectionCount);
    expect(num(after.collectionSum), 'tontine collection sum unchanged on failure').toBeCloseTo(
      num(before.collectionSum),
      2,
    );
    expect(after.deliveryCount, 'tontine delivery count unchanged on failure').toBe(before.deliveryCount);
    expect(after.accountMovementCount, 'client_account_movement count unchanged on failure').toBe(
      before.accountMovementCount,
    );
    return after;
  }

  async assertCollectionCascade(
    before: TontineAuditSnapshot,
    params: { sessionId?: number; memberId: number; clientId?: number; packId?: number },
    amount: number,
  ): Promise<TontineAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.collectionCount - before.collectionCount).toBe(1);
    expect(num(after.collectionSum) - num(before.collectionSum)).toBeCloseTo(amount, 2);
    expect(num(after.member['total_contribution']) - num(before.member['total_contribution'])).toBeCloseTo(amount, 2);
    return after;
  }
}

export class FinanceInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(params: { agencyId?: number; businessDate?: string }): Promise<FinanceAuditSnapshot> {
    return this.control.snapshotFinance(params);
  }

  async assertUnchanged(
    before: FinanceAuditSnapshot,
    params: { agencyId?: number; businessDate?: string },
  ): Promise<FinanceAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.treasuryCount).toBe(before.treasuryCount);
    expect(num(after.treasurySum)).toBeCloseTo(num(before.treasurySum), 2);
    expect(after.depositCount).toBe(before.depositCount);
    expect(after.expenseCount).toBe(before.expenseCount);
    expect(num(after.expenseSum)).toBeCloseTo(num(before.expenseSum), 2);
    return after;
  }
}

export class PayrollInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(params: {
    runId?: number;
    staffMemberId?: number;
    commercialUsername?: string;
  }): Promise<PayrollAuditSnapshot> {
    return this.control.snapshotPayroll(params);
  }

  async assertUnchanged(
    before: PayrollAuditSnapshot,
    params: { runId?: number; staffMemberId?: number; commercialUsername?: string },
  ): Promise<PayrollAuditSnapshot> {
    const after = await this.snapshot(params);
    expect(after.payslipCount).toBe(before.payslipCount);
    expect(after.payrollTreasuryCount).toBe(before.payrollTreasuryCount);
    expect(after.contractCount).toBe(before.contractCount);
    expect(num(after.debtRemainingSum)).toBeCloseTo(num(before.debtRemainingSum), 2);
    return after;
  }
}

export class ClientInvariantAsserter {
  constructor(private readonly control: E2eControlClient) {}

  snapshot(clientId: number): Promise<ClientAuditSnapshot> {
    return this.control.snapshotClient(clientId);
  }

  async assertUnchanged(before: ClientAuditSnapshot, clientId: number): Promise<ClientAuditSnapshot> {
    const after = await this.snapshot(clientId);
    expect(after.client['activation_status']).toBe(before.client['activation_status']);
    expect(after.statusHistoryCount).toBe(before.statusHistoryCount);
    expect(after.activeCreditCount).toBe(before.activeCreditCount);
    expect(after.tontineMemberCount).toBe(before.tontineMemberCount);
    return after;
  }
}

export class InvariantAsserter {
  readonly stock: StockInvariantAsserter;
  readonly sale: SaleInvariantAsserter;
  readonly tontine: TontineInvariantAsserter;
  readonly finance: FinanceInvariantAsserter;
  readonly payroll: PayrollInvariantAsserter;
  readonly client: ClientInvariantAsserter;

  constructor(readonly control: E2eControlClient = new E2eControlClient()) {
    this.stock = new StockInvariantAsserter(control);
    this.sale = new SaleInvariantAsserter(control);
    this.tontine = new TontineInvariantAsserter(control);
    this.finance = new FinanceInvariantAsserter(control);
    this.payroll = new PayrollInvariantAsserter(control);
    this.client = new ClientInvariantAsserter(control);
  }
}
