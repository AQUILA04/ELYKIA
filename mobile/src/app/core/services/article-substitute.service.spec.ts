import { createSqlJsDatabase, SqlJsDatabase } from '../../../testing/sqljs-database';
import { LocalArticleSubstituteService, replaceLocalSubstituteStatements } from './article-substitute.service';

describe('LocalArticleSubstituteService', () => {
  let db: SqlJsDatabase;
  let service: LocalArticleSubstituteService;
  let username: string | undefined;

  beforeEach(async () => {
    db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE articles (id TEXT PRIMARY KEY, serverId INTEGER, name TEXT, commercialName TEXT, type TEXT,
        sellingPrice REAL, creditSalePrice REAL, warehouseAvailableQuantity INTEGER, stockQuantity INTEGER, state TEXT);
      CREATE TABLE commercial_stock_items (articleId TEXT, commercialUsername TEXT, activityType TEXT, quantityRemaining INTEGER);
      CREATE TABLE article_substitutes (articleId TEXT, substituteArticleId TEXT, sortOrder INTEGER,
        PRIMARY KEY (articleId, substituteArticleId));
      INSERT INTO articles VALUES ('riz', 1, 'Riz', 'Riz', 'CEREALE', 100, 120, 0, 0, 'ENABLED');
      INSERT INTO articles VALUES ('riz-b', 2, 'Riz B', 'Riz B', ' cereale ', 110, 130, 4, 0, 'ENABLED');
      INSERT INTO articles VALUES ('riz-c', 3, 'Riz C', 'Riz C', 'CEREALE', 90, 100, 0, 999, 'ENABLED');
      INSERT INTO articles VALUES ('huile', 4, 'Huile', 'Huile', 'HUILE', 90, 100, 9, 0, 'ENABLED');
      INSERT INTO commercial_stock_items VALUES ('riz-b', 'ama', 'TONTINE', 2);
      INSERT INTO commercial_stock_items VALUES ('riz-b', 'ama', 'CREDIT', 7);
      INSERT INTO commercial_stock_items VALUES ('riz-c', 'kofi', 'TONTINE', 5);
      INSERT INTO commercial_stock_items VALUES ('huile', 'ama', 'TONTINE', 5);
    `);
    await db.executeSet(replaceLocalSubstituteStatements('riz', [
      { articleUid: 'riz-c', sortOrder: 0 },
      { articleUid: 'riz-b', sortOrder: 1 },
      { articleUid: 'huile', sortOrder: 2 },
    ]));
    username = 'ama';
    const auth = { get currentUser() { return username ? { username } : null; } };
    service = new LocalArticleSubstituteService(db as any, auth as any);
  });

  it('reads the tontine stock of the signed-in commercial, not the article quantity or the credit stock', async () => {
    const found = await service.findTontineAvailableSubstitutes('riz');

    expect(found.map(sub => [sub.articleId, sub.availableQuantity])).toEqual([['riz-b', 2]]);
    expect(found[0].originalServerId).toBe(1);
  });

  it('reads the credit stock for a sale', async () => {
    const found = await service.findCreditAvailableSubstitutes('riz');

    expect(found.map(sub => sub.availableQuantity)).toEqual([7]);
  });

  it('shows nothing from another commercial and nothing when nobody is signed in', async () => {
    username = 'kofi';
    expect((await service.findTontineAvailableSubstitutes('riz')).map(sub => sub.articleId)).toEqual(['riz-c']);
    username = undefined;
    expect(await service.findTontineAvailableSubstitutes('riz')).toEqual([]);
  });

  it('accepts a line that still designates the article by its server id', async () => {
    expect((await service.findWarehouseAvailableSubstitutes('1')).map(sub => sub.articleId)).toEqual(['riz-b']);
  });

  it('forgets the links removed on the server', async () => {
    await db.executeSet(replaceLocalSubstituteStatements('riz', []));

    expect(await service.findTontineAvailableSubstitutes('riz')).toEqual([]);
  });
});
