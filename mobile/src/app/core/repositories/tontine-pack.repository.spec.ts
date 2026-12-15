import { describe, it, expect, vi } from 'vitest';
import { TontinePackRepository } from './tontine-pack.repository';
import {
  canMarkTontineDeliveryAsDelivered,
  getTontineDeliveryStatusLabel,
  isBlockingTontineDeliveryStatus,
} from '../utils/tontine-delivery-status.util';

describe('TontinePackRepository & Lot 9 delivery statuses', () => {
  it('replaces published packs in one atomic executeSet and reads them locally', async () => {
    const executeSet = vi.fn().mockResolvedValue({ changes: { changes: 1 } });
    const query = vi.fn()
      .mockResolvedValueOnce({ values: [{ id: 1, tontineSessionId: 5, code: 'PACK-1', name: 'Pack Or', packPrice: 25000, retailValue: 28000, discountAmount: 3000, associatedDailyStake: 200, enrolledCount: 2, status: 'PUBLISHED' }] })
      .mockResolvedValueOnce({ values: [{ id: 10, packId: 1, articleId: 99, articleName: 'Riz 25kg', quantity: 1, tontineUnitPrice: 20000, retailLineAmount: 20000, allocatedLineAmount: 18000 }] });
    const repo = new TontinePackRepository({ getDb: () => ({ executeSet, query }) } as never);

    await repo.replacePublishedCatalog([{
      id: 1, tontineSessionId: 5, code: 'PACK-1', name: 'Pack Or', packPrice: 25000,
      retailValue: 28000, discountAmount: 3000, associatedDailyStake: 200, enrolledCount: 2,
      status: 'PUBLISHED', items: [{ id: 10, packId: 1, articleId: 99, articleName: 'Riz 25kg', quantity: 1, tontineUnitPrice: 20000, retailLineAmount: 20000, allocatedLineAmount: 18000 }],
    }], '2027-01-10T09:00:00Z');

    expect(executeSet).toHaveBeenCalledTimes(1);
    const [statements, transaction] = executeSet.mock.calls[0];
    expect(transaction).toBe(true);
    // 2 DELETE + 1 pack + 1 article
    expect(statements).toHaveLength(4);
    expect(statements[0].statement).toContain('DELETE FROM tontine_pack_items');
    const list = await repo.listPublished(5);
    expect(list.length).toBe(1);
    expect(list[0].items[0].articleName).toBe('Riz 25kg');
  });

  it('propagates the error and leaves the previous catalog untouched when executeSet fails', async () => {
    const executeSet = vi.fn().mockRejectedValue(new Error('disk full'));
    const repo = new TontinePackRepository({ getDb: () => ({ executeSet, query: vi.fn() }) } as never);

    await expect(repo.replacePublishedCatalog([], '2027-01-10T09:00:00Z')).rejects.toThrow('disk full');
    expect(executeSet).toHaveBeenCalledTimes(1);
  });

  it('handles Lot 9 v2 statuses ORDER_AWAITING, READY and SETTLED_NO_DELIVERY', () => {
    expect(getTontineDeliveryStatusLabel('ORDER_AWAITING')).toBe('En attente de préparation');
    expect(getTontineDeliveryStatusLabel('READY')).toBe('Prête à remettre');
    expect(getTontineDeliveryStatusLabel('SETTLED_NO_DELIVERY')).toBe('Soldée sans livraison');
    expect(canMarkTontineDeliveryAsDelivered('READY')).toBe(true);
    expect(isBlockingTontineDeliveryStatus('SETTLED_NO_DELIVERY')).toBe(true);
  });
});
