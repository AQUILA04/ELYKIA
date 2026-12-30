import { repairPendingLocalUids } from './repair-local-uids';
import { isUuid } from './uid.util';
import { orderDailyStake } from '../services/distribution.service';

function fakeDb(outbox: Array<{ aggregateType: string; aggregateUid: string }>) {
  const runs: Array<{ sql: string; values: unknown[] }> = [];
  return {
    runs,
    db: {
      query: async () => ({ values: outbox }),
      run: async (sql: string, values: unknown[]) => { runs.push({ sql, values }); return {}; }
    } as any
  };
}

describe('repairPendingLocalUids', () => {
  it('ne touche pas aux identifiants déjà conformes', async () => {
    const { db, runs } = fakeDb([{ aggregateType: 'DISTRIBUTION', aggregateUid: '0190a6c2-7b1e-7c3a-9f00-1234567890ab' }]);
    expect(await repairPendingLocalUids(db)).toBe(0);
    expect(runs.length).toBe(0);
  });

  it('remplace l\'identifiant d\'une vente avant celui de son encaissement et reprend les références', async () => {
    const { db, runs } = fakeDb([
      { aggregateType: 'RECOVERY', aggregateUid: 'REC-2026001-ABCDEF' },
      { aggregateType: 'DISTRIBUTION', aggregateUid: 'local-1767000000000' }
    ]);
    expect(await repairPendingLocalUids(db)).toBe(2);

    const sale = runs.find(r => r.sql.startsWith('UPDATE distributions SET id'))!;
    expect(isUuid(sale.values[0])).toBe(true);
    const child = runs.find(r => r.sql.startsWith('UPDATE recoveries SET distributionId'))!;
    expect(child.values).toEqual([sale.values[0], 'local-1767000000000']);
    expect(runs.indexOf(sale)).toBeLessThan(runs.findIndex(r => r.sql.startsWith('UPDATE recoveries SET id')));
    // La référence lisible est conservée avant le changement d'identifiant.
    expect(runs.find(r => r.sql.includes('COALESCE(reference'))!.values).toEqual(['REC-2026001-ABCDEF', 'REC-2026001-ABCDEF']);
  });
});

describe('orderDailyStake', () => {
  it('suit la mise calculée par le serveur', () => {
    expect(orderDailyStake(3000)).toBe(200);
    expect(orderDailyStake(12000)).toBe(400);
    expect(orderDailyStake(12100)).toBe(425);
  });
});
