import { describe, expect, it, vi } from 'vitest';
import { MOBILE_ACTIVITY_QUEUE_MAX, MobileActivityQueueRepository } from './mobile-activity-queue.repository';
import { DatabaseService } from '../services/database.service';
import { MobileQueuedActivityEvent } from './mobile-activity-event.types';

function makeEvent(id: string, occurredAt: string): MobileQueuedActivityEvent {
  return {
    eventId: id,
    occurredAt,
    category: 'BUSINESS',
    eventType: 'RECOVERY_RECORDED',
    offline: true,
    deviceId: 'dev-1',
    sessionId: 'sess-1',
    platform: 'android',
    appVersion: '3.20.0',
  };
}

describe('MobileActivityQueueRepository', () => {
  it('isolates queued events by username in memory fallback when DB is not ready', async () => {
    const dbService = { getDb: vi.fn().mockReturnValue(null) } as unknown as DatabaseService;
    const repo = new MobileActivityQueueRepository(dbService);

    await repo.enqueue(null, makeEvent('e-pre', '2026-12-31T07:00:00Z'));
    await repo.enqueue('com001', makeEvent('e-com1', '2026-12-31T07:01:00Z'));
    await repo.enqueue('rm001', makeEvent('e-rm1', '2026-12-31T07:02:00Z'));

    const forCom1 = await repo.dequeueBatch('com001', 50);
    expect(forCom1.map((e) => e.eventId)).toEqual(['e-pre', 'e-com1']);

    const forRm1 = await repo.dequeueBatch('rm001', 50);
    expect(forRm1.map((e) => e.eventId)).toEqual(['e-pre', 'e-rm1']);

    const forAnon = await repo.dequeueBatch(null, 50);
    expect(forAnon.map((e) => e.eventId)).toEqual(['e-pre']);

    await repo.deleteByEventIds(['e-pre', 'e-com1']);
    expect(await repo.countPending('com001')).toBe(0);
    expect(await repo.countPending('rm001')).toBe(1);
  });

  it('persists and queries SQLite rows scoped to username when DB is available', async () => {
    const run = vi.fn().mockResolvedValue({});
    const execute = vi.fn().mockResolvedValue({});
    const query = vi.fn().mockImplementation((sql: string) => {
      if (sql.includes('COUNT(*)')) {
        return Promise.resolve({ values: [{ cnt: 1 }] });
      }
      return Promise.resolve({
        values: [{ payload_json: JSON.stringify(makeEvent('e-1', '2026-12-31T08:00:00Z')) }],
      });
    });
    const dbService = { getDb: vi.fn().mockReturnValue({ run, execute, query }) } as unknown as DatabaseService;
    const repo = new MobileActivityQueueRepository(dbService);

    await repo.enqueue('com001', makeEvent('e-1', '2026-12-31T08:00:00Z'));
    expect(execute).toHaveBeenCalledTimes(1);
    expect(run).toHaveBeenCalledWith(expect.stringContaining('INSERT OR IGNORE INTO mobile_activity_queue'), expect.any(Array));

    const batch = await repo.dequeueBatch('com001', 50);
    expect(batch).toHaveLength(1);
    expect(batch[0].eventId).toBe('e-1');

    await repo.deleteByEventIds(['e-1']);
    expect(run).toHaveBeenCalledWith('DELETE FROM mobile_activity_queue WHERE event_id IN (?)', ['e-1']);
  });

  it('sacrifie la navigation et les erreurs avant les actions métier quand la file est pleine', async () => {
    const dbService = { getDb: vi.fn().mockReturnValue(null) } as unknown as DatabaseService;
    const repo = new MobileActivityQueueRepository(dbService);
    await repo.enqueue('com001', makeEvent('metier', '2026-12-31T06:00:00Z'));
    await repo.enqueue('com001', { ...makeEvent('ecran', '2026-12-31T06:01:00Z'), category: 'NAVIGATION' });
    for (let i = 0; i < MOBILE_ACTIVITY_QUEUE_MAX - 1; i++) {
      await repo.enqueue('com001', makeEvent(`m${i}`, '2026-12-31T07:00:00Z'));
    }

    const ids = (await repo.dequeueBatch('com001', MOBILE_ACTIVITY_QUEUE_MAX)).map((e) => e.eventId);
    expect(ids).toContain('metier');
    expect(ids).not.toContain('ecran');
  });
});
