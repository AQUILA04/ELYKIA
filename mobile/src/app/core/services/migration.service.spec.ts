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

describe('MigrationService v59 payroll after G10 v58', () => {
    function fakeDb(executes: string[]) {
        return {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;
    }

    it('applies the payroll schema on a phone already at v58 without replaying a v57 hole', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 58, 59);

        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE payroll_active_scale_copy ADD COLUMN overrideRate REAL'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE payroll_active_scale_copy ADD COLUMN overrideFlat REAL'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE payroll_payslip_copy ADD COLUMN pdfPath TEXT'))).toBe(true);
        expect(executes.some(sql => sql.includes('uq_payroll_daily_earning_copy_user_date'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS tontine_article_prices'))).toBe(false);
    });

    it('walks the v57 hole then v58 then v59 when the phone is still at v56', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 56, 59);

        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS tontine_article_prices'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS tontine_collection_cancel_requests'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE payroll_payslip_copy ADD COLUMN pdfPath TEXT'))).toBe(true);
    });

    it('does not apply the payroll schema when the runner stops at v58', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 56, 58);

        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS tontine_article_prices'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy'))).toBe(false);
        expect(executes.some(sql => sql.includes('overrideRate'))).toBe(false);
    });
});

describe('MigrationService v60 membership fee after G4 v59', () => {
    function fakeDb(executes: string[]) {
        return {
            query: async () => ({ values: [] }),
            execute: async (sql: string) => {
                executes.push(sql);
            }
        } as any;
    }

    it('applies the membership fee columns on a phone already at v59 without replaying payroll', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 59, 60);

        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN membershipFeeStaff REAL DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN membershipFeeCustomerSpace REAL DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_members ADD COLUMN membershipFeeAmount REAL DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_members ADD COLUMN membershipFeeSource TEXT'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE finance_day_sheet_local ADD COLUMN tontineMembershipFeeAmount REAL NOT NULL DEFAULT 0'))).toBe(true);
        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy'))).toBe(false);
    });

    it('walks v59 then v60 when the phone is still at v58', async () => {
        const executes: string[] = [];
        const service = new MigrationService({ log: () => undefined } as unknown as LoggerService);
        await service.runMigrations(fakeDb(executes), 58, 60);

        expect(executes.some(sql => sql.includes('CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy'))).toBe(true);
        expect(executes.some(sql => sql.includes('ALTER TABLE tontine_sessions ADD COLUMN membershipFeeStaff REAL DEFAULT 0'))).toBe(true);
    });
});
