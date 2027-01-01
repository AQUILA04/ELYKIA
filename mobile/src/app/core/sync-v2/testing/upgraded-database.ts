import { Capacitor } from '@capacitor/core';
import { vi } from 'vitest';
import { DatabaseService } from '../../services/database.service';
import { MigrationService } from '../../services/migration.service';
import { FinancialWriteGuardService } from '../../daily-consent/financial-write-guard.service';
import { SyncApplierService } from '../sync-applier.service';
import { SyncOutboxRepository } from '../sync-outbox.repository';
import { openNodeSqlite } from './node-sqlite-connection';

/** La base construite par l'application sur un SQLite réel : neuve, ou mise à jour depuis un dump. */
const log = { log: vi.fn(), error: vi.fn() } as any;

export async function initialise(
  platform: 'web' | 'android',
  before?: string,
  sqlite?: Parameters<typeof openNodeSqlite>[0]
) {
  const { db, connection } = openNodeSqlite(sqlite);
  if (before) {
    db.exec(before);
    db.exec('PRAGMA user_version = 46');
  }
  vi.spyOn(Capacitor, 'getPlatform').mockReturnValue(platform);
  // Cas le plus strict : commercial connecté, sans consentement du jour.
  const guard = new FinancialWriteGuardService(
    { get: () => ({ currentUser: { username: 'comm1' } }) } as any,
    { isConsentActiveForToday: () => false } as any
  );
  const database = new DatabaseService(log, new MigrationService(log), {} as any, guard);
  Object.assign(database as any, {
    preparePlatformForSqlite: async () => {},
    openOrCreateConnection: async () => connection
  });
  await database.initializeDatabaseOnce();
  const applier = new SyncApplierService(database, new SyncOutboxRepository(database));
  return { db, applier, database };
}

