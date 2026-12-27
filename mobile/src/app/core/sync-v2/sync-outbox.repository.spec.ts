import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SyncOutboxRepository } from './sync-outbox.repository';
import { DatabaseService } from '../services/database.service';

describe('SyncOutboxRepository (Sync Engine v2)', () => {
  let dbMock: {
    query: ReturnType<typeof vi.fn>;
    execute: ReturnType<typeof vi.fn>;
    executeSet: ReturnType<typeof vi.fn>;
  };
  let repo: SyncOutboxRepository;

  beforeEach(() => {
    dbMock = {
      query: vi.fn().mockResolvedValue({ values: [] }),
      execute: vi.fn().mockResolvedValue({ changes: { changes: 1 } }),
      executeSet: vi.fn().mockResolvedValue({ changes: { changes: 1 } })
    };
    repo = new SyncOutboxRepository(dbMock as unknown as DatabaseService);
  });

  it('assigns topological priority and builds transactional enqueue statement', () => {
    const { mutation, statement } = repo.buildEnqueueStatement({
      commercialUsername: 'comm1',
      aggregateType: 'RECOVERY',
      aggregateUid: 'rec-uid-1',
      operation: 'CREATE',
      dependsOnUid: 'dist-uid-1',
      payload: { distributionUid: 'dist-uid-1', amount: 1000 }
    });

    expect(mutation.priority).toBe(60);
    expect(mutation.dependsOnUid).toBe('dist-uid-1');
    expect(mutation.status).toBe('PENDING');
    expect(statement.statement).toContain('INSERT INTO sync_outbox');
    expect(statement.values?.[1]).toBe('comm1');
  });

  it('coalesces consecutive PENDING UPDATE_INFO mutations on the same aggregateUid and unions dirtyFields', async () => {
    dbMock.query.mockResolvedValueOnce({
      values: [{
        mutationId: 'mut-existing',
        commercialUsername: 'comm1',
        aggregateType: 'CLIENT',
        aggregateUid: 'client-uid-1',
        operation: 'UPDATE_INFO',
        payloadJson: JSON.stringify({ phone: '90000001' }),
        dirtyFieldsJson: JSON.stringify(['phone']),
        baseServerSeq: 10,
        dependsOnUid: null,
        priority: 20,
        status: 'PENDING',
        retryCount: 0,
        nextRetryAt: null,
        lastErrorCode: null,
        lastErrorMessage: null,
        existingEntityUid: null,
        operationConsentCode: null,
        createdAt: '2026-12-27T08:00:00Z',
        updatedAt: '2026-12-27T08:00:00Z'
      }]
    });

    const coalesced = await repo.enqueue({
      commercialUsername: 'comm1',
      aggregateType: 'CLIENT',
      aggregateUid: 'client-uid-1',
      operation: 'UPDATE_INFO',
      payload: { address: 'Tokoin' },
      dirtyFields: ['address'],
      baseServerSeq: 12
    });

    expect(coalesced.mutationId).toBe('mut-existing');
    expect(coalesced.dirtyFields).toEqual(['phone', 'address']);
    expect(coalesced.payload).toEqual({ phone: '90000001', address: 'Tokoin' });
    expect(coalesced.baseServerSeq).toBe(10); // keeps earliest baseServerSeq!
    expect(dbMock.execute).toHaveBeenCalledWith(
      expect.stringContaining('UPDATE sync_outbox'),
      expect.any(Array)
    );
  });

  it('cascades BLOCKED_BY_PARENT when a parent mutation fails permanently', async () => {
    await repo.markPermanentFailure(
      'mut-client-1',
      'client-uid-1',
      'comm1',
      'DUPLICATE_ENTITY',
      'Téléphone déjà utilisé',
      'existing-client-uid-99'
    );

    expect(dbMock.executeSet).toHaveBeenCalledTimes(1);
    const statements = dbMock.executeSet.mock.calls[0][0];
    expect(statements).toHaveLength(2);
    expect(statements[0].statement).toContain(`status = 'FAILED_PERMANENT'`);
    expect(statements[0].values).toContain('existing-client-uid-99');
    expect(statements[1].statement).toContain(`status = 'BLOCKED_BY_PARENT'`);
    expect(statements[1].values).toContain('client-uid-1');
  });

  it('reattaches child tables and blocked outbox payloads to an existing canonical clientUid', async () => {
    dbMock.query.mockResolvedValueOnce({
      values: [{
        mutationId: 'mut-dist-1',
        payloadJson: JSON.stringify({ clientUid: 'dup-client-uid', totalAmount: 5000 })
      }]
    });

    await repo.reattachChildrenToExistingClient('dup-client-uid', 'canonical-client-uid', 'comm1');

    expect(dbMock.executeSet).toHaveBeenCalledTimes(1);
    const set = dbMock.executeSet.mock.calls[0][0];
    expect(set.some((s: any) => s.statement.includes('UPDATE distributions SET clientId = ? WHERE clientId = ?'))).toBe(true);
    expect(set.some((s: any) => s.statement.includes('UPDATE recoveries SET clientId = ? WHERE clientId = ?'))).toBe(true);
    expect(set.some((s: any) => s.statement.includes('UPDATE tontine_members SET clientId = ? WHERE clientId = ?'))).toBe(true);
    const reattachedMut = set.find((s: any) => s.statement.includes('UPDATE sync_outbox') && s.statement.includes('dependsOnUid = NULL'));
    expect(reattachedMut).toBeDefined();
    expect(JSON.parse(reattachedMut.values[0]).clientUid).toBe('canonical-client-uid');
  });

  it('filters fetchReadyBatch strictly by commercialUsername and orders by priority ASC, createdAt ASC', async () => {
    await repo.fetchReadyBatch('comm-alice', 25);

    expect(dbMock.query).toHaveBeenCalledWith(
      expect.stringContaining('WHERE commercialUsername = ?'),
      expect.arrayContaining(['comm-alice', 50])
    );
    const sql: string = dbMock.query.mock.calls[0][0];
    expect(sql).toContain('ORDER BY priority ASC, createdAt ASC');
  });
});
