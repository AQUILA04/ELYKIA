import { Injectable } from '@angular/core';
import { DatabaseService } from '../services/database.service';
import { MobileQueuedActivityEvent } from './mobile-activity-event.types';

export const MOBILE_ACTIVITY_QUEUE_MAX = 2000;

export const MOBILE_ACTIVITY_QUEUE_DDL = `
  CREATE TABLE IF NOT EXISTS mobile_activity_queue (
    event_id TEXT PRIMARY KEY,
    username TEXT,
    occurred_at TEXT NOT NULL,
    payload_json TEXT NOT NULL,
    created_at TEXT NOT NULL
  );
  CREATE INDEX IF NOT EXISTS idx_mobile_activity_queue_user_time
    ON mobile_activity_queue (username, occurred_at ASC);
`;

/** Catégories sacrifiées en premier quand la file est pleine : les actions métier passent avant. */
const EXPENDABLE_CATEGORIES: readonly string[] = ['NAVIGATION', 'ERROR'];
const EXPENDABLE_FIRST_SQL = EXPENDABLE_CATEGORIES
  .map((category) => `payload_json LIKE '%"category":"${category}"%'`)
  .join(' OR ');

interface MemoryEntry {
  eventId: string;
  username: string | null;
  occurredAt: string;
  event: MobileQueuedActivityEvent;
}

@Injectable({ providedIn: 'root' })
export class MobileActivityQueueRepository {
  private memoryBuffer: MemoryEntry[] = [];
  private tableReady = false;
  /** Sérialise toutes les opérations SQLite pour éviter tout SQLITE_BUSY ou course critique. */
  private sqliteChain: Promise<unknown> = Promise.resolve();

  constructor(private readonly databaseService: DatabaseService) {}

  enqueue(username: string | null, event: MobileQueuedActivityEvent): Promise<void> {
    return this.runSerialized(async () => {
      const db = this.databaseService.getDb();
      if (!db) {
        this.pushMemory(username, event);
        return;
      }

      try {
        await this.ensureTable(db);
        await this.drainMemoryIntoSqlite(db);
        await this.insertRow(db, username, event);
        await this.enforceCap(db);
      } catch {
        this.pushMemory(username, event);
      }
    });
  }

  /**
   * Lit le prochain lot chronologique autorisé pour l'utilisateur courant :
   * - Si connecté (username non nul) : événements de cet utilisateur + événements pré-auth (username IS NULL).
   * - Si non connecté (username nul) : uniquement les événements pré-auth (username IS NULL).
   */
  dequeueBatch(username: string | null, limit: number): Promise<MobileQueuedActivityEvent[]> {
    return this.runSerialized(async () => {
      const db = this.databaseService.getDb();
      if (!db) {
        return this.memoryBuffer
          .filter((e) => (username ? e.username === username || e.username === null : e.username === null))
          .sort((a, b) => a.occurredAt.localeCompare(b.occurredAt))
          .slice(0, limit)
          .map((e) => e.event);
      }

      try {
        await this.ensureTable(db);
        await this.drainMemoryIntoSqlite(db);

        const res = username
          ? await db.query(
              `SELECT payload_json FROM mobile_activity_queue
               WHERE username = ? OR username IS NULL
               ORDER BY occurred_at ASC
               LIMIT ?`,
              [username, limit],
            )
          : await db.query(
              `SELECT payload_json FROM mobile_activity_queue
               WHERE username IS NULL
               ORDER BY occurred_at ASC
               LIMIT ?`,
              [limit],
            );

        const rows = (res.values ?? []) as Array<{ payload_json?: string }>;
        const events: MobileQueuedActivityEvent[] = [];
        for (const row of rows) {
          if (!row.payload_json) {
            continue;
          }
          try {
            events.push(JSON.parse(row.payload_json) as MobileQueuedActivityEvent);
          } catch {
            // ignore corrupted row
          }
        }
        return events;
      } catch {
        return [];
      }
    });
  }

