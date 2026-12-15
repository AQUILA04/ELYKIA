import { describe, it, expect, vi } from 'vitest';
import { TontinePackRepository } from './tontine-pack.repository';
import {
  canMarkTontineDeliveryAsDelivered,
  getTontineDeliveryStatusLabel,
  isBlockingTontineDeliveryStatus,
} from '../utils/tontine-delivery-status.util';

describe('TontinePackRepository & Lot 9 delivery statuses', () => {
  it('replaces published packs inside an explicit transaction and reads them locally', async () => {
    const execute = vi.fn().mockResolvedValue(undefined);
    const query = vi.fn()
      .mockResolvedValueOnce({ values: [{ id: 1, tontineSessionId: 5, code: 'PACK-1', name: 'Pack Or', packPrice: 25000, retailValue: 28000, discountAmount: 3000, associatedDailyStake: 200, enrolledCount: 2, status: 'PUBLISHED' }] })
      .mockResolvedValueOnce({ values: [{ id: 10, packId: 1, articleId: 99, articleName: 'Riz 25kg', quantity: 1, tontineUnitPrice: 20000, retailLineAmount: 20000, allocatedLineAmount: 18000 }] });
    const run = vi.fn().mockResolvedValue({ changes: { changes: 1 } });
    const repo = new TontinePackRepository({ getDb: () => ({ execute, query, run }) } as never);

    await repo.replacePublishedCatalog([{
      id: 1, tontineSessionId: 5, code: 'PACK-1', name: 'Pack Or', packPrice: 25000,
      retailValue: 28000, discountAmount: 3000, associatedDailyStake: 200, enrolledCount: 2,
      status: 'PUBLISHED', items: [{ id: 10, packId: 1, articleId: 99, articleName: 'Riz 25kg', quantity: 1, tontineUnitPrice: 20000, retailLineAmount: 20000, allocatedLineAmount: 18000 }],
    }], '2027-01-10T09:00:00Z');

    expect(execute).toHaveBeenNthCalledWith(1, 'BEGIN TRANSACTION;');
    expect(execute).toHaveBeenNthCalledWith(2, 'COMMIT;');
    expect(run).toHaveBeenCalledTimes(4);
    const list = await repo.listPublished(5);
    expect(list.length).toBe(1);
    expect(list[0].items[0].articleName).toBe('Riz 25kg');
  });

  it('rolls back transaction if catalog sync fails mid-way', async () => {
    const execute = vi.fn().mockResolvedValue(undefined);
    const run = vi.fn()
      .mockResolvedValueOnce({ changes: { changes: 1 } })
      .mockRejectedValueOnce(new Error('disk full'));
    const repo = new TontinePackRepository({ getDb: () => ({ execute, query: vi.fn(), run }) } as never);

    await expect(repo.replacePublishedCatalog([], '2027-01-10T09:00:00Z')).rejects.toThrow('disk full');
    expect(execute).toHaveBeenNthCalledWith(1, 'BEGIN TRANSACTION;');
    expect(execute).toHaveBeenNthCalledWith(2, 'ROLLBACK;');
  });

  it('handles Lot 9 v2 statuses ORDER_AWAITING, READY and SETTLED_NO_DELIVERY', () => {
    expect(getTontineDeliveryStatusLabel('ORDER_AWAITING')).toBe('En attente de préparation');
    expect(getTontineDeliveryStatusLabel('READY')).toBe('Prête à remettre');
    expect(getTontineDeliveryStatusLabel('SETTLED_NO_DELIVERY')).toBe('Soldée sans livraison');
    expect(canMarkTontineDeliveryAsDelivered('READY')).toBe(true);
    expect(isBlockingTontineDeliveryStatus('SETTLED_NO_DELIVERY')).toBe(true);
  });
});
