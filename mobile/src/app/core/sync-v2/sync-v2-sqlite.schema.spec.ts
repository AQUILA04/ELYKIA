import { describe, expect, it, vi } from 'vitest';
import { runMigrateToV53SyncV2, syncV2SqliteDdl } from './sync-v2-sqlite.schema';
import { legacySyncUid } from './uid.util';

describe('sync-v2-sqlite.schema (Migration v52 -> v53 offline-safe)', () => {
  it('generates DDL for sync_cursors, sync_outbox, sync_conflicts, and media_outbox without id_mappings', () => {
    const ddl = syncV2SqliteDdl();
    expect(ddl).toContain('CREATE TABLE IF NOT EXISTS sync_cursors');
    expect(ddl).toContain('CREATE TABLE IF NOT EXISTS sync_outbox');
    expect(ddl).toContain('CREATE TABLE IF NOT EXISTS sync_conflicts');
    expect(ddl).toContain('CREATE TABLE IF NOT EXISTS media_outbox');
    expect(ddl).not.toContain('id_mappings');
  });

  it('converts numeric server IDs via legacySyncUid, rewrites child FKs, migrates unsynced rows to sync_outbox, and drops id_mappings', async () => {
    const executedSql: Array<{ sql: string; values?: any[] }> = [];
    const expectedClientUid = legacySyncUid('CLIENT', 42);
    const localClientUid = '0195a000-0000-7000-8000-000000000001';
    const localDistUid = '0195a000-0000-7000-8000-000000000002';

    const fakeDb: any = {
      execute: vi.fn(async (sql: string) => {
        executedSql.push({ sql });
      }),
      run: vi.fn(async (sql: string, values?: any[]) => {
        executedSql.push({ sql, values });
        return { changes: { changes: 1 } };
      }),
      query: vi.fn(async (sql: string, params?: any[]) => {
        if (sql.includes('sqlite_master')) {
          return { values: [{ name: params?.[0] ?? 'clients' }] };
        }
        if (sql.startsWith('PRAGMA table_info(')) {
          return { values: [{ name: 'id' }] };
        }
        if (sql === 'SELECT id FROM clients') {
          return { values: [{ id: '42' }, { id: localClientUid }] };
        }
        if (sql.includes('SELECT DISTINCT clientId AS fkVal FROM distributions')) {
          return { values: [{ fkVal: '42' }] };
        }
        if (sql.includes('FROM clients') && sql.includes('WHERE isSync = 0')) {
          return {
            values: [{
              id: localClientUid,
              firstname: 'Kofi',
              lastname: 'Local',
              commercial: 'comm1',
              isSync: 0,
              isLocal: 1
            }]
          };
        }
        if (sql.includes('FROM distributions WHERE isSync = 0')) {
          return {
            values: [{
              id: localDistUid,
              clientId: expectedClientUid,
              commercialId: 'comm1',
              totalAmount: 10000,
              isSync: 0,
              isLocal: 1
            }]
          };
        }
        return { values: [] };
      })
    };

    const addCol = vi.fn().mockResolvedValue(undefined);
    const logFn = vi.fn();
    await runMigrateToV53SyncV2(fakeDb, addCol, logFn);

    // 1. Numeric client id '42' converted to deterministic legacySyncUid('CLIENT', 42) + serverId=42
    expect(executedSql.some(e =>
      e.sql === 'UPDATE clients SET id = ?, serverId = ? WHERE id = ?' &&
      e.values?.[0] === expectedClientUid &&
      e.values?.[1] === 42 &&
      e.values?.[2] === '42'
    )).toBe(true);

    // 2. Child FK distributions.clientId updated from '42' -> legacySyncUid('CLIENT', 42)
    expect(executedSql.some(e =>
      e.sql === 'UPDATE distributions SET clientId = ? WHERE clientId = ?' &&
      e.values?.[0] === expectedClientUid &&
      e.values?.[1] === '42'
    )).toBe(true);

    // 3. Unsynced local client and distribution migrated to sync_outbox (zero data loss!)
    const outboxInserts = executedSql.filter(e => e.sql.includes('INSERT OR IGNORE INTO sync_outbox'));
    expect(outboxInserts.some(e => e.values?.[2] === 'CLIENT' && e.values?.[3] === localClientUid)).toBe(true);
    expect(outboxInserts.some(e => e.values?.[2] === 'DISTRIBUTION' && e.values?.[3] === localDistUid)).toBe(true);

    // 4. id_mappings permanently dropped and PRAGMA foreign_keys restored
    expect(executedSql.some(e => e.sql.includes('DROP TABLE IF EXISTS id_mappings'))).toBe(true);
    expect(executedSql[executedSql.length - 1].sql).toBe('PRAGMA foreign_keys = ON;');
  });
});
