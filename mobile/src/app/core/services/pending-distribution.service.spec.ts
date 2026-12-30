import { createSqlJsDatabase, SqlJsDatabase } from '../../../testing/sqljs-database';
import { PendingDistributionService } from './pending-distribution.service';

describe('PendingDistributionService', () => {
  let db: SqlJsDatabase;
  let service: PendingDistributionService;

  const rows = async (sql: string) => (await db.query(sql)).values;
  const stock = async () => (await rows(`SELECT quantityRemaining AS q FROM commercial_stock_items WHERE articleId = 'riz'`))[0].q;
  const outbox = async () => (await rows('SELECT * FROM sync_outbox'))[0];
  const change = (quantity: number, extra: Array<{ articleId: string; quantity: number }> = []) => ({
    clientId: 'c1', advance: 100, dailyPayment: 200, startDate: '2026-12-29', endDate: '2027-01-28',
    articles: [{ articleId: 'riz', quantity }, ...extra],
  });

  beforeEach(async () => {
    db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE articles (id TEXT PRIMARY KEY, name TEXT, creditSalePrice REAL, stockQuantity INTEGER);
      CREATE TABLE commercial_stock_items (articleId TEXT, commercialUsername TEXT, activityType TEXT,
        quantityRemaining INTEGER, quantitySold INTEGER, unitPrice REAL);
      CREATE TABLE commercial_stock_snapshot (commercialUsername TEXT, localSalesTotal REAL, updatedAt TEXT);
      CREATE TABLE distributions (id TEXT PRIMARY KEY, commercialId TEXT, clientId TEXT, totalAmount REAL, advance REAL,
        paidAmount REAL, remainingAmount REAL, dailyPayment REAL, startDate TEXT, endDate TEXT, articleCount INTEGER, syncDate TEXT);
      CREATE TABLE distribution_items (id TEXT, distributionId TEXT, articleId TEXT, quantity INTEGER, unitPrice REAL,
        totalPrice REAL, substitutedFromArticleId INTEGER);
      CREATE TABLE transactions (id TEXT, clientId TEXT, amount REAL);
      CREATE TABLE recoveries (distributionId TEXT);
      CREATE TABLE sync_outbox (mutationId TEXT, commercialUsername TEXT, aggregateType TEXT, aggregateUid TEXT,
        operation TEXT, payloadJson TEXT, dependsOnUid TEXT, status TEXT, retryCount INTEGER, nextRetryAt TEXT,
        lastErrorCode TEXT, lastErrorMessage TEXT, updatedAt TEXT);
      -- Prix catalogue (999) et stock catalogue (0) volontairement différents de la position.
      INSERT INTO articles VALUES ('riz', 'Riz', 999, 0);
      INSERT INTO articles VALUES ('huile', 'Huile', 999, 50);
      INSERT INTO commercial_stock_items VALUES ('riz', 'ama', 'CREDIT', 3, 2, 600);
      INSERT INTO commercial_stock_items VALUES ('huile', 'ama', 'CREDIT', 4, 0, 250);
      INSERT INTO commercial_stock_snapshot VALUES ('ama', 1000, '');
      INSERT INTO distributions (id, commercialId, clientId, totalAmount) VALUES ('d1', 'ama', 'c1', 1000);
      INSERT INTO distribution_items VALUES ('i1', 'd1', 'riz', 2, 500, 1000, NULL);
      INSERT INTO transactions VALUES ('trans-d1', 'c1', 1000);
      INSERT INTO sync_outbox VALUES ('m1', 'ama', 'DISTRIBUTION', 'd1', 'CREATE',
        '{"reference":"DIST-1","items":[]}', 'c1', 'PENDING', 0, NULL, NULL, NULL, '');
    `);
    service = new PendingDistributionService(db as any);
  });

  it('keeps the recorded price of a sold article and counts it back into the available stock', async () => {
    const articles = await service.editableArticles('d1', 'ama');

    expect(articles.map(a => [a.id, a.creditSalePrice, a.stockQuantity])).toEqual([['huile', 250, 4], ['riz', 500, 5]]);
  });

  it('still lists a sold article whose position disappeared, at its recorded price', async () => {
    await db.execute(`DELETE FROM commercial_stock_items WHERE articleId = 'riz'`);

    const riz = (await service.editableArticles('d1', 'ama')).find(a => a.id === 'riz');

    expect(riz).toEqual(expect.objectContaining({ creditSalePrice: 500, stockQuantity: 2 }));
  });

  it('sends the server the edited version, never the first one', async () => {
    await service.update('d1', 'ama', change(4, [{ articleId: 'huile', quantity: 1 }]));

    const mutation = await outbox();
    const payload = JSON.parse(mutation.payloadJson);
    expect(mutation.mutationId).not.toBe('m1');
    expect(payload).toEqual(expect.objectContaining({ reference: 'DIST-1', totalAmount: 2250, remainingAmount: 2150 }));
    expect(payload.items.map((i: any) => [i.articleUid, i.quantity, i.unitPrice])).toEqual([['riz', 4, 500], ['huile', 1, 250]]);
    expect(await stock()).toBe(1);
    expect((await rows('SELECT amount FROM transactions'))[0].amount).toBe(2250);
    expect((await rows('SELECT localSalesTotal AS t FROM commercial_stock_snapshot'))[0].t).toBe(2250);
  });

  it('refuses a quantity above the continuous position and writes nothing', async () => {
    await expect(service.update('d1', 'ama', change(6))).rejects.toThrow('Stock insuffisant : 5');
    expect(await stock()).toBe(3);
    expect((await outbox()).mutationId).toBe('m1');
  });

  it('refuses a zero, negative or decimal quantity', async () => {
    await expect(service.update('d1', 'ama', change(0))).rejects.toThrow('au moins un article');
    await expect(service.update('d1', 'ama', change(-1))).rejects.toThrow('au moins un article');
    await expect(service.update('d1', 'ama', change(1.5))).rejects.toThrow('nombre entier');
  });

  it('refuses to edit or delete a sale already sent', async () => {
    await db.execute(`UPDATE sync_outbox SET status = 'ACKED'`);

    await expect(service.update('d1', 'ama', change(1))).rejects.toThrow('déjà envoyée');
    await expect(service.remove('d1', 'ama')).rejects.toThrow('déjà envoyée');
  });

  it('refuses once money has been collected on the sale', async () => {
    await db.execute(`INSERT INTO recoveries VALUES ('d1')`);

    await expect(service.remove('d1', 'ama')).rejects.toThrow('recouvrement');
    expect((await rows('SELECT id FROM distributions')).length).toBe(1);
  });

  it('never touches the sale of another commercial', async () => {
    await expect(service.remove('d1', 'kofi')).rejects.toThrow('introuvable');
  });

  it('a deleted sale is never sent and its stock comes back once', async () => {
    await service.remove('d1', 'ama');

    expect(await rows('SELECT * FROM sync_outbox')).toEqual([]);
    expect(await rows('SELECT * FROM distributions')).toEqual([]);
    expect(await rows('SELECT * FROM transactions')).toEqual([]);
    expect(await stock()).toBe(5);
    await expect(service.remove('d1', 'ama')).rejects.toThrow('introuvable');
    expect(await stock()).toBe(5);
  });
});
