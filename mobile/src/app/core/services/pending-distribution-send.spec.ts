import { createSqlJsDatabase, SqlJsDatabase } from '../../../testing/sqljs-database';
import { SyncEngineService } from '../sync-v2/sync-engine.service';
import { SyncOutboxRepository } from '../sync-v2/sync-outbox.repository';
import { OutboxSendGuard } from '../sync-v2/outbox-send-guard';
import { PendingDistributionService } from './pending-distribution.service';

describe('Distribution modifiée pendant son envoi', () => {
  let db: SqlJsDatabase;
  let service: PendingDistributionService;
  let engine: any;
  let sent: any[];
  let duringSend: () => Promise<void>;

  const change = (quantity: number) => ({
    clientId: 'c1', advance: 100, dailyPayment: 200, startDate: '2026-12-29', endDate: '2027-01-28',
    articles: [{ articleId: 'riz', quantity }],
  });
  const stock = async () => (await db.query('SELECT quantityRemaining AS q FROM commercial_stock_items')).values[0].q;
  const push = () => engine.runPushPhase('ama', null, { pushedApplied: 0, pushedRejected: 0, errors: [] }, new Set());

  beforeEach(async () => {
    db = await createSqlJsDatabase();
    db.script(`
      CREATE TABLE commercial_stock_items (articleId TEXT, commercialUsername TEXT, activityType TEXT,
        quantityRemaining INTEGER, quantitySold INTEGER, unitPrice REAL);
      CREATE TABLE commercial_stock_snapshot (commercialUsername TEXT, localSalesTotal REAL, updatedAt TEXT);
      CREATE TABLE distributions (id TEXT PRIMARY KEY, commercialId TEXT, clientId TEXT, totalAmount REAL, advance REAL,
        paidAmount REAL, remainingAmount REAL, dailyPayment REAL, startDate TEXT, endDate TEXT, articleCount INTEGER, syncDate TEXT);
      CREATE TABLE distribution_items (id TEXT, distributionId TEXT, articleId TEXT, quantity INTEGER, unitPrice REAL,
        totalPrice REAL, substitutedFromArticleId INTEGER);
      CREATE TABLE transactions (id TEXT, clientId TEXT, amount REAL);
      CREATE TABLE recoveries (distributionId TEXT);
      CREATE TABLE clients (id TEXT PRIMARY KEY, localRenewalAttemptId TEXT);
      CREATE TABLE sync_outbox (mutationId TEXT, commercialUsername TEXT, aggregateType TEXT, aggregateUid TEXT,
        operation TEXT, payloadJson TEXT, dirtyFieldsJson TEXT, dependsOnUid TEXT, baseServerSeq INTEGER, status TEXT,
        priority INTEGER, retryCount INTEGER, nextRetryAt TEXT, lastErrorCode TEXT, lastErrorMessage TEXT,
        existingEntityUid TEXT, operationConsentCode TEXT, createdAt TEXT, updatedAt TEXT);
      INSERT INTO commercial_stock_items VALUES ('riz', 'ama', 'CREDIT', 3, 2, 600);
      INSERT INTO commercial_stock_snapshot VALUES ('ama', 1000, '');
      INSERT INTO distributions (id, commercialId, clientId, totalAmount) VALUES ('d1', 'ama', 'c1', 1000);
      INSERT INTO distribution_items VALUES ('i1', 'd1', 'riz', 2, 500, 1000, NULL);
      INSERT INTO sync_outbox VALUES ('m1', 'ama', 'DISTRIBUTION', 'd1', 'CREATE',
        '{"items":[{"articleUid":"riz","quantity":2}]}', '[]', NULL, NULL, 'PENDING', 50, 0, NULL, NULL, NULL,
        NULL, NULL, '2026-12-29T10:00:00Z', '2026-12-29T10:00:00Z');
    `);
    sent = [];
    duringSend = async () => {};
    const api = {
      pushBatch: vi.fn(async (request: any) => {
        sent.push(...request.mutations);
        await duringSend();
        return { results: request.mutations.map((m: any) => ({ mutationId: m.mutationId, status: 'APPLIED' })) };
      }),
    };
    const applier = {
      applyPushAck: vi.fn(async (res: any) => db.execute(`UPDATE sync_outbox SET status = 'ACKED' WHERE mutationId = ?`, [res.mutationId])),
    };
    const guard = new OutboxSendGuard();
    engine = new SyncEngineService(db as any, {} as any, {} as any, {} as any, api as any,
      new SyncOutboxRepository(db as any), applier as any, {} as any, { log: vi.fn() } as any,
      undefined, guard);
    service = new PendingDistributionService(db as any, guard);
  });

  it('refuses the edit once the sale is leaving: the server never gets a stale version', async () => {
    let refusal = '';
    duringSend = async () => {
      await service.update('d1', 'ama', change(4)).catch(error => { refusal = error.message; });
    };

    await push();

    expect(refusal).toContain('en cours d\'envoi');
    expect(sent).toHaveLength(1);
    expect(await stock()).toBe(3);
  });

  it('lets the sale change again after a refusal of the server', async () => {
    await push();
    await db.execute(`UPDATE sync_outbox SET status = 'FAILED_PERMANENT'`);

    await service.update('d1', 'ama', change(4));

    expect(await stock()).toBe(1);
  });

  it('sends the edited version when the edit is saved as the sync starts', async () => {
    const edit = service.update('d1', 'ama', change(4));
    const sync = push();
    await Promise.all([edit, sync]);

    expect(sent).toHaveLength(1);
    expect(sent[0].payload.items[0].quantity).toBe(4);
  });
});
