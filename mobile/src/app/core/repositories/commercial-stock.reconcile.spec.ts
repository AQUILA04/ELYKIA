import { createSqlJsDatabase, SqlJsDatabase } from '../../../testing/sqljs-database';
import { CommercialStockRepository } from './commercial-stock.repository';

/** E63 : après un rafraîchissement, le stock affiché = position serveur moins les ventes pas encore envoyées. */
describe('CommercialStockRepository server reconciliation', () => {
  let db: SqlJsDatabase;
  let repository: CommercialStockRepository;

  beforeEach(async () => {
    db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE articles (id TEXT PRIMARY KEY, serverId INTEGER);
      CREATE TABLE commercial_stock_items (articleId TEXT, quantityRemaining INTEGER, quantityTaken INTEGER,
        quantitySold INTEGER, quantityReturned INTEGER, commercialUsername TEXT, month INTEGER, year INTEGER,
        updatedAt TEXT, unitPrice REAL, activityType TEXT);
      CREATE TABLE distributions (id TEXT, commercialId TEXT, isLocal INTEGER, isSync INTEGER);
      CREATE TABLE distribution_items (distributionId TEXT, articleId TEXT, quantity INTEGER);
      INSERT INTO articles VALUES ('uid-riz', 77);
      INSERT INTO distributions VALUES ('d1', 'ama', 1, 0);
      INSERT INTO distribution_items VALUES ('d1', 'uid-riz', 3);
    `);
    repository = new CommercialStockRepository(
      Object.assign(db, { ensureReady: async () => undefined, isReady: () => true }) as any,
      { log: () => undefined, error: () => undefined } as any
    );
  });

  it('deducts an unsent sale although the server names the article differently', async () => {
    await repository.reconcileServerStock([{ articleId: '77', quantityRemaining: 10 } as any], 'ama');

    const rows = (await db.query('SELECT articleId, quantityRemaining FROM commercial_stock_items')).values;
    expect(rows).toEqual([{ articleId: 'uid-riz', quantityRemaining: 7 }]);
  });
});