  deleteByEventIds(eventIds: string[]): Promise<void> {
    if (!eventIds.length) {
      return Promise.resolve();
    }
    return this.runSerialized(async () => {
      const idSet = new Set(eventIds);
      this.memoryBuffer = this.memoryBuffer.filter((e) => !idSet.has(e.eventId));

      const db = this.databaseService.getDb();
      if (!db) {
        return;
      }
      try {
        await this.ensureTable(db);
        const placeholders = eventIds.map(() => '?').join(',');
        await db.run(`DELETE FROM mobile_activity_queue WHERE event_id IN (${placeholders})`, eventIds);
      } catch {
        // ignore
      }
    });
  }

  countPending(username: string | null): Promise<number> {
    return this.runSerialized(async () => {
      const db = this.databaseService.getDb();
      if (!db) {
        return this.memoryBuffer.filter((e) =>
          username ? e.username === username || e.username === null : e.username === null,
        ).length;
      }
      try {
        await this.ensureTable(db);
        const res = username
          ? await db.query(
              `SELECT COUNT(*) AS cnt FROM mobile_activity_queue WHERE username = ? OR username IS NULL`,
              [username],
            )
          : await db.query(`SELECT COUNT(*) AS cnt FROM mobile_activity_queue WHERE username IS NULL`);
        const cnt = Number((res.values?.[0] as { cnt?: number } | undefined)?.cnt ?? 0);
        return cnt + this.memoryBuffer.length;
      } catch {
        return this.memoryBuffer.length;
      }
    });
  }

  private runSerialized<T>(fn: () => Promise<T>): Promise<T> {
    const next = this.sqliteChain.then(fn, fn);
    this.sqliteChain = next.then(
      () => undefined,
      () => undefined,
    );
    return next;
  }

  private pushMemory(username: string | null, event: MobileQueuedActivityEvent): void {
    this.memoryBuffer.push({
      eventId: event.eventId,
      username,
      occurredAt: event.occurredAt,
      event,
    });
    if (this.memoryBuffer.length > MOBILE_ACTIVITY_QUEUE_MAX) {
      const expendable = this.memoryBuffer.findIndex((e) => EXPENDABLE_CATEGORIES.includes(e.event.category));
      this.memoryBuffer.splice(Math.max(expendable, 0), 1);
    }
  }

  private async ensureTable(db: NonNullable<ReturnType<DatabaseService['getDb']>>): Promise<void> {
    if (this.tableReady) {
      return;
    }
    await db.execute(MOBILE_ACTIVITY_QUEUE_DDL);
    this.tableReady = true;
  }

  private async drainMemoryIntoSqlite(db: NonNullable<ReturnType<DatabaseService['getDb']>>): Promise<void> {
    if (this.memoryBuffer.length === 0) {
      return;
    }
    const pending = [...this.memoryBuffer];
    this.memoryBuffer = [];
    for (const item of pending) {
      await this.insertRow(db, item.username, item.event);
    }
  }

  private async insertRow(
    db: NonNullable<ReturnType<DatabaseService['getDb']>>,
    username: string | null,
    event: MobileQueuedActivityEvent,
  ): Promise<void> {
    await db.run(
      `INSERT OR IGNORE INTO mobile_activity_queue (event_id, username, occurred_at, payload_json, created_at)
       VALUES (?, ?, ?, ?, ?)`,
      [event.eventId, username, event.occurredAt, JSON.stringify(event), new Date().toISOString()],
    );
  }

  private async enforceCap(db: NonNullable<ReturnType<DatabaseService['getDb']>>): Promise<void> {
    const res = await db.query(`SELECT COUNT(*) AS cnt FROM mobile_activity_queue`);
    const cnt = Number((res.values?.[0] as { cnt?: number } | undefined)?.cnt ?? 0);
    if (cnt > MOBILE_ACTIVITY_QUEUE_MAX) {
      const toDrop = cnt - MOBILE_ACTIVITY_QUEUE_MAX;
      await db.run(
        `DELETE FROM mobile_activity_queue WHERE event_id IN (
           SELECT event_id FROM mobile_activity_queue
           ORDER BY CASE WHEN ${EXPENDABLE_FIRST_SQL} THEN 0 ELSE 1 END, occurred_at ASC
           LIMIT ?
         )`,
        [toDrop],
      );
    }
  }
}
