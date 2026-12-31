import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SyncApplierService } from './sync-applier.service';
import { DatabaseService } from '../services/database.service';
import { SyncOutboxRepository } from './sync-outbox.repository';
import { SyncCursorState, SyncRecord } from './sync-v2.models';

describe('SyncApplierService (Sync Engine v2)', () => {
  let dbMock: {
    query: ReturnType<typeof vi.fn>;
    execute: ReturnType<typeof vi.fn>;
    executeSet: ReturnType<typeof vi.fn>;
  };
  let outboxMock: {
    buildSaveCursorStatement: ReturnType<typeof vi.fn>;
    recordConflict: ReturnType<typeof vi.fn>;
    markAcked: ReturnType<typeof vi.fn>;
  };
  let applier: SyncApplierService;

  const nextCursor: SyncCursorState = {
    commercialUsername: 'comm1',
    scope: 'MAIN',
    cursor: 100,
    bootstrapState: 'DONE',
    bootstrapEntity: null,
    bootstrapAfterId: 0,
    snapshotCursor: 100,
    lastSyncedAt: '2026-12-27T08:00:00Z'
  };

  beforeEach(() => {
    dbMock = {
      query: vi.fn().mockResolvedValue({ values: [] }),
      execute: vi.fn().mockResolvedValue({ changes: { changes: 1 } }),
      executeSet: vi.fn().mockResolvedValue({ changes: { changes: 1 } })
    };
    outboxMock = {
      buildSaveCursorStatement: vi.fn().mockReturnValue({ statement: 'INSERT INTO sync_cursors ...', values: [] }),
      recordConflict: vi.fn().mockResolvedValue(undefined),
      markAcked: vi.fn().mockResolvedValue(undefined)
    };
    applier = new SyncApplierService(
      dbMock as unknown as DatabaseService,
      outboxMock as unknown as SyncOutboxRepository
    );
  });

  it('protects local DIRTY_CREATE rows via GuardedUPSERT WHERE syncState = SYNCED guard', async () => {
    const record: SyncRecord = {
      entityType: 'CLIENT',
      uid: 'client-uid-1',
      serverId: 50,
      serverSeq: 90,
      payload: { id: 'client-uid-1', firstname: 'ServerName', lastname: 'Test', phone: '90000000' }
    };

    await applier.applyPageAtomically([record], [], nextCursor, 'comm1');

    const statements = dbMock.executeSet.mock.calls[0][0];
    const upsertStmt = statements.find((s: any) => s.statement.includes('INSERT INTO clients'));
    expect(upsertStmt).toBeDefined();
    // La clause WHERE SQLite garantit que toute ligne locale en DIRTY_CREATE n'est JAMAIS écrasée
    expect(upsertStmt.statement).toContain(`WHERE COALESCE(clients.syncState, 'SYNCED') = 'SYNCED'`);
    expect(upsertStmt.statement).not.toContain('INSERT OR REPLACE');
  });

  it('performs field-level merge on DIRTY_UPDATE client without overwriting local dirtyFields', async () => {
    dbMock.query.mockResolvedValueOnce({
      values: [{
        id: 'client-uid-2',
        dirtyFields: JSON.stringify(['address'])
      }]
    });

    const record: SyncRecord = {
      entityType: 'CLIENT',
      uid: 'client-uid-2',
      serverId: 51,
      serverSeq: 95,
      payload: {
        id: 'client-uid-2',
        firstname: 'Kofi',
        lastname: 'Mensah',
        phone: '99887766', // modifié sur le serveur -> doit être appliqué
        address: 'Adresse Serveur' // dans dirtyFields -> NE DOIT PAS être écrasé !
      }
    };

    const res = await applier.applyPageAtomically([record], [], nextCursor, 'comm1');

    expect(res.appliedUpserts).toBe(1);
    const statements = dbMock.executeSet.mock.calls[0][0];
    const mergeStmt = statements.find((s: any) => s.statement.startsWith('UPDATE clients SET'));
    expect(mergeStmt).toBeDefined();
    expect(mergeStmt.statement).toContain('phone = ?');
    expect(mergeStmt.statement).not.toContain('address = ?');
  });

  it('converts incoming tombstone on a dirty local row into a CONFLICT instead of deleting local work', async () => {
    dbMock.query.mockImplementation(async (sql: string) => {
      if (sql.includes("<> 'SYNCED'")) {
        return { values: [{ id: 'client-uid-dirty', syncState: 'DIRTY_UPDATE' }] };
      }
      return { values: [] };
    });

    await applier.applyPageAtomically(
      [],
      [{ entityType: 'CLIENT', uid: 'client-uid-dirty', serverId: 52, serverSeq: 99 }],
      nextCursor,
      'comm1'
    );

    const statements = dbMock.executeSet.mock.calls[0][0];
    expect(statements.some((s: any) => s.statement.includes(`syncState = 'CONFLICT'`))).toBe(true);
    expect(outboxMock.recordConflict).toHaveBeenCalledWith(
      expect.objectContaining({
        entityType: 'CLIENT',
        entityUid: 'client-uid-dirty',
        resolution: 'OPEN'
      })
    );
  });

  it('applies push ACK without PK rewrite and records non-blocking AUTO_SERVER_WINS notice when fields were overridden', async () => {
    await applier.applyPushAck(
      {
        mutationId: 'mut-1',
        status: 'APPLIED',
        uid: 'client-uid-3',
        serverId: 500,
        serverSeq: 120,
        canonicalEntity: {
          entityType: 'CLIENT',
          uid: 'client-uid-3',
          serverId: 500,
          serverSeq: 120,
          payload: { id: 'client-uid-3', firstname: 'Ama', lastname: 'Koffi', phone: '90111111' }
        },
        errorCode: null,
        errorMessage: null,
        existingEntityUid: null,
        mergedFields: ['address'],
        serverOverriddenFields: ['phone']
      },
      'CLIENT',
      'comm1'
    );

    expect(outboxMock.markAcked).toHaveBeenCalledWith('mut-1');
    const statements = dbMock.executeSet.mock.calls[0][0];
    // Zéro réécriture de PK (pas de UPDATE ... SET id = ?)
    expect(statements.some((s: any) => /UPDATE\s+\w+\s+SET\s+id\s*=/i.test(s.statement))).toBe(false);
    expect(outboxMock.recordConflict).toHaveBeenCalledWith(
      expect.objectContaining({
        entityUid: 'client-uid-3',
        overriddenFields: ['phone'],
        resolution: 'AUTO_SERVER_WINS'
      })
    );
  });

  it('renseigne les colonnes obligatoires du reliquat reçu du serveur', async () => {
    const record: any = {
      entityType: 'RELIQUAT', uid: 'rel-1', serverId: 1, serverSeq: 7,
      payload: { clientUid: 'cli-1', totalAmount: 100, commercialUsername: 'comm1' }
    };
    const cursor: SyncCursorState = {
      commercialUsername: 'comm1', scope: 'MAIN', cursor: 7, bootstrapState: 'DONE',
      bootstrapEntity: null, bootstrapAfterId: 0, snapshotCursor: 7, lastSyncedAt: '2026-12-31T00:00:00Z'
    };

    await applier.applyPageAtomically([record], [], cursor, 'comm1');

    const upsert = dbMock.executeSet.mock.calls[0][0]
      .find((s: any) => s.statement.includes('INSERT INTO client_reliquats'));
    const columns: string[] = upsert.statement.match(/\(([^)]+)\) VALUES/)[1].split(', ');
    expect(upsert.values[columns.indexOf('commercialId')]).toBe('comm1');
    expect(upsert.values[columns.indexOf('createdAt')]).toBeTruthy();
    expect(upsert.values[columns.indexOf('updatedAt')]).toBeTruthy();
    expect(upsert.statement).not.toContain('createdAt = excluded.createdAt');
  });
});
