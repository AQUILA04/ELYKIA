import { Injectable } from '@angular/core';
import { SQLiteDBConnection } from '@capacitor-community/sqlite';
import { LoggerService } from './logger.service';
import { runMigrateToV53SyncV2 } from '../sync-v2/sync-v2-sqlite.schema';
import { repairPendingLocalUids } from '../sync-v2/repair-local-uids';
import { MOBILE_ACTIVITY_QUEUE_DDL } from '../telemetry/mobile-activity-queue.repository';

@Injectable({
  providedIn: 'root'
})
export class MigrationService {

  constructor(private log: LoggerService) { }

  /** Vérifie si une colonne existe déjà (évite les erreurs après createTables). */
  private async columnExists(
    db: SQLiteDBConnection,
    tableName: string,
    columnName: string
  ): Promise<boolean> {
    const result = await db.query(`PRAGMA table_info(${tableName})`);
    const rows = result.values ?? [];
    return rows.some((row: Record<string, unknown>) => row['name'] === columnName);
  }

  /** Ajoute une colonne uniquement si elle n'existe pas encore. */
  private async addColumnIfNotExists(
    db: SQLiteDBConnection,
    tableName: string,
    columnName: string,
    columnDefinition: string
  ): Promise<void> {
    if (await this.columnExists(db, tableName, columnName)) {
      this.log.log(`Column ${tableName}.${columnName} already exists, skipping.`);
      return;
    }
    await db.execute(`ALTER TABLE ${tableName} ADD COLUMN ${columnName} ${columnDefinition}`);
  }

  async runMigrations(db: SQLiteDBConnection, fromVersion: number, toVersion: number): Promise<void> {
    this.log.log(`Running migrations from version ${fromVersion} to ${toVersion}`);
    try {
      for (let version = fromVersion + 1; version <= toVersion; version++) {
        this.log.log(`Applying migration for version ${version}`);
        await this.applyMigration(db, version);
        this.log.log(`Successfully applied migration for version ${version}`);
      }
    } catch (error) {
      this.log.log(`Error running migrations: ${error}`);
      console.error('Error running migrations', error);
      // Re-throw the error to stop the database initialization if a migration fails
      throw error;
    }
  }

  private async applyMigration(db: SQLiteDBConnection, version: number): Promise<void> {
    switch (version) {
      case 3:
        await this.migrateToV3(db);
        break;
      case 4:
        await this.migrateToV4(db);
        break;
      case 5:
        await this.migrateToV5(db);
        break;
      case 6:
        await this.migrateToV6(db);
        break;
      case 7:
        await this.migrateToV7(db);
        break;
      case 8:
        await this.migrateToV8(db);
        break;
      case 9:
        await this.migrateToV9(db);
        break;
      case 10:
        // Version 10 was skipped/empty in previous deployments
        this.log.log('Migration v10 is empty/skipped.');
        break;
      case 11:
        await this.migrateToV11(db);
        break;
      case 12:
        await this.migrateToV12(db);
        break;
      case 13:
        await this.migrateToV13(db);
        break;
      case 14:
        await this.migrateToV14(db);
        break;
      case 15:
        // Version 15 was handled by createTables (new table tontine_member_amount_history)
        this.log.log('Migration v15 is handled by createTables.');
        break;
      case 16:
        await this.migrateToV16(db);
        break;
      case 17:
        // Version 17 was handled by createTables (thumbnail columns)
        this.log.log('Migration v17 is handled by createTables.');
        break;
      case 18:
        await this.migrateToV18(db);
        break;
      case 19:
        await this.migrateToV19(db);
        break;
      case 20:
        await this.migrateToV20(db);
        break;
      case 21:
        await this.migrateToV21(db);
        break;
      case 22:
        await this.migrateToV22(db);
        break;
      case 23:
        await this.migrateToV23(db);
        break;
      case 24:
        await this.migrateToV24(db);
        break;
      case 25:
        await this.migrateToV25(db);
        break;
      case 26:
        await this.migrateToV26(db);
        break;
      case 27:
        await this.migrateToV27(db);
        break;
      case 28:
        await this.migrateToV28(db);
        break;
      case 29:
        await this.migrateToV29(db);
        break;
      case 30:
        await this.migrateToV30(db);
        break;
      case 31:
        await this.migrateToV31(db);
        break;
      case 32:
        await this.migrateToV32(db);
        break;
      case 33:
        await this.migrateToV33(db);
        break;
      case 34:
        await this.migrateToV34(db);
        break;
      case 35:
        await this.migrateToV35(db);
        break;
      case 36:
        await this.migrateToV36(db);
        break;
      case 37:
        await this.migrateToV37(db);
        break;
      case 38:
        await this.migrateToV38(db);
        break;
      case 39:
        await this.migrateToV39(db);
        break;
      case 40:
        await this.migrateToV40(db);
        break;
      case 41:
        await this.migrateToV41(db);
        break;
      case 42:
        await this.migrateToV42(db);
        break;
      case 43:
        await this.migrateToV43(db);
        break;
      case 44:
        await this.migrateToV44(db);
        break;
      case 45:
        await this.migrateToV45(db);
        break;
      case 46:
        await this.migrateToV46(db);
        break;
      case 47:
        await this.migrateToV47(db);
        break;
      case 48:
        await this.migrateToV48(db);
        break;
      case 49:
        await this.migrateToV49(db);
        break;
      case 50:
        await this.migrateToV50(db);
        break;
      case 51:
        await this.migrateToV51(db);
        break;
      case 52:
        await this.migrateToV52(db);
        break;
      case 53:
        await this.migrateToV53(db);
        break;
      case 54:
        await this.migrateToV54(db);
        break;
      case 55:
        await this.migrateToV55(db);
        break;
      case 56:
        await this.migrateToV56(db);
        break;
      case 57:
        // Trou volontaire : G10 a livré v58 sans rejouer v57.
        break;
      case 58:
        await this.migrateToV58(db);
        break;
      case 59:
        await this.migrateToV59(db);
        break;
      case 60:
        await this.migrateToV60(db);
        break;
      case 61:
        await this.migrateToV61(db);
        break;
      case 66:
        await this.migrateToV66(db);
        break;
      case 69:
        await this.migrateToV69(db);
        break;
      case 70:
        await this.migrateToV70(db);
        break;
      case 71:
        await this.migrateToV71(db);
        break;
      case 72:
        await this.migrateToV72(db);
        break;
      case 73:
        await this.migrateToV73(db);
        break;
      case 74:
        await this.migrateToV74(db);
        break;
case 75:
        await this.migrateToV75(db);
        break;
      default:
        console.log(`No migration needed for version ${version}`);
    }
  }

  /* methods restored */

