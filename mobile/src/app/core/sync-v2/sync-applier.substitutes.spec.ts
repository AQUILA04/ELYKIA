import { describe, expect, it, vi } from 'vitest';
import { createSqlJsDatabase } from '../../../testing/sqljs-database';
import { SyncApplierService } from './sync-applier.service';

describe('SyncApplierService — substituts reçus avec l\'article', () => {
  const article = (substitutes: unknown) => ({
    entityType: 'ARTICLE' as const,
    uid: 'riz',
    serverId: 1,
    serverSeq: 5,
    payload: { name: 'Riz', substitutes },
  });

  async function apply(substitutes: unknown): Promise<any[]> {
    const db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE articles (id TEXT PRIMARY KEY, serverId INTEGER, name TEXT, commercialName TEXT, marque TEXT,
        model TEXT, type TEXT, creditSalePrice REAL, sellingPrice REAL, warehouseOnHandQuantity INTEGER,
        warehouseReservedQuantity INTEGER, warehouseAvailableQuantity INTEGER, warehouseStockAt TEXT,
        state TEXT, isSync INTEGER, lastUpdate TEXT, serverSeq INTEGER, syncState TEXT);
      CREATE TABLE article_substitutes (articleId TEXT, substituteArticleId TEXT, sortOrder INTEGER,
        PRIMARY KEY (articleId, substituteArticleId));
      INSERT INTO article_substitutes VALUES ('riz', 'ancien', 0);
    `);
    const applier = new SyncApplierService(db as any, { buildSaveCursorStatement: vi.fn() } as any);
    await applier.applyPageAtomically([article(substitutes)], [], null, 'ama');
    return (await db.query('SELECT substituteArticleId, sortOrder FROM article_substitutes ORDER BY sortOrder')).values;
  }

  it('fills the local table from the pulled article, so it is available offline', async () => {
    expect(await apply([{ articleUid: 'riz-b', sortOrder: 0 }, { articleUid: 'riz-c', sortOrder: 1 }])).toEqual([
      { substituteArticleId: 'riz-b', sortOrder: 0 },
      { substituteArticleId: 'riz-c', sortOrder: 1 },
    ]);
  });

  it('removes the links when the server sends an empty list', async () => {
    expect(await apply([])).toEqual([]);
  });

  it('keeps the links when an older server does not send the field', async () => {
    expect((await apply(undefined)).length).toBe(1);
  });
});
