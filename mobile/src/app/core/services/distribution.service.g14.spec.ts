import { of } from 'rxjs';
import { DistributionService } from './distribution.service';

/** E60 et E65 : une vente n'a qu'un chemin d'écriture, et un client retiré n'en reçoit plus. */
describe('DistributionService field sales', () => {
  const build = (overrides: { writable?: boolean } = {}) => {
    const legacy = { postCreateDistribution: vi.fn() };
    const engine = { enqueueAfterLocalWrite: vi.fn(async (o: any) => ({ mode: 'offline', data: o.localResult })) };
    const pending = { update: vi.fn(async () => undefined) };
    const fieldGuard = {
      assertDirectDistributionAllowed: vi.fn(async () => undefined),
      assertClientWritable: vi.fn(async () => {
        if (overrides.writable === false) {
          throw new Error('Client en consultation seule');
        }
      })
    };
    const dbService = { saveDistributionsAndItems: vi.fn(), addTransaction: vi.fn() };
    const stock = {
      getStockItem: vi.fn(async () => ({ quantityRemaining: 5, unitPrice: 500 })),
      updateStock: vi.fn(), updateQuantity: vi.fn(), updateQuantities: vi.fn(), decrementStock: vi.fn()
    };
    const snapshot = { canDistribute: vi.fn(async () => ({ allowed: true })), incrementLocalSales: vi.fn() };
    const service = new DistributionService(
      {} as any, dbService as any, { select: () => of({ username: 'ama' }) } as any, {} as any, stock as any,
      {} as any, { findById: vi.fn(async () => ({ id: 'd1' })) } as any, { findByIds: vi.fn(async () => []) } as any,
      snapshot as any, { log: vi.fn(), error: vi.fn() } as any,
      { requireDailyConsent: vi.fn() } as any, { getActiveConsentCode: () => null } as any,
      { confirmAmount: vi.fn(async (total: number) => total) } as any,
      legacy as any, {} as any, engine as any, fieldGuard as any, pending as any
    );
    return { service, legacy, engine, pending };
  };

  it('sends a new sale through sync v2 only, never through the legacy endpoint too', async () => {
    const { service, legacy, engine } = build();

    await new Promise<void>((resolve, reject) => service.createDistribution({
      clientId: 'c1', articles: [{ articleId: 'riz', quantity: 2 }], totalAmount: 1000, dailyPayment: 200, advance: 0
    } as any).subscribe({ next: () => resolve(), error: reject }));

    expect(engine.enqueueAfterLocalWrite).toHaveBeenCalledTimes(1);
    expect(legacy.postCreateDistribution).not.toHaveBeenCalled();
  });

  it('refuses to edit a pending sale for a client no longer writable', async () => {
    const { service, pending } = build({ writable: false });

    await expect(new Promise((resolve, reject) => service.updateDistribution({ id: 'd1', clientId: 'c1', articles: [] })
      .subscribe({ next: resolve, error: reject }))).rejects.toThrow('consultation seule');
    expect(pending.update).not.toHaveBeenCalled();
  });
});
