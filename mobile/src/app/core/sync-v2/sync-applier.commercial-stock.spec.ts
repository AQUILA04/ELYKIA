import { createSqlJsDatabase } from '../../../testing/sqljs-database';
import { SyncApplierService } from './sync-applier.service';

describe('SyncApplierService commercial stock positions', () => {
  it('replaces the row written by an online refresh instead of adding the quantity twice', async () => {
    const db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE commercial_stock_items (articleId TEXT, commercialUsername TEXT, activityType TEXT);
      INSERT INTO commercial_stock_items VALUES ('riz', 'ama', 'CREDIT');
      INSERT INTO commercial_stock_items VALUES ('riz', 'ama', 'TONTINE');
      INSERT INTO commercial_stock_items VALUES ('riz', 'kofi', 'CREDIT');
    `);
    const applier = new SyncApplierService({} as any, {} as any) as any;
    const [cleanup] = applier.buildUpsertStatementsForRecord({
      entityType: 'COMMERCIAL_STOCK', uid: 'p1', serverId: 1, serverSeq: 1,
      payload: { articleUid: 'riz', commercialUsername: 'ama', activityType: 'CREDIT' }
    }, '2026-12-29T00:00:00Z', false);

    // La colonne `uid` n'existe que pour distinguer les lignes déjà venues de la synchro.
    db.script('ALTER TABLE commercial_stock_items ADD COLUMN uid TEXT');
    await db.executeSet([cleanup]);

    const rows = (await db.query('SELECT commercialUsername AS u, activityType AS t FROM commercial_stock_items')).values;
    expect(rows).toEqual([{ u: 'ama', t: 'TONTINE' }, { u: 'kofi', t: 'CREDIT' }]);
  });
});
