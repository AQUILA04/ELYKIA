import { MigrationService } from './migration.service';
import { LoggerService } from './logger.service';

describe('MigrationService v30', () => {
    it('adds V2 columns and backfills contributionMonth, advanceToNextMonth and societyShareAmount', async () => {
        const executes: string[] = [];
        const db = {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;

        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(db, 29, 30);

        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_collections ADD COLUMN contributionMonth'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_collections ADD COLUMN societyShareAmount'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_collections ADD COLUMN advanceToNextMonth'))).toBe(true);
        expect(executes.some(sql => sql.includes("contributionMonth = substr(collectionDate, 1, 7) || '-01'"))).toBe(true);
        expect(executes.some(sql => sql.includes('advanceToNextMonth = 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('societyShareAmount = 0'))).toBe(true);
    });
});

describe('MigrationService v31', () => {
    it('adds needsDeliverSync on tontine_deliveries', async () => {
        const executes: string[] = [];
        const db = {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;

        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(db, 30, 31);

        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_deliveries ADD COLUMN needsDeliverSync'))).toBe(true);
    });
});

describe('MigrationService v32', () => {
    it('adds articles.state and backfills ENABLED', async () => {
        const executes: string[] = [];
        const db = {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;

        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(db, 31, 32);

        expect(executes.some(sql => sql.includes("ALTER TABLE articles ADD COLUMN state TEXT DEFAULT 'ENABLED'"))).toBe(true);
        expect(executes.some(sql => sql.includes("UPDATE articles SET state = 'ENABLED'"))).toBe(true);
    });
});

describe('MigrationService v43', () => {
    function fakeDb(executes: string[]) {
        return {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;
    }

    it('adds the migration columns on a device coming from main (v42)', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 42, 43);

        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN name TEXT'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN code TEXT'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN kind TEXT'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE articles ADD COLUMN warehouseOnHandQuantity INTEGER DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE articles ADD COLUMN warehouseReservedQuantity INTEGER DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE articles ADD COLUMN warehouseAvailableQuantity INTEGER DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE users ADD COLUMN agencyId INTEGER'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE users ADD COLUMN agencyName TEXT'))).toBe(true);
    });

    it('adds the main columns on a device coming from an earlier migration build (v41)', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 41, 43);

        expect(executes.some(sql => sql.includes('ALTER TABLE articles ADD COLUMN warehouseStock INTEGER'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_members ADD COLUMN societyShareOverride REAL'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS tontine_society_share_pending'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN societyShareAdjustmentMode TEXT'))).toBe(true);
    });
});