  private async migrateToV3(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Executing migration to v3: Adding updatedPhoto column to clients table.');
      await db.execute("ALTER TABLE clients ADD COLUMN updatedPhoto BOOLEAN DEFAULT 0;");
      this.log.log('Migration to v3 successful.');
    } catch (error: any) {
      if ((error.message && error.message.toLowerCase().includes('duplicate column')) || (error.toString && error.toString().toLowerCase().includes('duplicate column'))) {
        this.log.log('Migration to v3 already applied: updatedPhoto column exists.');
      } else {
        this.log.log(`Error in migration v3: ${error}`);
        console.error('Error in migration v3', error);
        throw error;
      }
    }
  }

  private async migrateToV4(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Executing migration to v4: Creating orders and order_items tables.');

      await db.execute(`
        CREATE TABLE IF NOT EXISTS orders (
          id TEXT PRIMARY KEY,
          reference TEXT NOT NULL,
          totalAmount REAL NOT NULL,
          advance REAL DEFAULT 0,
          remainingAmount REAL,
          dailyPayment REAL DEFAULT 0,
          startDate TEXT NOT NULL,
          endDate TEXT,
          status TEXT NOT NULL,
          clientId TEXT NOT NULL,
          commercialId TEXT NOT NULL,
          isLocal BOOLEAN DEFAULT 1,
          isSync BOOLEAN DEFAULT 0,
          syncDate TEXT,
          createdAt TEXT NOT NULL,
          syncHash TEXT,
          articleCount INTEGER DEFAULT 0,
          FOREIGN KEY (clientId) REFERENCES clients(id)
        );
      `);

      await db.execute(`
        CREATE TABLE IF NOT EXISTS order_items (
          id TEXT PRIMARY KEY,
          orderId TEXT NOT NULL,
          articleId TEXT NOT NULL,
          quantity INTEGER NOT NULL,
          unitPrice REAL NOT NULL,
          totalPrice REAL NOT NULL,
          articleName TEXT,
          FOREIGN KEY (orderId) REFERENCES orders(id),
          FOREIGN KEY (articleId) REFERENCES articles(id)
        );
      `);

      await db.execute(`CREATE INDEX IF NOT EXISTS idx_orders_clientId ON orders(clientId);`);
      await db.execute(`CREATE INDEX IF NOT EXISTS idx_orders_commercialId ON orders(commercialId);`);
      await db.execute(`CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);`);
      await db.execute(`CREATE INDEX IF NOT EXISTS idx_order_items_orderId ON order_items(orderId);`);
      await db.execute(`CREATE INDEX IF NOT EXISTS idx_order_items_articleId ON order_items(articleId);`);

      this.log.log('Migration to v4 successful: Orders tables created.');
    } catch (error) {
      this.log.log(`Error in migration v4: ${error}`);
      console.error('Error in migration v4', error);
      throw error;
    }
  }

  private async migrateToV5(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Executing migration to v5: Adding photo URL columns to clients table.');

      await db.execute("ALTER TABLE clients ADD COLUMN profilPhotoUrl TEXT;");
      await db.execute("ALTER TABLE clients ADD COLUMN cardPhotoUrl TEXT;");
      await db.execute("ALTER TABLE clients ADD COLUMN updatedPhotoUrl BOOLEAN DEFAULT 0;");

      this.log.log('Migration to v5 successful: Photo URL columns added to clients table.');
    } catch (error: any) {
      if ((error.message && error.message.toLowerCase().includes('duplicate column')) || (error.toString && error.toString().toLowerCase().includes('duplicate column'))) {
        this.log.log('Migration to v5 already applied: photo URL columns exist.');
      } else {
        this.log.log(`Error in migration v5: ${error}`);
        console.error('Error in migration v5', error);
        throw error;
      }
    }
  }

  private async migrateToV6(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Executing migration to v6: Creating Tontine tables.');

      const createTables = `
        CREATE TABLE IF NOT EXISTS tontine_sessions (
            id TEXT PRIMARY KEY,
            year INTEGER,
            startDate TEXT,
            endDate TEXT,
            status TEXT,
            memberCount INTEGER,
            totalCollected REAL,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT
        );

        CREATE TABLE IF NOT EXISTS tontine_members (
            id TEXT PRIMARY KEY,
            tontineSessionId TEXT,
            clientId TEXT,
            commercialUsername TEXT,
            totalContribution REAL DEFAULT 0,
            deliveryStatus TEXT,
            registrationDate TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            FOREIGN KEY(tontineSessionId) REFERENCES tontine_sessions(id),
            FOREIGN KEY(clientId) REFERENCES clients(id)
        );

        CREATE TABLE IF NOT EXISTS tontine_collections (
            id TEXT PRIMARY KEY,
            tontineMemberId TEXT,
            amount REAL,
            collectionDate TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            FOREIGN KEY(tontineMemberId) REFERENCES tontine_members(id)
        );

        CREATE TABLE IF NOT EXISTS tontine_deliveries (
            id TEXT PRIMARY KEY,
            tontineMemberId TEXT,
            commercialUsername TEXT,
            requestDate TEXT,
            deliveryDate TEXT,
            totalAmount REAL,
            status TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            FOREIGN KEY(tontineMemberId) REFERENCES tontine_members(id)
        );

        CREATE TABLE IF NOT EXISTS tontine_delivery_items (
            id TEXT PRIMARY KEY,
            tontineDeliveryId TEXT,
            articleId TEXT,
            quantity INTEGER,
            unitPrice REAL,
            totalPrice REAL,
            FOREIGN KEY(tontineDeliveryId) REFERENCES tontine_deliveries(id),
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );
      `;

      await db.execute(createTables);
      this.log.log('Migration to v6 successful: Tontine tables created.');

    } catch (error) {
      this.log.log(`Error in migration v6: ${error}`);
      console.error('Error in migration v6', error);
      throw error;
    }
  }

  private async migrateToV7(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v7: Adding commercialUsername to tontine_collections...');

      await this.addColumnIfNotExists(db, 'tontine_collections', 'commercialUsername', 'TEXT');
      this.log.log('Migration to v7 successful: commercialUsername added to tontine_collections.');

    } catch (error) {
      this.log.log(`Error in migration v7: ${error}`);
      console.error('Error in migration v7', error);
      throw error;
    }
  }

  private async migrateToV8(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v8: Creating indexes for Tontine tables...');

      const createIndexes = `
        CREATE INDEX IF NOT EXISTS idx_tontine_members_sessionId ON tontine_members(tontineSessionId);
        CREATE INDEX IF NOT EXISTS idx_tontine_members_commercial ON tontine_members(commercialUsername);
        CREATE INDEX IF NOT EXISTS idx_tontine_members_clientId ON tontine_members(clientId);
        CREATE INDEX IF NOT EXISTS idx_tontine_collections_memberId ON tontine_collections(tontineMemberId);
        CREATE INDEX IF NOT EXISTS idx_tontine_collections_commercial ON tontine_collections(commercialUsername);
        CREATE INDEX IF NOT EXISTS idx_tontine_collections_date ON tontine_collections(collectionDate);
        CREATE INDEX IF NOT EXISTS idx_tontine_collections_commercial_date ON tontine_collections(commercialUsername, collectionDate);
        CREATE INDEX IF NOT EXISTS idx_tontine_deliveries_memberId ON tontine_deliveries(tontineMemberId);
        CREATE INDEX IF NOT EXISTS idx_tontine_deliveries_commercial ON tontine_deliveries(commercialUsername);
        CREATE INDEX IF NOT EXISTS idx_tontine_deliveries_status ON tontine_deliveries(status);
        CREATE INDEX IF NOT EXISTS idx_tontine_delivery_items_deliveryId ON tontine_delivery_items(tontineDeliveryId);
        CREATE INDEX IF NOT EXISTS idx_tontine_delivery_items_articleId ON tontine_delivery_items(articleId);
      `;

      await db.execute(createIndexes);
      this.log.log('Migration to v8 successful: Tontine indexes created.');

    } catch (error) {
      this.log.log(`Error in migration v8: ${error}`);
      console.error('Error in migration v8', error);
      throw error;
    }
  }

  private async migrateToV9(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v9: Adding frequency, amount, and notes to tontine_members...');

      await db.execute("ALTER TABLE tontine_members ADD COLUMN frequency TEXT;");
      await db.execute("ALTER TABLE tontine_members ADD COLUMN amount REAL;");
      await db.execute("ALTER TABLE tontine_members ADD COLUMN notes TEXT;");

      this.log.log('Migration to v9 successful.');

    } catch (error: any) {
      if ((error.message && error.message.toLowerCase().includes('duplicate column')) || (error.toString && error.toString().toLowerCase().includes('duplicate column'))) {
        this.log.log('Migration to v9 already applied.');
      } else {
        this.log.log(`Error in migration v9: ${error}`);
        console.error('Error in migration v9', error);
        throw error;
      }
    }
  }

  private async migrateToV11(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v11: Adding tontineCollector to clients...');

      await db.execute("ALTER TABLE clients ADD COLUMN tontineCollector TEXT;");
      await db.execute("CREATE INDEX IF NOT EXISTS idx_clients_tontineCollector ON clients(tontineCollector);");

      this.log.log('Migration to v11 successful.');

    } catch (error: any) {
      if ((error.message && error.message.toLowerCase().includes('duplicate column')) || (error.toString && error.toString().toLowerCase().includes('duplicate column'))) {
        this.log.log('Migration to v11 already applied.');
      } else {
        this.log.log(`Error in migration v11: ${error}`);
        console.error('Error in migration v11', error);
        throw error;
      }
    }
  }

  private async migrateToV12(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v12: Adding syncHash to recoveries and distribution_items...');

      // Add syncHash to recoveries
      try {
        await db.execute("ALTER TABLE recoveries ADD COLUMN syncHash TEXT;");
      } catch (e: any) {
        if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
          throw e;
        }
      }

      // Add syncHash to distribution_items
      try {
        await db.execute("ALTER TABLE distribution_items ADD COLUMN syncHash TEXT;");
      } catch (e: any) {
        if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
          throw e;
        }
      }

      this.log.log('Migration to v12 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v12: ${error}`);
      console.error('Error in migration v12', error);
      throw error;
    }
  }

  private async migrateToV13(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v13: Creating indexes for distributions table...');

      await db.execute("CREATE INDEX IF NOT EXISTS idx_distributions_clientId ON distributions(clientId);");
      await db.execute("CREATE INDEX IF NOT EXISTS idx_distributions_commercialId ON distributions(commercialId);");
      await db.execute("CREATE INDEX IF NOT EXISTS idx_distributions_status ON distributions(status);");

      this.log.log('Migration to v13 successful.');
    } catch (error) {
      this.log.log(`Error in migration v13: ${error}`);
      console.error('Error in migration v13', error);
      throw error;
    }
  }

  private async migrateToV14(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v14: Adding updateScope to tontine_members...');

      await db.execute("ALTER TABLE tontine_members ADD COLUMN updateScope TEXT;");

      this.log.log('Migration to v14 successful.');
    } catch (error: any) {
      if ((error.message && error.message.toLowerCase().includes('duplicate column')) || (error.toString && error.toString().toLowerCase().includes('duplicate column'))) {
        this.log.log('Migration to v14 already applied.');
      } else {
        this.log.log(`Error in migration v14: ${error}`);
        console.error('Error in migration v14', error);
        throw error;
      }
    }
  }

  private async migrateToV16(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v16: Adding commercialUsername to accounts and transactions...');

      try {
        await db.execute("ALTER TABLE accounts ADD COLUMN commercialUsername TEXT;");
      } catch (e: any) {
        if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
          throw e;
        }
      }

      try {
        await db.execute("ALTER TABLE transactions ADD COLUMN commercialUsername TEXT;");
      } catch (e: any) {
        if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
          throw e;
        }
      }

      this.log.log('Migration to v16 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v16: ${error}`);
      console.error('Error in migration v16', error);
      throw error;
    }
  }

  private async migrateToV18(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v18: Adding UNIQUE indexes on clients.phone and clients.cardID...');

      try {
        await db.execute('CREATE UNIQUE INDEX IF NOT EXISTS idx_clients_phone ON clients(phone);');
      } catch (e: any) {
        // L'index peut déjà exister ou il peut y avoir des doublons existants.
        // On log l'erreur mais on ne bloque pas la migration.
        this.log.log(`Migration v18: Could not create idx_clients_phone: ${e?.message ?? e}`);
        console.warn('Migration v18: Could not create idx_clients_phone', e);
      }

      try {
        await db.execute('CREATE UNIQUE INDEX IF NOT EXISTS idx_clients_cardID ON clients(cardID);');
      } catch (e: any) {
        this.log.log(`Migration v18: Could not create idx_clients_cardID: ${e?.message ?? e}`);
        console.warn('Migration v18: Could not create idx_clients_cardID', e);
      }

      this.log.log('Migration to v18 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v18: ${error}`);
      console.error('Error in migration v18', error);
      throw error;
    }
  }

  private async migrateToV19(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v19: Creating commercial_stock_snapshot table...');
      await db.execute(`
        CREATE TABLE IF NOT EXISTS commercial_stock_snapshot (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            commercialUsername TEXT NOT NULL UNIQUE,
            stockAtInit REAL NOT NULL DEFAULT 0,
            localSalesTotal REAL NOT NULL DEFAULT 0,
            initDate TEXT NOT NULL,
            updatedAt TEXT NOT NULL
        );
      `);
      this.log.log('Migration to v19 successful: commercial_stock_snapshot table created.');
    } catch (error: any) {
      this.log.log(`Error in migration v19: ${error}`);
      console.error('Error in migration v19', error);
      // Table creation is idempotent (IF NOT EXISTS), so we can safely ignore errors
      // for existing databases but still log them
      console.warn('Migration v19: table may already exist, continuing...');
    }
  }

  private async migrateToV20(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v20: Adding unitPrice to commercial_stock_items...');
      await db.execute("ALTER TABLE commercial_stock_items ADD COLUMN unitPrice REAL DEFAULT 0;");
      this.log.log('Migration to v20 successful.');
    } catch (error: any) {
      // Ignore if duplicate column
      this.log.log(`Migration v20: ${error}`);
    }
  }

  private async migrateToV21(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v21: Adding notes to tontine_collections...');
      await db.execute("ALTER TABLE tontine_collections ADD COLUMN notes TEXT;");
      this.log.log('Migration to v21 successful.');
    } catch (error: any) {
      // Ignore if duplicate column
      this.log.log(`Migration v21: ${error}`);
    }
  }

  private async migrateToV22(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v22: Creating client_reliquats and modifying recoveries...');
      
      await db.execute(`
        CREATE TABLE IF NOT EXISTS client_reliquats (
            id TEXT PRIMARY KEY,
            clientId TEXT NOT NULL,
            commercialId TEXT NOT NULL,
            totalAmount REAL NOT NULL DEFAULT 0,
            lastRecoveryId TEXT,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL,
            lastAccountedDate TEXT,
            isSync INTEGER DEFAULT 0,
            syncDate TEXT,
            FOREIGN KEY(clientId) REFERENCES clients(id)
        );
      `);
      await db.execute("CREATE INDEX IF NOT EXISTS idx_client_reliquats_clientId ON client_reliquats(clientId);");
      await db.execute("CREATE INDEX IF NOT EXISTS idx_client_reliquats_commercialId ON client_reliquats(commercialId);");

      try {
        await db.execute("ALTER TABLE recoveries ADD COLUMN reliquatGeneratedAmount REAL DEFAULT 0;");
      } catch (e: any) {
         if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
            throw e;
         }
      }

      try {
        await db.execute("ALTER TABLE recoveries ADD COLUMN reliquatUsedAmount REAL DEFAULT 0;");
      } catch (e: any) {
         if (!((e.message && e.message.toLowerCase().includes('duplicate column')) || (e.toString && e.toString().toLowerCase().includes('duplicate column')))) {
            throw e;
         }
      }

      this.log.log('Migration to v22 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v22: ${error}`);
      console.error('Error in migration v22', error);
      throw error;
    }
  }

  private async migrateToV23(db: SQLiteDBConnection): Promise<void> {
    try {
      await db.execute(`
        CREATE TABLE IF NOT EXISTS local_data_cleanup_history (
            id TEXT PRIMARY KEY,
            batchId TEXT NOT NULL,
            commercialUsername TEXT NOT NULL,
            actionDate TEXT NOT NULL,
            performedAt TEXT NOT NULL,
            entityType TEXT NOT NULL,
            entityId TEXT NOT NULL,
            entityLabel TEXT NOT NULL,
            entitySubtitle TEXT,
            amount REAL,
            entityCreatedAt TEXT,
            triggerAction TEXT NOT NULL
        );
      `);
      await db.execute(`
        CREATE INDEX IF NOT EXISTS idx_cleanup_history_commercial_date
        ON local_data_cleanup_history(commercialUsername, actionDate);
      `);
      await db.execute(`
        CREATE INDEX IF NOT EXISTS idx_cleanup_history_batch
        ON local_data_cleanup_history(batchId);
      `);
      this.log.log('Migration to v23 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v23: ${error}`);
      console.error('Error in migration v23', error);
      throw error;
    }
  }

  private async migrateToV24(db: SQLiteDBConnection): Promise<void> {
    try {
      await db.execute(`
        CREATE TABLE IF NOT EXISTS sync_consent_history (
            id TEXT PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            actionDate TEXT NOT NULL,
            consentedAt TEXT NOT NULL,
            challengeCode TEXT NOT NULL,
            challengeEntered TEXT NOT NULL,
            consentMessageVersion TEXT NOT NULL
        );
      `);
      await db.execute(`
        CREATE INDEX IF NOT EXISTS idx_sync_consent_commercial_date
        ON sync_consent_history(commercialUsername, actionDate);
      `);
      await db.execute(`
        CREATE INDEX IF NOT EXISTS idx_sync_consent_consented_at
        ON sync_consent_history(consentedAt);
      `);
      this.log.log('Migration to v24 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v24: ${error}`);
      console.error('Error in migration v24', error);
      throw error;
    }
  }

  private async migrateToV25(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v25: daily_consent_history + operationConsentCode/confirmedAmount columns.');

      await db.execute(`
        CREATE TABLE IF NOT EXISTS daily_consent_history (
            id TEXT PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            actionDate TEXT NOT NULL,
            consentedAt TEXT NOT NULL,
            challengeCode TEXT NOT NULL,
            challengeEntered TEXT NOT NULL,
            consentMessageVersion TEXT NOT NULL
        );
      `);
      await db.execute(`
        CREATE INDEX IF NOT EXISTS idx_daily_consent_commercial_date
        ON daily_consent_history(commercialUsername, actionDate);
      `);

      const alterStatements: string[] = [
        'ALTER TABLE distributions ADD COLUMN operationConsentCode TEXT',
        'ALTER TABLE distributions ADD COLUMN confirmedAmount REAL',
        'ALTER TABLE recoveries ADD COLUMN operationConsentCode TEXT',
        'ALTER TABLE recoveries ADD COLUMN confirmedAmount REAL',
        'ALTER TABLE orders ADD COLUMN operationConsentCode TEXT',
        'ALTER TABLE orders ADD COLUMN confirmedAmount REAL',
        'ALTER TABLE tontine_members ADD COLUMN operationConsentCode TEXT',
        'ALTER TABLE tontine_collections ADD COLUMN operationConsentCode TEXT',
        'ALTER TABLE tontine_collections ADD COLUMN confirmedAmount REAL',
        'ALTER TABLE tontine_deliveries ADD COLUMN operationConsentCode TEXT',
      ];

      for (const stmt of alterStatements) {
        const match = stmt.match(/^ALTER TABLE (\w+) ADD COLUMN (\w+) (.+)$/i);
        if (match) {
          const [, table, column, definition] = match;
          await this.addColumnIfNotExists(db, table, column, definition);
        } else {
          await db.execute(stmt);
        }
      }

      this.log.log('Migration to v25 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v25: ${error}`);
      console.error('Error in migration v25', error);
      throw error;
    }
  }

  private async migrateToV26(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v26: Adding reference to tontine_deliveries...');
      await this.addColumnIfNotExists(db, 'tontine_deliveries', 'reference', 'TEXT');
      this.log.log('Migration to v26 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v26: ${error}`);
      console.error('Error in migration v26', error);
      throw error;
    }
  }

  private async migrateToV27(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v27: Adding updatedInfo to clients...');
      await this.addColumnIfNotExists(db, 'clients', 'updatedInfo', 'BOOLEAN DEFAULT 0');
      this.log.log('Migration to v27 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v27: ${error}`);
      console.error('Error in migration v27', error);
      throw error;
    }
  }

  private async migrateToV28(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v28: dual credit authorization fields...');
      await this.addColumnIfNotExists(db, 'clients', 'businessCreditInProgress', 'BOOLEAN DEFAULT 0');
      await this.addColumnIfNotExists(db, 'clients', 'businessCreditAuthorized', 'BOOLEAN DEFAULT 0');
      await this.addColumnIfNotExists(db, 'clients', 'businessCreditAuthorizedBy', 'TEXT');
      await this.addColumnIfNotExists(db, 'clients', 'businessCreditAuthorizedAt', 'TEXT');
      await this.addColumnIfNotExists(db, 'distributions', 'creditPurpose', "TEXT DEFAULT 'PERSONAL'");
      this.log.log('Migration to v28 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v28: ${error}`);
      console.error('Error in migration v28', error);
      throw error;
    }
  }

  /**
   * Rebuild client_reliquats without FOREIGN KEY(clientId) so client purge/re-init
   * during daily initialization no longer fails with SQLITE 787.
   */
  private async migrateToV29(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v29: rebuild client_reliquats without FK(clientId)...');
      await db.execute('PRAGMA foreign_keys = OFF;', false);
      await db.execute(`
        CREATE TABLE IF NOT EXISTS client_reliquats_v29 (
            id TEXT PRIMARY KEY,
            clientId TEXT NOT NULL,
            commercialId TEXT NOT NULL,
            totalAmount REAL NOT NULL DEFAULT 0,
            lastRecoveryId TEXT,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL,
            lastAccountedDate TEXT,
            isSync INTEGER DEFAULT 0,
            syncDate TEXT
        );
      `);
      await db.execute(`
        INSERT OR IGNORE INTO client_reliquats_v29
          (id, clientId, commercialId, totalAmount, lastRecoveryId, createdAt, updatedAt, lastAccountedDate, isSync, syncDate)
        SELECT id, clientId, commercialId, totalAmount, lastRecoveryId, createdAt, updatedAt, lastAccountedDate, isSync, syncDate
        FROM client_reliquats;
      `);
      await db.execute('DROP TABLE IF EXISTS client_reliquats;');
      await db.execute('ALTER TABLE client_reliquats_v29 RENAME TO client_reliquats;');
      await db.execute('CREATE INDEX IF NOT EXISTS idx_client_reliquats_clientId ON client_reliquats(clientId);');
      await db.execute('CREATE INDEX IF NOT EXISTS idx_client_reliquats_commercialId ON client_reliquats(commercialId);');
      await db.execute('PRAGMA foreign_keys = ON;', false);
      this.log.log('Migration to v29 successful.');
    } catch (error: any) {
      try {
        await db.execute('PRAGMA foreign_keys = ON;', false);
      } catch {
        // ignore
      }
      this.log.log(`Error in migration v29: ${error}`);
      console.error('Error in migration v29', error);
      throw error;
    }
  }

  /**
   * Tontine V2 allocation fields on members and collections, with backfill of contributionMonth.
   */
  private async migrateToV30(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v30: tontine V2 allocation columns...');
      await this.addColumnIfNotExists(db, 'tontine_members', 'societyShare', 'REAL DEFAULT 0');
      await this.addColumnIfNotExists(db, 'tontine_members', 'availableContribution', 'REAL DEFAULT 0');
      await this.addColumnIfNotExists(db, 'tontine_members', 'validatedMonths', 'INTEGER DEFAULT 0');
      await this.addColumnIfNotExists(db, 'tontine_members', 'currentMonthDays', 'INTEGER DEFAULT 0');
      await this.addColumnIfNotExists(db, 'tontine_collections', 'societyShareAmount', 'REAL DEFAULT 0');
      await this.addColumnIfNotExists(db, 'tontine_collections', 'contributionMonth', 'TEXT');
      await this.addColumnIfNotExists(db, 'tontine_collections', 'advanceToNextMonth', 'BOOLEAN DEFAULT 0');

      await db.execute(`
        UPDATE tontine_collections
        SET contributionMonth = substr(collectionDate, 1, 7) || '-01'
        WHERE (contributionMonth IS NULL OR contributionMonth = '')
          AND collectionDate IS NOT NULL
          AND length(collectionDate) >= 7
      `);
      await db.execute(`
        UPDATE tontine_collections
        SET advanceToNextMonth = 0
        WHERE advanceToNextMonth IS NULL
      `);
      await db.execute(`
        UPDATE tontine_collections
        SET societyShareAmount = 0
        WHERE societyShareAmount IS NULL
      `);

      this.log.log('Migration to v30 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v30: ${error}`);
      console.error('Error in migration v30', error);
      throw error;
    }
  }

  /**
   * Flag local pour synchroniser PATCH /deliver après une commande déjà syncée.
   */
  private async migrateToV31(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v31: tontine_deliveries.needsDeliverSync...');
      await this.addColumnIfNotExists(db, 'tontine_deliveries', 'needsDeliverSync', 'BOOLEAN DEFAULT 0');
      this.log.log('Migration to v31 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v31: ${error}`);
      console.error('Error in migration v31', error);
      throw error;
    }
  }

  /**
   * Colonne state sur articles pour filtrer le Catalogue (ENABLED) tout en
   * conservant les DISABLED en local (références distributions).
   */
  private async migrateToV32(db: SQLiteDBConnection): Promise<void> {
    try {
      this.log.log('Running migration to v32: articles.state...');
      await this.addColumnIfNotExists(db, 'articles', 'state', "TEXT DEFAULT 'ENABLED'");
      await db.execute(`UPDATE articles SET state = 'ENABLED' WHERE state IS NULL OR state = ''`);
      this.log.log('Migration to v32 successful.');
    } catch (error: any) {
      this.log.log(`Error in migration v32: ${error}`);
      console.error('Error in migration v32', error);
      throw error;
    }
  }

  private async migrateToV33(db: SQLiteDBConnection): Promise<void> {
    try {
      await this.log.log('Running migration to v33: distributions carnet verification...');
      await this.addColumnIfNotExists(db, 'distributions', 'carnetVerified', 'BOOLEAN DEFAULT 0');
      await this.addColumnIfNotExists(db, 'distributions', 'carnetVerifiedAt', 'TEXT');
      await this.addColumnIfNotExists(db, 'distributions', 'carnetVerifiedBy', 'TEXT');
      await this.log.log('Migration to v33 successful.');
    } catch (error: any) {
      await this.log.log(`Error in migration v33: ${error}`);
      console.error('Error in migration v33', error);
      throw error;
    }
  }

  /**
   * Prix catalogue (sellingPrice) pour commander une livraison tontine
   * sans stock tontine commercial préalable.
   */
  private async migrateToV34(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(
      db,
      'v34',
      'articles',
      'sellingPrice',
      'REAL DEFAULT 0'
    );
  }

  private async migrateToV35(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v35', 'clients', 'adhesionsJson', 'TEXT');
  }

  private async migrateToV36(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v36: former portfolio tables...');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS former_tontine_member (
        id TEXT PRIMARY KEY,
        memberId INTEGER NOT NULL,
        sessionYear INTEGER,
        clientCode TEXT,
        firstname TEXT,
        lastname TEXT,
        phone TEXT,
        quarter TEXT,
        ownTotal REAL,
        commercialUsername TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS former_tontine_collection (
        id TEXT PRIMARY KEY,
        memberId INTEGER NOT NULL,
        amount REAL,
        collectionDate TEXT,
        reference TEXT,
        commercialUsername TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS former_credit (
        id TEXT PRIMARY KEY,
        creditId INTEGER NOT NULL,
        reference TEXT,
        clientCode TEXT,
        firstname TEXT,
        lastname TEXT,
        phone TEXT,
        quarter TEXT,
        handoverDate TEXT,
        totalAmountAtHandover REAL,
        totalRemainingAtHandover REAL,
        ownRecoveriesTotal REAL,
        commercialUsername TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS former_credit_timeline (
        id TEXT PRIMARY KEY,
        creditId INTEGER NOT NULL,
        amount REAL,
        operationDate TEXT,
        reference TEXT,
        commercialUsername TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS former_agency_sale (
        id TEXT PRIMARY KEY,
        creditId INTEGER NOT NULL,
        clientId INTEGER NOT NULL,
        reference TEXT,
        clientCode TEXT,
        firstname TEXT,
        lastname TEXT,
        phone TEXT,
        quarter TEXT,
        saleDate TEXT,
        totalAmount REAL,
        commercialUsername TEXT NOT NULL
      );
    `);
    await this.log.log('Migration to v36 successful.');
  }

  /** Stock du magasin (catalogue) et heure de sa dernière lecture : distinct de `stockQuantity` (stock commercial). */
  private async migrateToV40(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v40', 'articles', 'warehouseStock', 'INTEGER');
    await this.addColumnIfNotExists(db, 'articles', 'warehouseStockAt', 'TEXT');
  }

  /**
   * Part société réajustée : état serveur sur le membre, part saisie avec une commande,
   * et saisies de la fiche membre faites hors ligne (envoyées à la synchronisation).
   */
  private async migrateToV41(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v41', 'tontine_members', 'societyShareOverride', 'REAL');
    await this.addColumnIfNotExists(db, 'tontine_members', 'societyShareStatus', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_members', 'societyShareLocked', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'declaredSocietyShare', 'REAL');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'societyShareReference', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'societyShareComment', 'TEXT');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS tontine_society_share_pending (
        tontineMemberId TEXT PRIMARY KEY NOT NULL,
        declaredSocietyShare REAL NOT NULL,
        reference TEXT NOT NULL,
        comment TEXT,
        createdAt TEXT NOT NULL,
        lastError TEXT
      );
    `);
  }

  /** Mode de réajustement de la part société par session et part calculée par le système. */
  private async migrateToV42(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v42', 'tontine_sessions', 'societyShareAdjustmentMode', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_members', 'societyShareComputed', 'REAL');
  }

  /**
   * Colonnes propres à la migration (anciennes v40/v41 de cette branche : nom, code et type de session,
   * quantités du magasin, agence de l'utilisateur), puis reprise idempotente des v40–v42 de main.
   * Un appareil venant de main (v42) comme un appareil venant d'une version de la migration (v41)
   * arrive ainsi au même schéma.
   */
  /**
   * v74 : la branche de production avait numéroté 43 à 46 d'autres migrations. Ses téléphones,
   * déjà en v46, ne jouaient donc jamais les nôtres : on les rejoue (sans effet si déjà faites).
   */
  private async migrateToV74(db: SQLiteDBConnection): Promise<void> {
    await this.migrateToV43(db);
    await this.migrateToV44(db);
    await this.addColumnIfNotExists(db, 'parameters', 'syncUid', 'TEXT');
  }

  private async migrateToV43(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v43', 'tontine_sessions', 'name', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_sessions', 'code', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_sessions', 'kind', 'TEXT');
    await this.addColumnIfNotExists(db, 'articles', 'warehouseOnHandQuantity', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'articles', 'warehouseReservedQuantity', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'articles', 'warehouseAvailableQuantity', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'users', 'agencyId', 'INTEGER');
    await this.addColumnIfNotExists(db, 'users', 'agencyName', 'TEXT');
    await this.migrateToV40(db);
    await this.migrateToV41(db);
    await this.migrateToV42(db);
  }

  private async migrateToV44(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v44', 'distributions', 'syncRefusal', 'TEXT');
  }

  private async migrateToV45(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v45: copie locale finance...');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS finance_deposit_copy (
        id INTEGER PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        businessDate TEXT,
        amount REAL NOT NULL DEFAULT 0,
        receiptNumber TEXT,
        authenticityCode TEXT,
        status TEXT
      );
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS finance_gap_copy (
        id INTEGER PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        businessDate TEXT,
        remaining REAL NOT NULL DEFAULT 0,
        status TEXT,
        deferUntil TEXT,
        note TEXT
      );
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS finance_credit_copy (
        commercialUsername TEXT PRIMARY KEY,
        balance REAL NOT NULL DEFAULT 0
      );
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS finance_day_sheet_local (
        businessDate TEXT NOT NULL,
        commercialUsername TEXT NOT NULL,
        creditAmount REAL NOT NULL DEFAULT 0,
        tontineAmount REAL NOT NULL DEFAULT 0,
        adhesionAmount REAL NOT NULL DEFAULT 0,
        fieldControlAmount REAL NOT NULL DEFAULT 0,
        note TEXT,
        signedAt TEXT,
        synced INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (commercialUsername, businessDate)
      );
    `);
    await this.log.log('Migration to v45 successful.');
  }

  /**
   * v46 : commande tontine déjà synchronisée puis modifiée hors ligne (le PUT /items attend la synchro).
   * Reprend aussi, de façon idempotente, les colonnes de la v43 de cette migration pour un appareil
   * venant de main, dont la v43 portait seulement `needsItemsSync`.
   */
  private async migrateToV46(db: SQLiteDBConnection): Promise<void> {
    await this.migrateToV43(db);
    await this.migrateAddColumnIfMissing(db, 'v46', 'tontine_deliveries', 'needsItemsSync', 'BOOLEAN DEFAULT 0');
  }

  /**
   * v47 : Clients Validation 2027 — statuts d'activation (ACTIVE/DORMANT/ARCHIVED),
   * date de saisie terrain (capturedAt), renouvellement hors ligne (pendingRenewal) et cache des règles RG-03.
   */
  private async migrateToV47(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v47: Clients Validation 2027...');
    await this.addColumnIfNotExists(db, 'clients', 'activationStatus', "TEXT DEFAULT 'ACTIVE'");
    await this.addColumnIfNotExists(db, 'clients', 'capturedAt', 'TEXT');
    await this.addColumnIfNotExists(db, 'clients', 'lastRenewedAt', 'TEXT');
    await this.addColumnIfNotExists(db, 'clients', 'phoneVerifiedWithClient', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'clients', 'pendingRenewal', 'INTEGER DEFAULT 0');
    await this.addColumnIfNotExists(db, 'clients', 'activeCycleYear', 'INTEGER');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS client_validation_rules_cache (
        id INTEGER PRIMARY KEY,
        rulesJson TEXT NOT NULL,
        syncedAt TEXT
      );
    `);
    await this.log.log('Migration to v47 successful.');
  }

  /**
   * v48 : Alignement Tontine Lot 9 (collectes deux dates cotisationDate/receivedOn, statuts v2)
   * + Packs Tontine hors ligne (tables tontine_packs, tontine_pack_items et colonnes pack sur membres/livraisons).
   */
  private async migrateToV48(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v48: Tontine Lot 9 & Packs Tontine...');
    await this.addColumnIfNotExists(db, 'tontine_collections', 'cotisationDate', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_collections', 'receivedOn', 'TEXT');

    await this.addColumnIfNotExists(db, 'tontine_members', 'tontinePackId', 'INTEGER');
    await this.addColumnIfNotExists(db, 'tontine_members', 'formulaType', "TEXT DEFAULT 'FREE'");
    await this.addColumnIfNotExists(db, 'tontine_members', 'packName', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_members', 'packPrice', 'REAL');

    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'tontinePackId', 'INTEGER');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'packName', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'packPrice', 'REAL');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'surplusAmount', 'REAL');
    await this.addColumnIfNotExists(db, 'tontine_deliveries', 'topupAmount', 'REAL');

    await db.execute(`
      CREATE TABLE IF NOT EXISTS tontine_packs (
        id INTEGER PRIMARY KEY,
        tontineSessionId INTEGER NOT NULL,
        code TEXT NOT NULL,
        name TEXT NOT NULL,
        description TEXT,
        retailValue REAL NOT NULL DEFAULT 0,
        packPrice REAL NOT NULL DEFAULT 0,
        discountAmount REAL NOT NULL DEFAULT 0,
        associatedDailyStake REAL NOT NULL DEFAULT 200,
        quota INTEGER,
        enrolledCount INTEGER NOT NULL DEFAULT 0,
        status TEXT NOT NULL DEFAULT 'PUBLISHED',
        syncedAt TEXT
      );
      CREATE TABLE IF NOT EXISTS tontine_pack_items (
        id INTEGER PRIMARY KEY,
        packId INTEGER NOT NULL,
        articleId INTEGER NOT NULL,
        articleName TEXT NOT NULL,
        quantity INTEGER NOT NULL DEFAULT 1,
        tontineUnitPrice REAL NOT NULL DEFAULT 0,
        retailLineAmount REAL NOT NULL DEFAULT 0,
        allocatedLineAmount REAL NOT NULL DEFAULT 0
      );
    `);
    await this.log.log('Migration to v48 successful.');
  }

  /**
   * v49 : Miroir local-first Personnel & Paie (résumé mensuel, gains quotidiens,
   * retenues prévues, barème actif, demandes d'avance hors ligne, bulletins).
   */
  private async migrateToV49(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v49: Payroll local-first mirror tables...');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS payroll_remuneration_summary_copy (
        commercialUsername TEXT NOT NULL,
        payrollMonth TEXT NOT NULL,
        staffMemberId INTEGER,
        matricule TEXT,
        fullName TEXT,
        baseSalary REAL NOT NULL DEFAULT 0,
        variableEarningsMtd REAL NOT NULL DEFAULT 0,
        syncedAt TEXT,
        PRIMARY KEY (commercialUsername, payrollMonth)
      );
      CREATE TABLE IF NOT EXISTS payroll_daily_earning_copy (
        id INTEGER PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        businessDate TEXT NOT NULL,
        grossVariable REAL NOT NULL DEFAULT 0,
        adjustmentsTotal REAL NOT NULL DEFAULT 0,
        netVariable REAL NOT NULL DEFAULT 0,
        status TEXT NOT NULL DEFAULT 'PROVISIONAL',
        pendingAmount REAL NOT NULL DEFAULT 0,
        syncedAt TEXT
      );
      CREATE TABLE IF NOT EXISTS payroll_deduction_preview_copy (
        id INTEGER PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        payrollMonth TEXT NOT NULL,
        deductionType TEXT NOT NULL,
        label TEXT NOT NULL,
        amount REAL NOT NULL DEFAULT 0,
        status TEXT NOT NULL DEFAULT 'PENDING',
        syncedAt TEXT
      );
      CREATE TABLE IF NOT EXISTS payroll_active_scale_copy (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        commercialUsername TEXT NOT NULL,
        scaleCode TEXT NOT NULL,
        activityType TEXT NOT NULL,
        calcMode TEXT NOT NULL DEFAULT 'PERCENTAGE',
        ratePercent REAL NOT NULL DEFAULT 0,
        flatAmount REAL NOT NULL DEFAULT 0,
        minThreshold REAL NOT NULL DEFAULT 0,
        maxCap REAL,
        syncedAt TEXT
      );
      CREATE TABLE IF NOT EXISTS payroll_advance_request_local (
        localId TEXT PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        payrollMonth TEXT NOT NULL,
        amount REAL NOT NULL,
        reason TEXT,
        syncStatus TEXT NOT NULL DEFAULT 'PENDING',
        createdAt TEXT NOT NULL,
        lastError TEXT
      );
      CREATE TABLE IF NOT EXISTS payroll_payslip_copy (
        id INTEGER PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        payrollMonth TEXT NOT NULL,
        grossTotal REAL NOT NULL DEFAULT 0,
        deductionsTotal REAL NOT NULL DEFAULT 0,
        netPayable REAL NOT NULL DEFAULT 0,
        paidAmount REAL NOT NULL DEFAULT 0,
        paymentStatus TEXT NOT NULL DEFAULT 'UNPAID',
        authenticityCode TEXT,
        syncedAt TEXT
      );
    `);
    await this.log.log('Migration to v49 successful.');
  }

  private async migrateToV50(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(
      db,
      'v50',
      'clients',
      'secretaryVerificationStatus',
      "TEXT DEFAULT 'NOT_REQUIRED'"
    );
  }

  private async migrateToV51(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v51: article_substitutes table...');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS article_substitutes (
        articleId INTEGER NOT NULL,
        substituteArticleId INTEGER NOT NULL,
        sortOrder INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (articleId, substituteArticleId)
      );
      CREATE INDEX IF NOT EXISTS idx_article_substitutes_article
        ON article_substitutes (articleId, sortOrder);
    `);
    await this.log.log('Migration to v51 successful.');
  }

  private async migrateToV52(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v52: substitutedFromArticleId on sale and tontine lines...');
    await this.addColumnIfNotExists(db, 'order_items', 'substitutedFromArticleId', 'INTEGER');
    await this.addColumnIfNotExists(db, 'distribution_items', 'substitutedFromArticleId', 'INTEGER');
    await this.addColumnIfNotExists(db, 'tontine_delivery_items', 'substitutedFromArticleId', 'INTEGER');
    await this.log.log('Migration to v52 successful.');
  }

  private async migrateToV58(db: SQLiteDBConnection): Promise<void> {
    await db.execute(`
      CREATE TABLE IF NOT EXISTS tontine_article_prices (
        articleId INTEGER PRIMARY KEY,
        agencyId INTEGER,
        unitPrice REAL NOT NULL,
        packMode TEXT,
        packPrice REAL,
        unitsPerPack INTEGER
      );
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS tontine_collection_cancel_requests (
        id TEXT PRIMARY KEY,
        collectionId TEXT NOT NULL,
        reason TEXT NOT NULL,
        commercialUsername TEXT,
        status TEXT NOT NULL DEFAULT 'PENDING',
        isSync INTEGER DEFAULT 0,
        createdAt TEXT
      );
    `);
    await this.addColumnIfNotExists(db, 'tontine_collections', 'cancelRequestPending', 'INTEGER DEFAULT 0');
  }

  /** v69 : volumes du jour connus du serveur, base de l'estimation hors ligne. */
  private async migrateToV69(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'payroll_remuneration_summary_copy', 'dayVolumes', 'TEXT');
  }

  /**
   * v73 : postes et articles au choix des packs tontine.
   * Les tables des packs gardaient des identifiants INTEGER alors que la synchro écrit des UUID : elles sont
   * recréées, puis le curseur est remis à zéro pour recharger les packs et les choix des membres.
   */
  private async migrateToV73(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v73: tontine pack slots and member choices...');
    await db.execute(`
      DROP TABLE IF EXISTS tontine_pack_items;
      DROP TABLE IF EXISTS tontine_packs;
      CREATE TABLE tontine_packs (
        id TEXT PRIMARY KEY,
        tontineSessionId TEXT,
        code TEXT NOT NULL DEFAULT '',
        name TEXT NOT NULL DEFAULT '',
        description TEXT,
        retailValue REAL NOT NULL DEFAULT 0,
        packPrice REAL NOT NULL DEFAULT 0,
        discountAmount REAL NOT NULL DEFAULT 0,
        associatedDailyStake REAL NOT NULL DEFAULT 200,
        quota INTEGER,
        enrolledCount INTEGER NOT NULL DEFAULT 0,
        status TEXT NOT NULL DEFAULT 'PUBLISHED',
        enrollmentStartDate TEXT,
        enrollmentEndDate TEXT,
        syncedAt TEXT,
        serverId INTEGER,
        serverSeq INTEGER NOT NULL DEFAULT 0,
        syncState TEXT NOT NULL DEFAULT 'SYNCED',
        dirtyFields TEXT,
        deletedAt TEXT
      );
      CREATE TABLE tontine_pack_items (
        id TEXT PRIMARY KEY,
        packId TEXT NOT NULL,
        articleId TEXT,
        articleName TEXT NOT NULL DEFAULT '',
        quantity INTEGER NOT NULL DEFAULT 1,
        tontineUnitPrice REAL NOT NULL DEFAULT 0,
        retailLineAmount REAL NOT NULL DEFAULT 0,
        allocatedLineAmount REAL NOT NULL DEFAULT 0,
        serverId INTEGER,
        slotLabel TEXT,
        defaultArticleId TEXT,
        variantsJson TEXT
      );
    `);
    await db.execute(`UPDATE sync_cursors SET cursor = 0, bootstrapState = 'NONE', bootstrapEntity = NULL,
      bootstrapAfterId = 0, snapshotCursor = 0`);
    await this.log.log('Migration to v73 successful.');
  }

  /** v72 : les ventes, commandes et encaissements en attente reçoivent un identifiant accepté par le serveur. */
  private async migrateToV72(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'recoveries', 'reference', 'TEXT');
    await repairPendingLocalUids(db);
  }

  /** v75 : file locale SQLite pour l'audit d'activité mobile (commercial et chef de recouvrement). */
  private async migrateToV75(db: SQLiteDBConnection): Promise<void> {
    await db.execute(MOBILE_ACTIVITY_QUEUE_DDL);
  }

  /** v71 : tables locales du hub RM (visites, promesses, remises, inscriptions). */
  private async migrateToV71(db: SQLiteDBConnection): Promise<void> {
    await db.execute(`
      CREATE TABLE IF NOT EXISTS rm_field_visit_local (
        local_id TEXT PRIMARY KEY,
        username TEXT NOT NULL,
        credit_id INTEGER NOT NULL,
        payload TEXT NOT NULL,
        status TEXT NOT NULL,
        created_at TEXT NOT NULL
      )
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS rm_payment_promise_local (
        local_id TEXT PRIMARY KEY,
        username TEXT NOT NULL,
        credit_id INTEGER NOT NULL,
        payload TEXT NOT NULL,
        status TEXT NOT NULL,
        created_at TEXT NOT NULL
      )
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS rm_cash_remittance_local (
        local_id TEXT PRIMARY KEY,
        username TEXT NOT NULL,
        payload TEXT NOT NULL,
        status TEXT NOT NULL,
        created_at TEXT NOT NULL
      )
    `);
    await db.execute(`
      CREATE TABLE IF NOT EXISTS rm_tontine_enrolment_local (
        local_id TEXT PRIMARY KEY,
        username TEXT NOT NULL,
        payload TEXT NOT NULL,
        status TEXT NOT NULL,
        created_at TEXT NOT NULL
      )
    `);
  }

  /** v70 : contestations de gain, saisissables hors ligne. */
  private async migrateToV70(db: SQLiteDBConnection): Promise<void> {
    await db.execute(`
      CREATE TABLE IF NOT EXISTS payroll_dispute_local (
        localId TEXT PRIMARY KEY,
        commercialUsername TEXT NOT NULL,
        serverId INTEGER,
        dailyEarningId INTEGER NOT NULL,
        businessDate TEXT,
        reason TEXT NOT NULL,
        expectedAmount REAL,
        status TEXT NOT NULL DEFAULT 'OPEN',
        resolutionNote TEXT,
        adjustmentAmount REAL,
        syncStatus TEXT NOT NULL DEFAULT 'PENDING',
        lastError TEXT,
        createdAt TEXT NOT NULL
      )
    `);
  }

  /** v61 : part de commission qui attend le versement à la caisse. */
  private async migrateToV61(db: SQLiteDBConnection): Promise<void> {
    const columns = await db.query(`PRAGMA table_info(payroll_daily_earning_copy)`);
    if (!(columns.values ?? []).some((c: { name?: string }) => c.name === 'pendingAmount')) {
      await db.execute(`ALTER TABLE payroll_daily_earning_copy ADD COLUMN pendingAmount REAL NOT NULL DEFAULT 0;`);
    }
  }

  private async migrateToV60(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'tontine_sessions', 'membershipFeeStaff', 'REAL DEFAULT 0');
    await this.addColumnIfNotExists(db, 'tontine_sessions', 'membershipFeeCustomerSpace', 'REAL DEFAULT 0');
    await this.addColumnIfNotExists(db, 'tontine_members', 'membershipFeeAmount', 'REAL DEFAULT 0');
    await this.addColumnIfNotExists(db, 'tontine_members', 'membershipFeeSource', 'TEXT');
    await this.addColumnIfNotExists(db, 'finance_day_sheet_local', 'tontineMembershipFeeAmount', 'REAL NOT NULL DEFAULT 0');
  }

  /**
   * v66 (G11) : les substituts sont désignés par les `sync_uid` des articles. L'ancienne table,
   * jamais remplie, est recréée ; les articles sont relus une fois pour recevoir leurs liens.
   */
  private async migrateToV66(db: SQLiteDBConnection): Promise<void> {
    await db.execute(`
      DROP TABLE IF EXISTS article_substitutes;
      CREATE TABLE article_substitutes (
        articleId TEXT NOT NULL,
        substituteArticleId TEXT NOT NULL,
        sortOrder INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (articleId, substituteArticleId)
      );
      CREATE INDEX IF NOT EXISTS idx_article_substitutes_article
        ON article_substitutes (articleId, sortOrder);
      CREATE TABLE IF NOT EXISTS sync_entity_refresh (entityType TEXT PRIMARY KEY);
      INSERT OR IGNORE INTO sync_entity_refresh (entityType) VALUES ('ARTICLE');
    `);
  }

  private async migrateToV55(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'clients', 'creditAssignmentStatus', 'TEXT');
    await this.addColumnIfNotExists(db, 'clients', 'tontineAssignmentStatus', 'TEXT');
    await db.execute('DROP TABLE IF EXISTS id_mappings;');
  }

  private async migrateToV56(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'clients', 'localRenewalAttemptId', 'TEXT');
  }

  /**
   * v59 : schéma paie mobile. v57 est un trou (G10 a sauté à v58) :
   * un téléphone déjà en v58 ne rejoue jamais v57, donc le schéma vit ici.
   */
  private async migrateToV59(db: SQLiteDBConnection): Promise<void> {
    await this.log.log('Running migration to v59: payroll staff profile, scale overrides, payslip PDF path...');
    await db.execute(`
      CREATE TABLE IF NOT EXISTS payroll_staff_profile_copy (
        commercialUsername TEXT PRIMARY KEY,
        staffMemberId INTEGER,
        matricule TEXT,
        fullName TEXT,
        jobRoleCode TEXT,
        phoneNumber TEXT,
        email TEXT,
        status TEXT,
        contractNumber TEXT,
        contractTypeCode TEXT,
        remunerationMode TEXT,
        baseSalary REAL,
        contractStartDate TEXT,
        contractEndDate TEXT,
        contractStatus TEXT,
        syncedAt TEXT
      );
    `);
    await this.addColumnIfNotExists(db, 'payroll_active_scale_copy', 'overrideRate', 'REAL');
    await this.addColumnIfNotExists(db, 'payroll_active_scale_copy', 'overrideFlat', 'REAL');
    await this.addColumnIfNotExists(db, 'payroll_payslip_copy', 'pdfPath', 'TEXT');
    await db.execute(`
      CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_daily_earning_copy_user_date
        ON payroll_daily_earning_copy (commercialUsername, businessDate);
    `);
    await this.log.log('Migration to v59 successful.');
  }

  private async migrateToV54(db: SQLiteDBConnection): Promise<void> {
    await this.addColumnIfNotExists(db, 'articles', 'packagingType', 'TEXT');
    await this.addColumnIfNotExists(db, 'articles', 'unitsPerPackage', 'INTEGER');
    await this.addColumnIfNotExists(db, 'articles', 'unitsPerHalfPackage', 'INTEGER');
    await this.addColumnIfNotExists(db, 'articles', 'wholesaleSalePrice', 'REAL');
    await this.addColumnIfNotExists(db, 'articles', 'halfWholesaleSalePrice', 'REAL');
    await this.addColumnIfNotExists(db, 'articles', 'salePacksJson', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_collections', 'deliveryClientReference', 'TEXT');
  }

  private async migrateToV53(db: SQLiteDBConnection): Promise<void> {
    await runMigrateToV53SyncV2(
      db,
      (conn, tbl, col, def) => this.addColumnIfNotExists(conn, tbl, col, def),
      (msg) => this.log.log(msg)
    );
  }

  private async migrateToV39(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v39', 'tontine_deliveries', 'plannedDeliveryDate', 'TEXT');
  }

  private async migrateToV38(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v38', 'tontine_deliveries', 'authenticityCode', 'TEXT');
  }

  private async migrateToV37(db: SQLiteDBConnection): Promise<void> {
    await this.migrateAddColumnIfMissing(db, 'v37', 'tontine_delivery_items', 'salePackMode', 'TEXT');
    await this.addColumnIfNotExists(db, 'tontine_delivery_items', 'packCount', 'INTEGER');
    await this.addColumnIfNotExists(db, 'tontine_delivery_items', 'unitsPerPack', 'INTEGER');
    await this.addColumnIfNotExists(db, 'tontine_delivery_items', 'packLabel', 'TEXT');
  }

  /** Migration simple : une colonne optionnelle + logs awaités (fiabilité Sonar). */
  private async migrateAddColumnIfMissing(
    db: SQLiteDBConnection,
    versionLabel: string,
    tableName: string,
    columnName: string,
    columnDefinition: string
  ): Promise<void> {
    try {
      await this.log.log(`Running migration to ${versionLabel}: ${tableName}.${columnName}...`);
      await this.addColumnIfNotExists(db, tableName, columnName, columnDefinition);
      await this.log.log(`Migration to ${versionLabel} successful.`);
    } catch (error: any) {
      await this.log.log(`Error in migration ${versionLabel}: ${error}`);
      console.error(`Error in migration ${versionLabel}`, error);
      throw error;
    }
  }
}
