import { planRmOpsReinjection, RmOfflineOpRow } from './rm/rm-restore.util';
import { Injectable } from '@angular/core';
import { CapacitorSQLite, SQLiteConnection, SQLiteDBConnection, capSQLiteSet } from '@capacitor-community/sqlite';
import { Account } from 'src/app/models/account.model';
import { Article } from 'src/app/models/article.model';
import { Client } from 'src/app/models/client.model';
import { Commercial } from 'src/app/models/commercial.model';
import { DistributionItem } from 'src/app/models/distribution-item.model';
import { Distribution } from 'src/app/models/distribution.model';
import { Locality } from 'src/app/models/locality.model';
import { Recovery } from 'src/app/models/recovery.model';
import { Capacitor } from '@capacitor/core';
import { Filesystem, Directory, Encoding } from '@capacitor/filesystem';
import { DistributionMapper } from '../../shared/mapper/distribution.mapper';
import { LoggerService } from './logger.service';
import { MigrationService } from './migration.service';
import { User } from '../../models/auth.model';
import { FilePicker } from '@capawesome/capacitor-file-picker';
import { RestoreMonitor, TransactionManager, DataIntegrityValidator, RestoreException } from './restore-utils';
import { RestoreResult, SqlStatement, TableCounts, RestoreError } from '../models/restore.models';
import { RestoreValidator } from './restore-validator.service';
import { FinancialWriteGuardService } from '../daily-consent/financial-write-guard.service';
import { notifyRmDataRestored } from './rm/rm-data-restored';
import { rmSqliteDdl, withRmBackupTables } from './rm/rm-sqlite.tables';
import { hasPersistableTontineDeliveryId } from '../utils/tontine-delivery-status.util';
import { SYNCED_LOCAL_TABLES, syncV2SqliteDdl } from '../sync-v2/sync-v2-sqlite.schema';
import { buildGuardedUpsert } from '../sync-v2/guarded-upsert.util';
import { MOBILE_ACTIVITY_QUEUE_DDL } from '../telemetry/mobile-activity-queue.repository';
import { serializeWrites } from './serialize-writes.util';
@Injectable({
  providedIn: 'root'
})
export class DatabaseService {
  private static readonly DB_NAME = 'elykia_mobile_app.db';
  private sqlite: SQLiteConnection = new SQLiteConnection(CapacitorSQLite);
  private db: SQLiteDBConnection | null = null;
  private initPromise: Promise<void> | null = null;

  constructor(
    private log: LoggerService,
    private migrationService: MigrationService,
    private restoreValidator: RestoreValidator,
    private financialWriteGuard: FinancialWriteGuardService
  ) { }

  getDb(): SQLiteDBConnection | null {
    return this.db;
  }

  async initializeDatabase(): Promise<void> {
    try {
      await this.initializeDatabaseOnce();
    } catch (error) {
      this.db = null;
      this.log.error('[DatabaseService] Database initialization failed', error);
      console.error('Database initialization error:', error);
    }
  }

  /**
   * Prépare SQLite selon la plateforme (jeep-sqlite web ou plugin natif Capacitor).
   */
  private async preparePlatformForSqlite(platform: string): Promise<void> {
    if (platform === 'web') {
      await customElements.whenDefined('jeep-sqlite');
      const jeepEl = document.querySelector('jeep-sqlite');
      if (!jeepEl) {
        throw new Error('Élément jeep-sqlite absent du DOM. Vérifiez index.html.');
      }
      await this.sqlite.initWebStore();
      this.log.log('[DatabaseService] Web SQLite store initialized (jeep-sqlite).');
      return;
    }

    if (Capacitor.isNativePlatform() && !Capacitor.isPluginAvailable('CapacitorSQLite')) {
      throw new Error(
        'Plugin CapacitorSQLite indisponible. Reconstruisez l\'application native : ' +
        'npm install && npx cap sync android && rebuild APK/IPA.'
      );
    }
  }

  private async openOrCreateConnection(): Promise<SQLiteDBConnection> {
    const dbName = DatabaseService.DB_NAME;
    const existing = await this.sqlite.isConnection(dbName, false);
    if (existing.result) {
      this.log.log('[DatabaseService] Reusing existing SQLite connection.');
      return await this.sqlite.retrieveConnection(dbName, false);
    }
    return await this.sqlite.createConnection(dbName, false, 'no-encryption', 2, false);
  }

  private async doInitializeDatabase(): Promise<void> {
    if (this.db) {
      return;
    }

    const platform = Capacitor.getPlatform();
    this.log.log(`[DatabaseService] Initializing database (platform=${platform})...`);

    await this.preparePlatformForSqlite(platform);
    this.db = serializeWrites(await this.openOrCreateConnection());
    await this.db.open();

    const isWeb = Capacitor.getPlatform() === 'web';
    if (!isWeb) {
      try {
        await this.db.execute('PRAGMA journal_mode = WAL; PRAGMA synchronous = NORMAL; PRAGMA busy_timeout = 5000;');
      } catch (pragmaErr) {
        void this.log.log(`[DatabaseService] WAL pragma skipped: ${pragmaErr}`);
      }
    }

    // 1. Créer les tables pour s'assurer qu'elles existent pour les nouveaux utilisateurs
    await this.createTables();
    await this.ensureTontineSessionColumns();
    await this.ensureSyncV2Columns();
    await this.ensureG1bColumns();
    await this.ensureL3Columns();
    await this.ensureG8Columns();
    await this.ensureG10Tables();
    await this.ensureG4PayrollSchema();
    await this.ensureK2PackColumns();
    await this.db.execute(MOBILE_ACTIVITY_QUEUE_DDL);
    await this.addColumnIfMissing('parameters', 'syncUid', 'TEXT');

    // 2. Migrations incrémentielles (natif uniquement).
    // Sur le web, createTables() porte le schéma complet ; on aligne user_version sans rejouer les ALTER.
    const currentVersion = await this.db.getVersion();
    const targetVersion = 75; // v74 : rattrapage des étapes de production ; v75 : file locale mobile_activity_queue (audit).
    const dbVersion = currentVersion.version ?? 2;

    console.log('=== DATABASE VERSION CHECK ===');
    console.log('Current DB version:', dbVersion);
    console.log('Target DB version:', targetVersion);
    console.log('Platform:', Capacitor.getPlatform());
    console.log('==============================');

    if (dbVersion < targetVersion) {
      if (isWeb) {
        console.log('Web: migrations skipped, schema from createTables(); bumping user_version.');
        await this.db.run(`PRAGMA user_version = ${targetVersion}`);
      } else {
        await this.migrationService.runMigrations(this.db, dbVersion, targetVersion);
        await this.db.run(`PRAGMA user_version = ${targetVersion}`);
      }
    }

    this.log.log('[DatabaseService] Database initialized successfully.');
  }

  async initializeDatabaseOnce(): Promise<void> {
    if (!this.initPromise) {
      this.initPromise = this.doInitializeDatabase().catch(error => {
        this.initPromise = null;
        this.db = null;
        throw error;
      });
    }
    return this.initPromise;
  }

  isReady(): boolean {
    return this.db !== null;
  }

  /**
   * Garantit une connexion SQLite active avant une opération locale.
   * Réessaie l'initialisation si le démarrage de l'app a échoué silencieusement.
   */
  async ensureReady(): Promise<void> {
    if (this.db) {
      return;
    }
    this.log.log('[DatabaseService] Database not ready — retrying initialization...');
    await this.initializeDatabaseOnce();
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    this.log.log('[DatabaseService] Database ready after ensureReady().');
  }

  async executeSql(sql: string, params: any[] = []): Promise<any> {
    if (!this.db) {
      throw new Error('Database not initialized');
    }
    return await this.db.run(sql, params);
  }

  private async createTables(): Promise<void> {
    const createTables = `
        -- Table des utilisateurs
        CREATE TABLE IF NOT EXISTS users (
            id TEXT PRIMARY KEY,
            username TEXT UNIQUE NOT NULL,
            email TEXT,
            passwordHash TEXT NOT NULL,
            roles TEXT,
            accessToken TEXT,
            refreshToken TEXT,
            lastLogin DATETIME,
            isActive BOOLEAN DEFAULT 1,
            syncHash TEXT,
            agencyId INTEGER,
            agencyName TEXT
        );

        -- Table des paramètres globaux
        CREATE TABLE IF NOT EXISTS parameters (
            key TEXT PRIMARY KEY,
            value TEXT,
            description TEXT,
            syncDate DATETIME,
            syncUid TEXT
        );

        -- Table des commerciaux
        CREATE TABLE IF NOT EXISTS commercials (
            id TEXT PRIMARY KEY,
            username TEXT UNIQUE NOT NULL,
            fullName TEXT,
            email TEXT,
            phone TEXT,
            profilePhoto TEXT,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT
        );

        -- Table des articles
        CREATE TABLE IF NOT EXISTS articles (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            commercialName TEXT,
            marque TEXT,
            model TEXT,
            type TEXT,
            creditSalePrice REAL,
            sellingPrice REAL DEFAULT 0,
            stockQuantity INTEGER,
            warehouseOnHandQuantity INTEGER DEFAULT 0,
            warehouseReservedQuantity INTEGER DEFAULT 0,
            warehouseAvailableQuantity INTEGER DEFAULT 0,
            warehouseStock INTEGER,
            warehouseStockAt TEXT,
            packagingType TEXT,
            unitsPerPackage INTEGER,
            unitsPerHalfPackage INTEGER,
            wholesaleSalePrice REAL,
            halfWholesaleSalePrice REAL,
            salePacksJson TEXT,
            state TEXT DEFAULT 'ENABLED',
            isSync BOOLEAN DEFAULT 0,
            lastUpdate DATETIME,
            syncHash TEXT
        );

        -- Table des stocks commerciaux (NOUVEAU)
        CREATE TABLE IF NOT EXISTS commercial_stock_items (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            articleId TEXT NOT NULL,
            quantityRemaining INTEGER NOT NULL,
            quantityTaken INTEGER DEFAULT 0,
            quantitySold INTEGER DEFAULT 0,
            quantityReturned INTEGER DEFAULT 0,
            commercialUsername TEXT NOT NULL,
            month INTEGER,
            year INTEGER,
            updatedAt DATETIME,
            unitPrice REAL DEFAULT 0,
            activityType TEXT DEFAULT 'CREDIT',
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );

        -- Table des localités
        CREATE TABLE IF NOT EXISTS localities (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            region TEXT,
            isActive BOOLEAN DEFAULT 1,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            syncHash TEXT
        );

        -- Table des clients
        CREATE TABLE IF NOT EXISTS clients (
            id TEXT PRIMARY KEY,
            firstname TEXT NOT NULL,
            lastname TEXT NOT NULL,
            fullName TEXT,
            phone TEXT,
            address TEXT,
            dateOfBirth TEXT,
            occupation TEXT,
            clientType TEXT DEFAULT CLIENT,
            cardType TEXT,
            cardID TEXT,
            quarter TEXT,
            latitude REAL,
            longitude REAL,
            mll TEXT,
            profilPhoto TEXT,
            contactPersonName TEXT,
            contactPersonPhone TEXT,
            contactPersonAddress TEXT,
            commercial TEXT,
            creditInProgress BOOLEAN,
            businessCreditInProgress BOOLEAN DEFAULT 0,
            businessCreditAuthorized BOOLEAN DEFAULT 0,
            businessCreditAuthorizedBy TEXT,
            businessCreditAuthorizedAt TEXT,
            adhesionsJson TEXT,
            isLocal BOOLEAN DEFAULT 1,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            syncHash TEXT,
            code TEXT,
            updated BOOLEAN DEFAULT 0,
            updatedPhoto BOOLEAN DEFAULT 0,
            cardPhoto TEXT,
            profilPhotoUrl TEXT,
            cardPhotoUrl TEXT,
            profilPhotoThumbUrl TEXT,
            cardPhotoThumbUrl TEXT,
            updatedPhotoUrl BOOLEAN DEFAULT 0,
            updatedInfo BOOLEAN DEFAULT 0,
            tontineCollector TEXT,
            activationStatus TEXT DEFAULT 'ACTIVE',
            capturedAt TEXT,
            lastRenewedAt TEXT,
            phoneVerifiedWithClient INTEGER DEFAULT 0,
            pendingRenewal INTEGER DEFAULT 0,
            localRenewalAttemptId TEXT,
            activeCycleYear INTEGER,
            secretaryVerificationStatus TEXT DEFAULT 'NOT_REQUIRED',
            creditAssignmentStatus TEXT,
            tontineAssignmentStatus TEXT
        );

        -- Cache local des règles de validation client (RG-03, hors ligne)
        CREATE TABLE IF NOT EXISTS client_validation_rules_cache (
            id INTEGER PRIMARY KEY,
            rulesJson TEXT NOT NULL,
            syncedAt TEXT
        );

        -- Table des comptes clients
        CREATE TABLE IF NOT EXISTS accounts (
            id TEXT PRIMARY KEY,
            accountNumber TEXT UNIQUE NOT NULL,
            accountBalance REAL,
            old_balance REAL,
            updated BOOLEAN DEFAULT 0,
            status TEXT,
            clientId TEXT,
            commercialUsername TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            syncDate DATETIME,
            syncHash TEXT
            -- FOREIGN KEY(clientId) REFERENCES clients(id)
        );

        -- Table des sorties d'articles
        CREATE TABLE IF NOT EXISTS stock_outputs (
            id TEXT PRIMARY KEY,
            reference TEXT,
            status TEXT,
            updatable BOOLEAN DEFAULT 1,
            totalAmount REAL,
            createdAt DATETIME,
            commercialId TEXT,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT
        );

        -- Table des items de sortie
        CREATE TABLE IF NOT EXISTS stock_output_items (
            id TEXT PRIMARY KEY,
            stockOutputId TEXT,
            articleId TEXT,
            quantity INTEGER,
            unitPrice REAL,
            totalPrice REAL,
            FOREIGN KEY(stockOutputId) REFERENCES stock_outputs(id),
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );

        -- Table des distributions
        CREATE TABLE IF NOT EXISTS distributions (
            id TEXT PRIMARY KEY,
            reference TEXT,
            creditId TEXT,
            totalAmount REAL CHECK(TYPEOF(totalAmount) IN ('integer', 'real') OR totalAmount IS NULL),
            paidAmount REAL DEFAULT 0 CHECK(TYPEOF(paidAmount) IN ('integer', 'real') OR paidAmount IS NULL),
            advance REAL DEFAULT 0 CHECK(TYPEOF(advance) IN ('integer', 'real') OR advance IS NULL),
            remainingAmount REAL DEFAULT 0 CHECK(TYPEOF(remainingAmount) IN ('integer', 'real') OR remainingAmount IS NULL),
            dailyPayment REAL,
            startDate TEXT,
            endDate TEXT,
            status TEXT DEFAULT 'PENDING',
            clientId TEXT,
            commercialId TEXT,
            isLocal BOOLEAN DEFAULT 1,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            syncHash TEXT,
            articleCount INTEGER DEFAULT 0,
            operationConsentCode TEXT,
            confirmedAmount REAL,
            creditPurpose TEXT DEFAULT 'PERSONAL',
            carnetVerified BOOLEAN DEFAULT 0,
            carnetVerifiedAt TEXT,
            carnetVerifiedBy TEXT,
            syncRefusal TEXT
            -- FOREIGN KEY(creditId) REFERENCES stock_outputs(id),
            -- FOREIGN KEY(clientId) REFERENCES clients(id)
        );

        -- Table des items de distribution
        CREATE TABLE IF NOT EXISTS distribution_items (
            id TEXT PRIMARY KEY,
            distributionId TEXT,
            articleId TEXT,
            quantity INTEGER,
            unitPrice REAL,
            totalPrice REAL,
            syncHash TEXT,
            substitutedFromArticleId INTEGER,
            -- FOREIGN KEY(distributionId) REFERENCES distributions(id),
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );

        -- Table des commandes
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
            operationConsentCode TEXT,
            confirmedAmount REAL
            -- FOREIGN KEY (clientId) REFERENCES clients(id)
        );

        -- Table des items de commande
        CREATE TABLE IF NOT EXISTS order_items (
            id TEXT PRIMARY KEY,
            orderId TEXT NOT NULL,
            articleId TEXT NOT NULL,
            quantity INTEGER NOT NULL,
            unitPrice REAL NOT NULL,
            totalPrice REAL NOT NULL,
            articleName TEXT,
            substitutedFromArticleId INTEGER
            -- FOREIGN KEY (orderId) REFERENCES orders(id),
            -- FOREIGN KEY (articleId) REFERENCES articles(id)
        );

        -- Table des recouvrements
        CREATE TABLE IF NOT EXISTS recoveries (
            id TEXT PRIMARY KEY,
            amount REAL CHECK(TYPEOF(amount) IN ('integer', 'real') OR amount IS NULL),
            paymentDate TEXT,
            paymentMethod TEXT,
            notes TEXT,
            distributionId TEXT,
            clientId TEXT,
            commercialId TEXT,
            isLocal BOOLEAN DEFAULT 1,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            isDefaultStake BOOLEAN DEFAULT 0,
            syncHash TEXT,
            reliquatGeneratedAmount REAL DEFAULT 0,
            reliquatUsedAmount REAL DEFAULT 0,
            operationConsentCode TEXT,
            confirmedAmount REAL
            -- FOREIGN KEY(distributionId) REFERENCES distributions(id),
            -- FOREIGN KEY(clientId) REFERENCES clients(id)
        );

        -- Table de suivi de synchronisation
        CREATE TABLE IF NOT EXISTS sync_logs (
            id TEXT PRIMARY KEY,
            entityType TEXT,
            entityId TEXT,
            operation TEXT,
            status TEXT,
            errorCode TEXT,
            requestData TEXT,
            responseData TEXT,
            entityDisplayName TEXT,
            entityDetails TEXT,
            errorMessage TEXT,
            syncDate DATETIME,
            retryCount INTEGER DEFAULT 0
        );

        -- Table des rapports journaliers
        CREATE TABLE IF NOT EXISTS daily_reports (
            id TEXT PRIMARY KEY,
            date TEXT,
            commercialId TEXT,
            totalDistributions INTEGER,
            totalDistributionAmount REAL,
            totalRecoveries INTEGER,
            totalRecoveryAmount REAL,
            newClients INTEGER,
            clientsInitialTotalBalance REAL,
            reportData TEXT,
            isPrinted BOOLEAN DEFAULT 0,
            createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY(commercialId) REFERENCES commercials(id)
        );

        -- Table des transactions pour l'historique client
        CREATE TABLE IF NOT EXISTS transactions (
            id TEXT PRIMARY KEY,
            clientId TEXT NOT NULL,
            referenceId TEXT, -- ID de la distribution ou du recouvrement
            type TEXT NOT NULL, -- 'distribution' ou 'payment'
            amount REAL NOT NULL,
            details TEXT,
            date DATETIME NOT NULL,
            commercialUsername TEXT,
            isSync BOOLEAN DEFAULT 0,
            isLocal BOOLEAN DEFAULT 0
            -- FOREIGN KEY(clientId) REFERENCES clients(id)
        );

        -- Index pour optimiser les performances des commandes
        CREATE INDEX IF NOT EXISTS idx_orders_clientId ON orders(clientId);
        CREATE INDEX IF NOT EXISTS idx_orders_commercialId ON orders(commercialId);
        CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);
        CREATE INDEX IF NOT EXISTS idx_order_items_orderId ON order_items(orderId);
        CREATE INDEX IF NOT EXISTS idx_order_items_articleId ON order_items(articleId);
        CREATE INDEX IF NOT EXISTS idx_clients_tontineCollector ON clients(tontineCollector);
        -- Contraintes d'unicité pour éviter les doublons sur les données sensibles
        CREATE UNIQUE INDEX IF NOT EXISTS idx_clients_phone ON clients(phone);
        CREATE UNIQUE INDEX IF NOT EXISTS idx_clients_cardID ON clients(cardID);

        -- Index pour optimiser les performances des distributions
        CREATE INDEX IF NOT EXISTS idx_distributions_clientId ON distributions(clientId);
        CREATE INDEX IF NOT EXISTS idx_distributions_commercialId ON distributions(commercialId);
        CREATE INDEX IF NOT EXISTS idx_distributions_status ON distributions(status);

        -- ==========================================
        -- TABLES TONTINE
        -- ==========================================

        -- Table des sessions de tontine
        CREATE TABLE IF NOT EXISTS tontine_sessions (
            id TEXT PRIMARY KEY,
            year INTEGER,
            name TEXT,
            code TEXT,
            kind TEXT,
            startDate TEXT,
            endDate TEXT,
            status TEXT,
            memberCount INTEGER,
            totalCollected REAL,
            societyShareAdjustmentMode TEXT,
            membershipFeeStaff REAL DEFAULT 0,
            membershipFeeCustomerSpace REAL DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT
        );

        -- Table des membres de tontine
        CREATE TABLE IF NOT EXISTS tontine_members (
            id TEXT PRIMARY KEY,
            tontineSessionId TEXT,
            clientId TEXT,
            commercialUsername TEXT,
            totalContribution REAL DEFAULT 0 CHECK(TYPEOF(totalContribution) IN ('integer', 'real')),
            deliveryStatus TEXT,
            registrationDate TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            frequency TEXT,
            amount REAL CHECK(TYPEOF(amount) IN ('integer', 'real') OR amount IS NULL),
            notes TEXT,
            updateScope TEXT,
            operationConsentCode TEXT,
            societyShare REAL DEFAULT 0 CHECK(TYPEOF(societyShare) IN ('integer', 'real') OR societyShare IS NULL),
            availableContribution REAL DEFAULT 0 CHECK(TYPEOF(availableContribution) IN ('integer', 'real') OR availableContribution IS NULL),
            validatedMonths INTEGER DEFAULT 0,
            currentMonthDays INTEGER DEFAULT 0,
            societyShareOverride REAL,
            societyShareStatus TEXT,
            societyShareLocked INTEGER DEFAULT 0,
            societyShareComputed REAL,
            tontinePackId INTEGER,
            formulaType TEXT DEFAULT 'FREE',
            packName TEXT,
            packPrice REAL,
            membershipFeeAmount REAL DEFAULT 0,
            membershipFeeSource TEXT,
            FOREIGN KEY(tontineSessionId) REFERENCES tontine_sessions(id)
            -- IMPORTANT:
            -- On ne met plus de contrainte FOREIGN KEY(clientId) ici, car l'ID du client
            -- est réécrit (passage de l'ID local à l'ID serveur) lors de la synchronisation.
            -- Avec une contrainte active et non différée, toute tentative de mise à jour
            -- atomique (UPDATE sur clients + mises à jour des enfants) provoque une erreur
            -- de type "FOREIGN KEY constraint failed". L'intégrité est gérée applicativement
            -- via les mises à jour coordonnées dans SynchronizationService.markClientAsSynced.
        );

        -- Table de l'historique des montants des membres de tontine
        CREATE TABLE IF NOT EXISTS tontine_member_amount_history (
            id TEXT PRIMARY KEY,
            tontineMemberId TEXT,
            amount REAL,
            startDate TEXT,
            endDate TEXT,
            creationDate TEXT,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            FOREIGN KEY(tontineMemberId) REFERENCES tontine_members(id)
        );

            -- Table des collectes de tontine
        CREATE TABLE IF NOT EXISTS tontine_collections (
            id TEXT PRIMARY KEY,
            tontineMemberId TEXT,
            amount REAL CHECK(TYPEOF(amount) IN ('integer', 'real') OR amount IS NULL),
            collectionDate TEXT,
            commercialUsername TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            isDeliveryCollection BOOLEAN DEFAULT 0,
            notes TEXT,
            operationConsentCode TEXT,
            confirmedAmount REAL,
            societyShareAmount REAL DEFAULT 0 CHECK(TYPEOF(societyShareAmount) IN ('integer', 'real') OR societyShareAmount IS NULL),
            contributionMonth TEXT,
            advanceToNextMonth BOOLEAN DEFAULT 0,
            cotisationDate TEXT,
            receivedOn TEXT,
            deliveryClientReference TEXT,
            cancelRequestPending INTEGER DEFAULT 0
            -- IMPORTANT:
            -- Pas de contrainte FOREIGN KEY(tontineMemberId) ici pour éviter les erreurs
            -- lors du passage de l'ID membre de tontine local à l'ID serveur pendant la synchro.
        );

        -- Table des livraisons de tontine (Demandes de remise)
        CREATE TABLE IF NOT EXISTS tontine_deliveries (
            id TEXT PRIMARY KEY,
            reference TEXT,
            tontineMemberId TEXT,
            commercialUsername TEXT,
            requestDate TEXT,
            deliveryDate TEXT,
            totalAmount REAL CHECK(TYPEOF(totalAmount) IN ('integer', 'real') OR totalAmount IS NULL),
            status TEXT,
            isLocal BOOLEAN DEFAULT 0,
            isSync BOOLEAN DEFAULT 0,
            syncDate DATETIME,
            syncHash TEXT,
            operationConsentCode TEXT,
            needsDeliverSync BOOLEAN DEFAULT 0,
            needsItemsSync BOOLEAN DEFAULT 0,
            authenticityCode TEXT,
            plannedDeliveryDate TEXT,
            declaredSocietyShare REAL,
            societyShareReference TEXT,
            societyShareComment TEXT,
            tontinePackId INTEGER,
            packName TEXT,
            packPrice REAL,
            surplusAmount REAL,
            topupAmount REAL,
            FOREIGN KEY(tontineMemberId) REFERENCES tontine_members(id)
            -- IMPORTANT:
            -- Pas de contrainte FOREIGN KEY(tontineMemberId) ici non plus, même raison que ci-dessus.
        );

        -- Tables des packs tontine publiés hors ligne (v48)
        CREATE TABLE IF NOT EXISTS tontine_packs (
            id TEXT PRIMARY KEY,
            tontineSessionId TEXT,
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
            id TEXT PRIMARY KEY,
            packId TEXT NOT NULL,
            articleId TEXT,
            articleName TEXT NOT NULL,
            quantity INTEGER NOT NULL DEFAULT 1,
            tontineUnitPrice REAL NOT NULL DEFAULT 0,
            retailLineAmount REAL NOT NULL DEFAULT 0,
            allocatedLineAmount REAL NOT NULL DEFAULT 0,
            serverId INTEGER,
            slotLabel TEXT,
            defaultArticleId TEXT,
            variantsJson TEXT
        );

        -- Miroir local-first Personnel & Paie (v49)
        CREATE TABLE IF NOT EXISTS payroll_remuneration_summary_copy (
            commercialUsername TEXT NOT NULL,
            payrollMonth TEXT NOT NULL,
            staffMemberId INTEGER,
            matricule TEXT,
            fullName TEXT,
            baseSalary REAL NOT NULL DEFAULT 0,
            variableEarningsMtd REAL NOT NULL DEFAULT 0,
            dayVolumes TEXT,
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
            overrideRate REAL,
            overrideFlat REAL,
            syncedAt TEXT
        );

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
            pdfPath TEXT,
            syncedAt TEXT
        );

        CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_daily_earning_copy_user_date
            ON payroll_daily_earning_copy (commercialUsername, businessDate);

        -- Substituts d'articles en rupture (v51)
        CREATE TABLE IF NOT EXISTS article_substitutes (
            articleId TEXT NOT NULL,
            substituteArticleId TEXT NOT NULL,
            sortOrder INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY (articleId, substituteArticleId)
        );

        -- Référentiels à relire une fois après une montée de schéma (v66)
        CREATE TABLE IF NOT EXISTS sync_entity_refresh (
            entityType TEXT PRIMARY KEY
        );

        -- Parts société saisies hors ligne sur la fiche membre (envoyées à la synchronisation)
        CREATE TABLE IF NOT EXISTS tontine_society_share_pending (
            tontineMemberId TEXT PRIMARY KEY NOT NULL,
            declaredSocietyShare REAL NOT NULL,
            reference TEXT NOT NULL,
            comment TEXT,
            createdAt TEXT NOT NULL,
            lastError TEXT
        );

        -- Table des articles de livraison de tontine
        CREATE TABLE IF NOT EXISTS tontine_delivery_items (
            id TEXT PRIMARY KEY,
            tontineDeliveryId TEXT,
            articleId TEXT,
            quantity INTEGER,
            unitPrice REAL,
            totalPrice REAL,
            salePackMode TEXT,
            packCount INTEGER,
            unitsPerPack INTEGER,
            packLabel TEXT,
            substitutedFromArticleId INTEGER
            -- IMPORTANT:
            -- Pas de contrainte FOREIGN KEY(tontineDeliveryId) ici, pour les mêmes
            -- raisons que pour tontine_collections / tontine_deliveries : l'ID de la
            -- livraison est réécrit (local -> serveur) lors de la synchro. Avec une FK
            -- non différée, la mise à jour atomique provoque des erreurs de type
            -- "FOREIGN KEY constraint failed". L'intégrité est assurée applicativement.
            ,
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );

        -- Table des stocks de tontine
        CREATE TABLE IF NOT EXISTS tontine_stocks (
            id TEXT PRIMARY KEY,
            commercial TEXT,
            creditId TEXT,
            articleId TEXT,
            articleName TEXT,
            unitPrice REAL,
            totalQuantity INTEGER,
            availableQuantity INTEGER,
            distributedQuantity INTEGER,
            year INTEGER,
            tontineSessionId TEXT,
            FOREIGN KEY(tontineSessionId) REFERENCES tontine_sessions(id),
            FOREIGN KEY(articleId) REFERENCES articles(id)
        );

        -- Table de snapshot du stock commercial à l'initialisation.
        -- Permet de détecter si un commercial effectue plus de ventes locales que son stock
        -- reçu du serveur (cas où des distributions non synchronisées coexistent avec un
        -- rechargement du stock serveur). Réinitialisée à chaque initializeCommercialStock().
        CREATE TABLE IF NOT EXISTS commercial_stock_snapshot (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            commercialUsername TEXT NOT NULL UNIQUE,
            stockAtInit REAL NOT NULL DEFAULT 0,
            localSalesTotal REAL NOT NULL DEFAULT 0,
            initDate TEXT NOT NULL,
            updatedAt TEXT NOT NULL
        );

        -- Table des reliquats
        -- Pas de FK(clientId) : la ré-init clients purge/réécrit les parents avant
        -- le rechargement des reliquats ; une FK active provoque SQLITE 787.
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
            syncDate TEXT
        );
        CREATE INDEX IF NOT EXISTS idx_client_reliquats_clientId ON client_reliquats(clientId);
        CREATE INDEX IF NOT EXISTS idx_client_reliquats_commercialId ON client_reliquats(commercialId);

        -- Historique des suppressions du nettoyage journalier (données locales obsolètes)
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
        CREATE INDEX IF NOT EXISTS idx_cleanup_history_commercial_date
            ON local_data_cleanup_history(commercialUsername, actionDate);
        CREATE INDEX IF NOT EXISTS idx_cleanup_history_batch
            ON local_data_cleanup_history(batchId);

        CREATE TABLE IF NOT EXISTS finance_deposit_copy (
            id INTEGER PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            businessDate TEXT,
            amount REAL NOT NULL DEFAULT 0,
            receiptNumber TEXT,
            authenticityCode TEXT,
            status TEXT
        );
        CREATE TABLE IF NOT EXISTS finance_gap_copy (
            id INTEGER PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            businessDate TEXT,
            remaining REAL NOT NULL DEFAULT 0,
            status TEXT,
            deferUntil TEXT,
            note TEXT
        );
        CREATE TABLE IF NOT EXISTS finance_credit_copy (
            commercialUsername TEXT PRIMARY KEY,
            balance REAL NOT NULL DEFAULT 0
        );
        CREATE TABLE IF NOT EXISTS finance_day_sheet_local (
            businessDate TEXT NOT NULL,
            commercialUsername TEXT NOT NULL,
            creditAmount REAL NOT NULL DEFAULT 0,
            tontineAmount REAL NOT NULL DEFAULT 0,
            adhesionAmount REAL NOT NULL DEFAULT 0,
            fieldControlAmount REAL NOT NULL DEFAULT 0,
            tontineMembershipFeeAmount REAL NOT NULL DEFAULT 0,
            note TEXT,
            signedAt TEXT,
            synced INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY (commercialUsername, businessDate)
        );

        -- Historique des consentements explicites avant synchronisation
        CREATE TABLE IF NOT EXISTS sync_consent_history (
            id TEXT PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            actionDate TEXT NOT NULL,
            consentedAt TEXT NOT NULL,
            challengeCode TEXT NOT NULL,
            challengeEntered TEXT NOT NULL,
            consentMessageVersion TEXT NOT NULL
        );
        CREATE INDEX IF NOT EXISTS idx_sync_consent_commercial_date
            ON sync_consent_history(commercialUsername, actionDate);
        CREATE INDEX IF NOT EXISTS idx_sync_consent_consented_at
            ON sync_consent_history(consentedAt);

        -- Historique des consentements journaliers avant opérations financières
        CREATE TABLE IF NOT EXISTS daily_consent_history (
            id TEXT PRIMARY KEY,
            commercialUsername TEXT NOT NULL,
            actionDate TEXT NOT NULL,
            consentedAt TEXT NOT NULL,
            challengeCode TEXT NOT NULL,
            challengeEntered TEXT NOT NULL,
            consentMessageVersion TEXT NOT NULL
        );
        CREATE INDEX IF NOT EXISTS idx_daily_consent_commercial_date
            ON daily_consent_history(commercialUsername, actionDate);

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
    `;
    await this.db?.execute(createTables + rmSqliteDdl() + syncV2SqliteDdl());
    await this.ensureG10Tables();
  }

  /** v63 : colonnes ajoutées à chaque démarrage si absentes (web, installation neuve et mise à jour). */
  private async ensureK2PackColumns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const wanted: Array<[string, string]> = [
      ['tontine_members', 'packsJson'],
      ['tontine_packs', 'enrollmentStartDate'],
      ['tontine_packs', 'enrollmentEndDate'],
    ];
    for (const [table, column] of wanted) {
      const info = await this.db.query(`PRAGMA table_info(${table})`);
      if (!(info?.values ?? []).some((row: { name: string }) => row.name === column)) {
        await this.db.execute(`ALTER TABLE ${table} ADD COLUMN ${column} TEXT`);
      }
    }
  }

  private async ensureG10Tables(): Promise<void> {
    await this.db?.execute(`
      CREATE TABLE IF NOT EXISTS tontine_article_prices (
        articleId INTEGER PRIMARY KEY,
        agencyId INTEGER,
        unitPrice REAL NOT NULL,
        packMode TEXT,
        packPrice REAL,
        unitsPerPack INTEGER
      );
    `);
    await this.db?.execute(`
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
    await this.addColumnIfMissing('tontine_collections', 'cancelRequestPending', 'INTEGER DEFAULT 0');
  }

  private async addColumnIfMissing(table: string, column: string, definition: string): Promise<void> {
    const info = await this.db?.query(`PRAGMA table_info(${table})`);
    const exists = (info?.values ?? []).some((row: { name?: string }) => row.name === column);
    if (!exists) {
      await this.db?.execute(`ALTER TABLE ${table} ADD COLUMN ${column} ${definition}`);
    }
  }

  private async verifyTables(): Promise<void> {
    try {
      const expectedTables = ['users', 'parameters', 'commercials', 'articles', 'localities', 'clients', 'accounts', 'stock_outputs', 'stock_output_items', 'distributions', 'distribution_items', 'orders', 'order_items', 'recoveries', 'sync_logs', 'daily_reports', 'tontine_sessions', 'tontine_members', 'tontine_collections', 'tontine_deliveries', 'tontine_delivery_items', 'commercial_stock_items', 'tontine_member_amount_history', 'commercial_stock_snapshot', 'client_reliquats', 'local_data_cleanup_history', 'sync_consent_history', 'daily_consent_history', 'rm_offline_ops', 'rm_scope', 'rm_field_visit_local', 'rm_payment_promise_local', 'rm_cash_remittance_local', 'rm_tontine_enrolment_local', 'former_tontine_member', 'former_tontine_collection', 'former_credit', 'former_credit_timeline', 'former_agency_sale'];
      const result = await this.db?.query(`SELECT name FROM sqlite_master WHERE type='table'`);
      const existingTables = result?.values?.map(row => row.name) || [];
      const missingTables = expectedTables.filter(table => !existingTables.includes(table));

      if (missingTables.length > 0) {
        console.error(`Database verification failed. Missing tables: ${missingTables.join(', ')}`);
      } else {
        console.log('Database tables verified successfully.');
      }
    } catch (error) {
      console.error('Error verifying database tables:', error);
    }
  }

  // Méthodes wrapper pour les services de synchronisation
  async execute(sql: string, params?: any[]): Promise<any> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    this.financialWriteGuard.checkSql(sql, params);
    return await this.db.run(sql, params || []);
  }

  async executeSet(sqlSet: capSQLiteSet[]): Promise<any> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    for (const item of sqlSet) {
      if (item.statement) {
        this.financialWriteGuard.checkSql(item.statement, item.values);
      }
    }
    return await this.db.executeSet(sqlSet);
  }

  async query(sql: string, params?: any[]): Promise<any> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    return await this.db.query(sql, params);
  }

  async saveArticles(articles: any[]): Promise<void> {
    this.log.log(`SAVE ARTICLES CALL ${new Date().toISOString()}`);
    if (!this.db) {
      this.log.log('Database not initialized.');
      throw new Error('Database not initialized.');
    }
    if (!articles || articles.length === 0) {
      return;
    }

    const sqlSet: capSQLiteSet[] = [];
    const processedIds = new Set<string>();
    const now = new Date().toISOString();

    for (const article of articles) {
      if (!article || article.id === undefined || article.id === null) {
        continue;
      }
      const articleIdStr = String(article.id);
      if (processedIds.has(articleIdStr)) {
        continue;
      }
      processedIds.add(articleIdStr);

      const resolvedState = article.state || article.status || 'ENABLED';
      sqlSet.push(buildGuardedUpsert({
        table: 'articles',
        pkColumn: 'id',
        columns: [
          'id', 'name', 'commercialName', 'marque', 'model', 'type',
          'creditSalePrice', 'sellingPrice', 'stockQuantity',
          'warehouseOnHandQuantity', 'warehouseReservedQuantity', 'warehouseAvailableQuantity',
          'state', 'isSync', 'lastUpdate', 'serverSeq', 'syncState', 'deletedAt'
        ],
        values: [
          articleIdStr,
          article.name,
          article.commercialName,
          article.marque,
          article.model,
          article.type,
          article.creditSalePrice,
          article.sellingPrice ?? 0,
          article.stockQuantity ?? 0,
          article.warehouseOnHandQuantity ?? 0,
          article.warehouseReservedQuantity ?? 0,
          article.warehouseAvailableQuantity ?? 0,
          resolvedState,
          1,
          now,
          article.serverSeq ?? 0,
          'SYNCED',
          null
        ]
      }));
    }

    try {
      if (sqlSet.length > 0) {
        await this.db.executeSet(sqlSet);
        void this.log.log(`Successfully upserted ${sqlSet.length} articles.`);
      }
    } catch (error: any) {
      void this.log.log(`Failed to save articles in transaction. ${error.message}`);
      console.error('Failed to save articles in transaction.', error);
      throw error;
    }
  }


  async getArticles(): Promise<Article[]> {
    if (!this.db) {
      this.log.log('Database not initialized.');
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM articles');
    return ret.values || [];
  }

  async getLocalities(): Promise<Locality[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM localities ORDER BY createdAt DESC');
    return ret.values || [];
  }

  async addLocality(locality: Pick<Locality, 'name'>): Promise<Locality> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const newId = this.generateUuid();
    const createdAt = new Date().toISOString();
    const sql = `INSERT INTO localities (id, name, createdAt, isLocal, isSync) VALUES (?, ?, ?, 1, 0)`;
    await this.db.run(sql, [newId, locality.name, createdAt]);
    return { id: newId, name: locality.name, createdAt: createdAt, isLocal: true, isSync: false };
  }

  async getUnsyncedLocalities(): Promise<Locality[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `SELECT * FROM localities WHERE isSync = 0 AND isLocal = 1`;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  async getClients(commercialId: string): Promise<Client[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM clients WHERE commercial = ?', [commercialId]);
    this.log.log(`[DatabaseService] getClients: Query finished for commercial ${commercialId}. Found ${ret.values?.length} clients.`);
    return ret.values || [];
  }

  async getClientById(id: string): Promise<Client> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const ret = await this.db.query('SELECT * FROM clients WHERE id = ?', [id]);
    if (ret.values && ret.values.length > 0) {
      return this.mapRowToClient(ret.values[0]);
    }
    throw new Error('Client not found');
  }



  async saveCommercial(commercial: any): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const now = new Date().toISOString();
    const sql = `INSERT INTO commercials (id, username, fullName, email, phone, profilePhoto, isSync, syncDate)
      VALUES (?, ?, ?, ?, ?, ?, 1, ?)
      ON CONFLICT(id) DO UPDATE SET
        username = excluded.username,
        fullName = excluded.fullName,
        email = excluded.email,
        phone = excluded.phone,
        profilePhoto = excluded.profilePhoto,
        isSync = 1,
        syncDate = excluded.syncDate`;
    await this.db.run(sql, [
      commercial.id,
      commercial.username,
      `${commercial.firstname} ${commercial.lastname}`,
      commercial.email,
      commercial.phone,
      commercial.profil?.url ?? null,
      now
    ]);
  }

  async saveDailyReport(reportData: any, commercialId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }

    const today = new Date().toISOString().split('T')[0];
    const reportId = `${commercialId}-${today}`;

    const existingReport = await this.db.query(`SELECT id FROM daily_reports WHERE id = ?`, [reportId]);

    const params = [
      reportData.distributions.count,
      reportData.distributions.totalAmount,
      reportData.recoveries.count,
      reportData.recoveries.totalAmount,
      reportData.newClients.count,
      reportData.newClients.totalBalance,
      JSON.stringify(reportData),
      1, // isPrinted
      new Date().toISOString()
    ];

    if (existingReport.values && existingReport.values.length > 0) {
      // Update
      const sql = `UPDATE daily_reports SET
                    totalDistributions = ?,
                    totalDistributionAmount = ?,
                    totalRecoveries = ?,
                    totalRecoveryAmount = ?,
                    newClients = ?,
                    clientsInitialTotalBalance = ?,
                    reportData = ?,
                    isPrinted = ?,
                    createdAt = ?
                   WHERE id = ?`;
      await this.db.run(sql, [...params, reportId]);
      console.log(`Daily report updated for date: ${today}`);
    } else {
      // Insert
      const sql = `INSERT INTO daily_reports (
                    id, date, commercialId, totalDistributions, totalDistributionAmount,
                    totalRecoveries, totalRecoveryAmount, newClients, clientsInitialTotalBalance,
                    reportData, isPrinted, createdAt
                   ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`;
      await this.db.run(sql, [reportId, today, commercialId, ...params]);
      console.log(`Daily report saved for date: ${today}`);
    }
  }

  /**
   * Charge le commercial local. Sans username, LIMIT 1 reste ambigu si plusieurs
   * promoteurs coexistent après un changement de compte — toujours préférer filtrer.
   */
  async getCommercial(username?: string): Promise<Commercial | null> {
    if (!this.db) {
      console.error('Database not initialized.');
      return null;
    }
    if (username) {
      const ret = await this.db.query('SELECT * FROM commercials WHERE username = ? LIMIT 1', [username]);
      return ret.values && ret.values.length > 0 ? ret.values[0] : null;
    }
    const ret = await this.db.query('SELECT * FROM commercials LIMIT 1');
    return ret.values && ret.values.length > 0 ? ret.values[0] : null;
  }

  async getUserByUsername(username: string): Promise<User | null> {
    if (!this.db) {
      console.error('Database not initialized.');
      return null;
    }
    const sql = `SELECT * FROM users WHERE username = ?`;
    const ret = await this.db.query(sql, [username]);
    return ret.values && ret.values.length > 0 ? ret.values[0] : null;
  }

  async getStockOutputItems(): Promise<any[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM stock_output_items');
    return ret.values || [];
  }




  async saveDistributionsAndItems(distributions: Distribution[]): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    const sqlSet: capSQLiteSet[] = [];
    const now = new Date().toISOString();

    for (const dist of distributions) {
      const localDist = DistributionMapper.toLocal(dist);
      const distIdStr = String(localDist.id);
      if (!distIdStr) { continue; }

      // Vérification stricte : on refuse de persister une distribution sans items
      if (!localDist.items || localDist.items.length === 0) {
        const errMsg = `[saveDistributionsAndItems] Refus de persister la distribution ${distIdStr} : aucun item trouvé après mapping.`;
        this.log.log(errMsg);
        console.error(errMsg);
        throw new Error(errMsg);
      }

      sqlSet.push(buildGuardedUpsert({
        table: 'distributions',
        pkColumn: 'id',
        columns: [
          'id', 'reference', 'creditId', 'totalAmount', 'dailyPayment', 'startDate', 'endDate', 'status',
          'clientId', 'commercialId', 'isLocal', 'isSync', 'syncDate', 'createdAt',
          'articleCount', 'remainingAmount', 'paidAmount', 'advance', 'creditPurpose',
          'carnetVerified', 'carnetVerifiedAt', 'carnetVerifiedBy', 'serverSeq', 'syncState', 'deletedAt'
        ],
        values: [
          distIdStr,
          localDist.reference ?? null,
          localDist.creditId ?? null,
          localDist.totalAmount ?? 0,
          localDist.dailyPayment ?? 0,
          localDist.startDate ?? null,
          localDist.endDate ?? null,
          localDist.status ?? null,
          localDist.clientId ?? null,
          localDist.commercialId ?? null,
          localDist.isLocal ? 1 : 0,
          localDist.isSync ? 1 : 0,
          now,
          localDist.createdAt ?? now,
          localDist.articleCount ?? 0,
          localDist.remainingAmount ?? localDist.totalAmount ?? 0,
          localDist.paidAmount ?? 0,
          localDist.advance ?? 0,
          localDist.creditPurpose ?? null,
          localDist.carnetVerified ? 1 : 0,
          localDist.carnetVerifiedAt ?? null,
          localDist.carnetVerifiedBy ?? null,
          (dist as any).serverSeq ?? 0,
          localDist.isSync === false ? 'DIRTY_CREATE' : 'SYNCED',
          null
        ]
      }));

      // Supprimer et réinsérer les items atomiquement dans le même executeSet
      sqlSet.push({
        statement: 'DELETE FROM distribution_items WHERE distributionId = ?',
        values: [distIdStr]
      });

      const itemSql = `INSERT INTO distribution_items (id, distributionId, articleId, quantity, unitPrice, totalPrice, substitutedFromArticleId) VALUES (?,?,?,?,?,?,?)`;
      for (const item of localDist.items) {
        sqlSet.push({
          statement: itemSql,
          values: [
            item.id ?? this.generateUuid(),
            distIdStr,
            item.articleId ?? null,
            item.quantity ?? 0,
            item.unitPrice ?? 0,
            item.totalPrice ?? 0,
            item.substitutedFromArticleId ?? null
          ]
        });
      }
    }

    if (sqlSet.length === 0) { return; }

    try {
      await this.db.executeSet(sqlSet);
      const msg = `Successfully saved ${distributions.length} distributions and their items.`;
      this.log.log(msg);
    } catch (error: any) {
      const errMsg = `Failed to save distributions and items in transaction: ${error.message || JSON.stringify(error)}`;
      this.log.log(errMsg);
      console.error(errMsg, error);
      throw error;
    }
  }

  async saveDistributions(distributions: Distribution[]): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    if (!distributions || distributions.length === 0) {
      return;
    }

    const sqlSet: capSQLiteSet[] = [];
    const now = new Date().toISOString();

    for (const dist of distributions) {
      const localDist = DistributionMapper.toLocal(dist);
      const distIdStr = String(localDist.id);
      if (!distIdStr) { continue; }

      sqlSet.push(buildGuardedUpsert({
        table: 'distributions',
        pkColumn: 'id',
        columns: [
          'id', 'reference', 'creditId', 'totalAmount', 'dailyPayment', 'startDate', 'endDate', 'status',
          'clientId', 'commercialId', 'isLocal', 'isSync', 'syncDate', 'createdAt',
          'articleCount', 'remainingAmount', 'paidAmount', 'advance',
          'operationConsentCode', 'confirmedAmount', 'creditPurpose',
          'carnetVerified', 'carnetVerifiedAt', 'carnetVerifiedBy', 'serverSeq', 'syncState', 'deletedAt'
        ],
        values: [
          distIdStr,
          localDist.reference ?? null,
          localDist.creditId ?? null,
          localDist.totalAmount ?? 0,
          localDist.dailyPayment ?? 0,
          localDist.startDate ?? null,
          localDist.endDate ?? null,
          localDist.status ?? null,
          localDist.clientId ?? null,
          localDist.commercialId ?? null,
          localDist.isLocal ? 1 : 0,
          localDist.isSync ? 1 : 0,
          now,
          localDist.createdAt ?? now,
          localDist.articleCount ?? 0,
          localDist.remainingAmount ?? localDist.totalAmount ?? 0,
          localDist.paidAmount ?? 0,
          localDist.advance ?? 0,
          (dist as any).operationConsentCode ?? null,
          (dist as any).confirmedAmount ?? null,
          localDist.creditPurpose ?? null,
          localDist.carnetVerified ? 1 : 0,
          localDist.carnetVerifiedAt ?? null,
          localDist.carnetVerifiedBy ?? null,
          (dist as any).serverSeq ?? 0,
          localDist.isSync === false ? 'DIRTY_CREATE' : 'SYNCED',
          null
        ]
      }));
    }

    try {
      if (sqlSet.length > 0) {
        await this.db.executeSet(sqlSet);
      }
    } catch (error) {
      console.error('Failed to save distributions in transaction.', error);
      throw error;
    }
  }

  async getDistributions(commercialId: string): Promise<Distribution[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM distributions WHERE commercialId = ?', [commercialId]);
    return ret.values || [];
  }

  /**
   * Sauvegarde une liste d'articles de distribution.
   * Met à jour les articles existants et insère les nouveaux, sans suppression préalable.
   */
  async saveDistributionItems(items: DistributionItem[]): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    // 1. Récupérer les IDs de tous les articles existants en une seule fois
    const existingRows = await this.db.query('SELECT id FROM distribution_items');
    const existingItemIds = new Set<string>(
      existingRows.values?.map(row => String(row.id)) ?? []
    );

    const itemsToInsert: capSQLiteSet[] = []; // <-- Utiliser le type correct
    const itemsToUpdate: capSQLiteSet[] = []; // <-- Utiliser le type correct

    // 2. Trier les articles à insérer et ceux à mettre à jour
    for (const item of items) {
      if (!item || item.id === undefined) {
        console.warn('Skipping item with no ID:', item);
        continue;
      }
      const itemIdStr = String(item.id);

      if (existingItemIds.has(itemIdStr)) {
        // L'article existe : on prépare un UPDATE
        const sql = `UPDATE distribution_items SET distributionId = ?, articleId = ?, quantity = ?, unitPrice = ?, totalPrice = ?, substitutedFromArticleId = ? WHERE id = ?`;
        // **Amélioration : Paramètres robustes**
        const updateParams = [
          item.distributionId ?? null,
          item.articleId ?? null,
          item.quantity ?? 0,
          item.unitPrice ?? 0,
          item.totalPrice ?? 0,
          item.substitutedFromArticleId ?? null,
          itemIdStr
        ];
        itemsToUpdate.push({ statement: sql, values: updateParams });

      } else {
        // L'article est nouveau : on prépare un INSERT
        const sql = `INSERT INTO distribution_items (id, distributionId, articleId, quantity, unitPrice, totalPrice, substitutedFromArticleId) VALUES (?, ?, ?, ?, ?, ?, ?)`;
        // **Amélioration : Paramètres robustes**
        const insertParams = [
          itemIdStr,
          item.distributionId ?? null,
          item.articleId ?? null,
          item.quantity ?? 0,
          item.unitPrice ?? 0,
          item.totalPrice ?? 0,
          item.substitutedFromArticleId ?? null
        ];
        itemsToInsert.push({ statement: sql, values: insertParams });
      }
    }

    // 3. Exécuter les opérations en lot avec executeSet
    try {
      if (itemsToUpdate.length > 0) {
        await this.db.executeSet(itemsToUpdate);
      }

      if (itemsToInsert.length > 0) {
        await this.db.executeSet(itemsToInsert);
      }

      const totalAffected = itemsToInsert.length + itemsToUpdate.length;
      if (totalAffected > 0) {
        console.log(`Saved ${totalAffected} distribution items.`);
      }

    } catch (error) {
      console.error('Failed to save distribution items in transaction.', error);
      throw error;
    }
  }

  async getDistributionItems(): Promise<DistributionItem[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const ret = await this.db.query('SELECT * FROM distribution_items');
    return ret.values || [];
  }


  async saveAccounts(accounts: any[]): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    if (!accounts || accounts.length === 0) {
      return;
    }

    const sqlSet: capSQLiteSet[] = [];
    const now = new Date().toISOString();

    for (const acc of accounts) {
      if (!acc || acc.id === undefined) {
        continue;
      }
      const accountIdStr = String(acc.id);
      const accountBalance = acc.accountBalance ?? acc.balance ?? 0;
      const clientId = acc.clientId ?? acc.client?.id;
      if (clientId === undefined) {
        continue;
      }
      const isSync = acc.isSync === false ? 0 : 1;

      sqlSet.push(buildGuardedUpsert({
        table: 'accounts',
        pkColumn: 'id',
        columns: [
          'id', 'accountNumber', 'accountBalance', 'status', 'clientId',
          'isLocal', 'isSync', 'syncDate', 'old_balance', 'updated', 'createdAt',
          'serverSeq', 'syncState', 'deletedAt'
        ],
        values: [
          accountIdStr,
          acc.accountNumber ?? null,
          accountBalance,
          acc.status ?? null,
          String(clientId),
          acc.isLocal ? 1 : 0,
          isSync,
          now,
          acc.old_balance ?? null,
          acc.updated ? 1 : 0,
          acc.createdAt ?? now,
          acc.serverSeq ?? 0,
          isSync === 0 ? 'DIRTY_CREATE' : 'SYNCED',
          null
        ]
      }));
    }

    try {
      if (sqlSet.length > 0) {
        await this.db.executeSet(sqlSet);
      }
    } catch (error) {
      console.error('Failed to save accounts in transaction. Rolling back.', error);
      throw error;
    }
  }

  async getAccounts(commercialId: string): Promise<Account[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT a.* FROM accounts a
      JOIN clients c ON a.clientId = c.id
      WHERE c.commercial = ?
    `;
    const ret = await this.db.query(sql, [commercialId]);
    return ret.values || [];
  }


  async getRecoveries(commercialId: string): Promise<Recovery[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `SELECT * FROM recoveries WHERE commercialId = ?`;
    const ret = await this.db.query(sql, [commercialId]);
    return ret.values || [];
  }

  async addTransaction(transaction: any): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    const sql = `INSERT INTO transactions
               (id, clientId, referenceId, type, amount, details, date, isSync, isLocal)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`;

    try {
      // On prépare tous les paramètres de manière robuste en amont
      const params = [
        this.generateUuid(), // Génère un nouvel ID unique pour chaque transaction
        transaction.clientId ?? null,
        transaction.referenceId ?? null,
        transaction.type?.toLowerCase() ?? 'unknown', // Gère le cas où 'type' est null
        transaction.amount ?? 0,
        transaction.details ?? null,
        transaction.date ?? new Date().toISOString(),
        transaction.isSync ? 1 : 0,  // Logique booléenne standard et correcte
        transaction.isLocal ? 1 : 0   // Conversion booléen -> entier
      ];

      await this.db.run(sql, params);

    } catch (error) {
      console.error("Erreur lors de l'insertion de la transaction:", error);
      throw error; // On relance l'erreur pour que le service appelant puisse la gérer
    }
  }

  async getTransactions(commercialId: string): Promise<any[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT t.* FROM transactions t
      JOIN clients c ON t.clientId = c.id
      WHERE c.commercial = ?
    `;
    const ret = await this.db.query(sql, [commercialId]);
    return ret.values || [];
  }

  private generateUuid(): string {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
      var r = Math.random() * 16 | 0, v = c == 'x' ? r : (r & 0x3 | 0x8);
      return v.toString(16);
    });
  }


  /**
   * Récupérer les recouvrements non synchronisés
   */
  async getUnsyncedRecoveries(): Promise<Recovery[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `SELECT * FROM recoveries WHERE isSync = 0 AND isLocal = 1`;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }


  /**
   * Exporter la base de données vers un format SQL
   */
  async exportDatabase(): Promise<string> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    try {
      let sqlBackup = '-- Elykia Mobile Database Backup\n';
      sqlBackup += `-- Generated on: ${new Date().toISOString()}\n\n`;

      // Liste des tables à exporter, ordonnée du parent vers l'enfant selon les dépendances FK.
      // Cet ordre garantit que lors de la restauration :
      //   - Les DELETE sont exécutés dans l'ordre parent→enfant (la FK OFF les rend tolérants)
      //   - Les INSERT sont exécutés dans le même ordre, respectant les références parent→enfant
      // Tables ajoutées : commercial_stock_items, orders, order_items, tontine_member_amount_history
      const tables = withRmBackupTables([
        // Tables racines (aucune dépendance FK entrante)
        'users',
        'parameters',
        'commercials',
        'articles',
        'localities',
        // Dépend de : articles (FK)
        'commercial_stock_items',
        // Dépend de : aucune FK active
        'clients',
        'accounts',
        // Dépend de : aucune FK active
        'stock_outputs',
        // Dépend de : stock_outputs, articles (FK)
        'stock_output_items',
        // Dépend de : aucune FK active
        'distributions',
        // Dépend de : articles (FK)
        'distribution_items',
        // Dépend de : aucune FK active
        'orders',
        // Dépend de : orders, articles (FK commentées mais données liées)
        'order_items',
        // Dépend de : aucune FK active
        'recoveries',
        'sync_logs',
        // Dépend de : commercials (FK)
        'daily_reports',
        // Dépend de : aucune FK active
        'transactions',
        // Dépend de : aucune FK active
        'tontine_sessions',
        // Dépend de : tontine_sessions (FK)
        'tontine_members',
        // Dépend de : tontine_members (FK)
        'tontine_member_amount_history',
        // Dépend de : aucune FK active (FK commentée volontairement)
        'tontine_collections',
        // Dépend de : tontine_members (FK)
        'tontine_deliveries',
        // Dépend de : articles (FK)
        'tontine_delivery_items',
        // Dépend de : tontine_sessions, articles (FK)
        'tontine_stocks',
        // Aucune dépendance FK
        'commercial_stock_snapshot'
      ]);

      for (const tableName of tables) {
        try {
          // Récupérer les données de la table
          const result = await this.db.query(`SELECT * FROM ${tableName}`);
          const rows = result.values || [];

          if (rows.length > 0) {
            sqlBackup += `-- Table: ${tableName}\n`;
            sqlBackup += `DELETE FROM ${tableName};\n`;

            // Récupérer les noms des colonnes
            const columns = Object.keys(rows[0]);
            const columnNames = columns.join(', ');

            for (const row of rows) {
              const values = columns.map(col => {
                const value = row[col];
                if (value === null || value === undefined) {
                  return 'NULL';
                } else if (typeof value === 'boolean') { // Handle boolean values
                  return value ? '1' : '0';
                } else if (typeof value === 'string') {
                  return `'${value.replace(/'/g, "''")}'`; // Échapper les apostrophes
                } else {
                  return value.toString();
                }
              }).join(', ');

              sqlBackup += `INSERT INTO ${tableName} (${columnNames}) VALUES (${values});\n`;
            }
            sqlBackup += '\n';
          }
        } catch (error) {
          console.warn(`Error exporting table ${tableName}:`, error);
          sqlBackup += `-- Error exporting table ${tableName}: ${error}\n\n`;
        }
      }

      console.log('Database export completed');
      return sqlBackup;
    } catch (error) {
      console.error('Error during database export:', error);
      throw error;
    }
  }

  /**
   * Sauvegarder les données exportées dans un fichier
   */
  async saveBackupToFile(backupData: string): Promise<void> {
    try {
      const timestamp = new Date().toISOString().replace(/[:.]/g, '-');
      const fileName = `db-backup-${timestamp}.sql`;
      const folderPath = 'elykia';

      // Créer le dossier s'il n'existe pas
      try {
        await Filesystem.mkdir({
          path: folderPath,
          directory: Directory.Documents,
          recursive: true
        });
      } catch (error) {
        // Le dossier existe déjà, on continue
        console.log('Folder already exists or created');
      }

      // Sauvegarder le fichier
      await Filesystem.writeFile({
        path: `${folderPath}/${fileName}`,
        data: backupData,
        directory: Directory.Documents,
        encoding: Encoding.UTF8
      });

      console.log(`Database backup saved to Documents/${folderPath}/${fileName}`);
      await this.pruneOldBackups(folderPath);
    } catch (error) {
      console.error('Error saving backup file:', error);
      throw error;
    }
  }

  /**
   * Les sauvegardes sont maintenant écrites au démarrage et avant déconnexion :
   * on ne garde que les plus récentes pour ne pas saturer le stockage du téléphone.
   * Ne lève jamais (la sauvegarde elle-même a déjà réussi).
   */
  private async pruneOldBackups(folderPath: string, keep = 10): Promise<void> {
    try {
      const listing = await Filesystem.readdir({ path: folderPath, directory: Directory.Documents });
      const backups = listing.files
        .map(file => (typeof file === 'string' ? file : file.name))
        .filter(name => /^db-backup-.*\.sql$/.test(name))
        .sort(); // l'horodatage ISO du nom trie dans l'ordre chronologique
      for (const name of backups.slice(0, Math.max(0, backups.length - keep))) {
        await Filesystem.deleteFile({ path: `${folderPath}/${name}`, directory: Directory.Documents });
      }
    } catch (error) {
      console.warn('Backup retention skipped:', error);
    }
  }

  /**
   * Vérifier si les tables critiques sont vides
   */
  async areTablesEmpty(): Promise<boolean> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    try {
      // Vérifier les tables commercials et articles
      const commercialsResult = await this.db.query('SELECT COUNT(*) as count FROM commercials');
      const articlesResult = await this.db.query('SELECT COUNT(*) as count FROM articles');

      const commercialsCount = commercialsResult.values?.[0]?.count || 0;
      const articlesCount = articlesResult.values?.[0]?.count || 0;

      console.log(`Tables check - Commercials: ${commercialsCount}, Articles: ${articlesCount}`);

      return commercialsCount === 0 || articlesCount === 0;
    } catch (error) {
      console.error('Error checking tables:', error);
      return true; // Considérer comme vides en cas d'erreur
    }
  }

  /**
   * Trouver tous les fichiers de backup avec approche hybride (Filesystem + SAF via FilePicker)
   */
  async findAllBackupFiles(): Promise<{ path: string, size: number }[]> {
    console.log('🔍 Starting cross-installation file search with hybrid approach');

    // Stratégie 1: Scan agressif traditionnel (pour les fichiers accessibles)
    try {
      const aggressiveFiles = await this.scanAllBackupFilesAggressive();
      if (aggressiveFiles.length > 0) {
        console.log(`✅ Found ${aggressiveFiles.length} backup files via aggressive scan`);
        return aggressiveFiles;
      }
    } catch (error) {
      console.warn('❌ Aggressive scan failed:', error);
    }

    // Stratégie 2: Utiliser Storage Access Framework via FilePicker
    console.log('⚠️ No backup files found automatically. SAF/FilePicker available for manual access.');
    return [];
  }



  /**
   * Fallback: File Picker pour sélection manuelle
   */
  async selectBackupFileManually(): Promise<{ path: string, content: string } | null> {
    try {
      console.log('📂 Opening file picker for manual backup selection...');

      const result = await FilePicker.pickFiles({
        types: ['application/sql', 'text/plain'],
        readData: true
      });

      if (!result.files || result.files.length === 0) {
        console.log('❌ No file selected');
        return null;
      }

      const file = result.files[0];

      // Vérifier que c'est un fichier de backup valide
      if (!file.name?.startsWith('db-backup-') || !file.name?.endsWith('.sql')) {
        throw new Error('Le fichier sélectionné n\'est pas un fichier de backup valide');
      }

      console.log(`✅ File selected: ${file.name} (${file.size} bytes)`);

      // FilePicker returns data as Base64 when readData is true
      const content = file.data ? atob(file.data) : '';

      return {
        path: file.path || file.name,
        content: content
      };

    } catch (error) {
      console.error('❌ File picker failed:', error);
      throw error;
    }
  }

  /**
   * Scan agressif de tous les fichiers de backup, même ceux d'autres installations
   */
  private async scanAllBackupFilesAggressive(): Promise<{ path: string, size: number }[]> {
    const allFoundFiles: { path: string, size: number }[] = [];

    // Stratégies d'accès multiples pour contourner les restrictions d'UID
    // Stratégies d'accès multiples pour contourner les restrictions d'UID
    let accessStrategies = [];

    if (Capacitor.getPlatform() === 'web') {
      // Sur le web, on reste sur le standard
      accessStrategies = [
        { directory: Directory.Documents, paths: ['elykia'] }
      ];
    } else {
      // Sur Android, on tente plusieurs chemins pour retrouver les fichiers après réinstallation
      accessStrategies = [
        // Stratégie 1: Documents avec différents chemins
        { directory: Directory.Documents, paths: ['elykia', './elykia', '/elykia', 'Documents/elykia'] },
        // Stratégie 2: External Storage
        { directory: Directory.ExternalStorage, paths: ['elykia', 'Documents/elykia', 'Download/elykia'] },
        // Stratégie 3: Data directory (pour les fichiers privés)
        { directory: Directory.Data, paths: ['elykia', '../Documents/elykia', '../../storage/emulated/0/Documents/elykia'] }
      ];
    }

    for (const strategy of accessStrategies) {
      for (const path of strategy.paths) {
        try {
          console.log(`🔄 Trying: ${strategy.directory} / ${path}`);

          const result = await Filesystem.readdir({
            path: path,
            directory: strategy.directory
          });

          console.log(`📁 Found ${result.files.length} files in ${path}`);

          // Filtrer et traiter les fichiers de backup
          const backupFiles = result.files
            .filter(file => file.name.startsWith('db-backup-') && file.name.endsWith('.sql'))
            .map(file => {
              const fullPath = `${path}/${file.name}`;
              return {
                path: fullPath,
                size: file.size || 0,
                directory: strategy.directory,
                fileName: file.name
              };
            });

          // Ajouter les fichiers trouvés (éviter les doublons)
          for (const file of backupFiles) {
            const exists = allFoundFiles.some(existing =>
              existing.path.endsWith(file.fileName) || existing.path === file.path
            );

            if (!exists) {
              console.log(`📄 Adding: ${file.fileName} (${file.size} bytes)`);
              allFoundFiles.push({
                path: file.path,
                size: file.size
              });
            } else {
              console.log(`⚠️ Duplicate skipped: ${file.fileName}`);
            }
          }

        } catch (error) {
          console.warn(`❌ Strategy failed: ${strategy.directory} / ${path}`, error);
        }
      }
    }

    // Trier par nom de fichier (timestamp) décroissant
    allFoundFiles.sort((a, b) => {
      const aName = a.path.split('/').pop() || '';
      const bName = b.path.split('/').pop() || '';
      return bName.localeCompare(aName);
    });

    console.log(`📊 Total unique files found: ${allFoundFiles.length}`);
    return allFoundFiles;
  }


  /**
   * Diagnostiquer les problèmes d'accès aux fichiers de backup
   */
  async diagnoseBackupFileAccess(): Promise<void> {
    console.log('🔍 === DIAGNOSTIC BACKUP FILE ACCESS ===');

    try {
      // 1. Vérifier l'existence du dossier Documents
      console.log('📁 Checking Documents directory...');
      const documentsContent = await Filesystem.readdir({
        path: '',
        directory: Directory.Documents
      });
      console.log('Documents contents:', documentsContent.files.map(f => f.name));

      // 2. Vérifier l'existence du dossier elykia
      const elykyaExists = documentsContent.files.some(f => f.name === 'elykia');
      console.log(`📂 elykia folder exists: ${elykyaExists}`);

      if (elykyaExists) {
        // 3. Essayer de lire le contenu du dossier elykia
        try {
          const elykyaContent = await Filesystem.readdir({
            path: 'elykia',
            directory: Directory.Documents
          });
          console.log('📄 elykia folder contents:', elykyaContent.files.map(f => f.name));

          // 4. Identifier les fichiers de backup
          const backupFiles = elykyaContent.files.filter(f =>
            f.name.startsWith('db-backup-') && f.name.endsWith('.sql')
          );
          console.log(`💾 Backup files found: ${backupFiles.length}`);
          backupFiles.forEach(file => console.log(`  - ${file.name} (size: ${file.size || 'unknown'})`));

          // 5. Tester l'accès à chaque fichier
          for (const file of backupFiles) {
            try {
              const stats = await Filesystem.stat({
                path: `elykia/${file.name}`,
                directory: Directory.Documents
              });
              console.log(`✅ Can access ${file.name} - Size: ${stats.size}`);
            } catch (error) {
              console.log(`❌ Cannot access ${file.name} - Error:`, error);
            }
          }

        } catch (error) {
          console.log('❌ Cannot read elykia folder contents:', error);
        }
      }

      // 6. Tester les permissions
      console.log('🔐 Testing file creation permissions...');
      try {
        const testFileName = `test-${Date.now()}.txt`;
        await Filesystem.writeFile({
          path: `elykia/${testFileName}`,
          data: 'test',
          directory: Directory.Documents,
          encoding: Encoding.UTF8
        });
        console.log('✅ Can create files in elykia folder');

        // Nettoyer le fichier de test
        await Filesystem.deleteFile({
          path: `elykia/${testFileName}`,
          directory: Directory.Documents
        });
        console.log('✅ Can delete files in elykia folder');
      } catch (error) {
        console.log('❌ Cannot create/delete files in elykia folder:', error);
      }

    } catch (error) {
      console.error('❌ Diagnostic failed:', error);
    }

    console.log('🔍 === END DIAGNOSTIC ===');
  }
  /**
   * Méthode de test pour vérifier l'accès cross-installation aux fichiers avec MediaStore
   */
  async testCrossInstallationFileAccess(): Promise<void> {
    console.log('🧪 === TESTING CROSS-INSTALLATION FILE ACCESS WITH MEDIASTORE ===');

    // 1. Test MediaStore API
    console.log('📱 Testing MediaStore API...');
    try {
      // Méthode supprimée - utiliser SAF à la place
      console.log('? SAF available for manual access');
    } catch (error) {
      console.warn('❌ MediaStore test failed:', error);
    }

    // 2. Test de la méthode findAllBackupFiles améliorée
    console.log('🔍 Testing enhanced findAllBackupFiles...');
    const files = await this.findAllBackupFiles();
    console.log(`📊 Result: Found ${files.length} backup files`);
    files.forEach(file => console.log(`  - ${file.path} (${file.size} bytes)`));

    // 3. Diagnostic complet (fallback)
    console.log('🔍 Running diagnostic scan...');
    await this.diagnoseBackupFileAccess();

    // 4. Créer un fichier de test pour vérifier la persistance
    console.log('📝 Creating test backup file...');
    try {
      const testBackupData = `-- Test backup created at ${new Date().toISOString()}\nSELECT 'MediaStore test' as message;`;
      await this.saveBackupToFile(testBackupData);
      console.log('✅ Test backup file created successfully');

      // 5. Vérifier que le fichier est immédiatement accessible via MediaStore
      console.log('🔄 Re-testing MediaStore after file creation...');
      const filesAfterCreation = await this.findAllBackupFiles();
      console.log(`📊 After creation: Found ${filesAfterCreation.length} backup files`);

    } catch (error) {
      console.error('❌ Failed to create test backup:', error);
    }

    // 6. Test du File Picker (optionnel - nécessite interaction utilisateur)
    console.log('📂 File Picker is available for manual selection if needed');

    console.log('🧪 === END MEDIASTORE TEST ===');
  }

  async findLatestBackupFile(): Promise<string | null> {
    try {
      const folderPath = 'elykia';

      // Lister les fichiers dans le dossier
      const result = await Filesystem.readdir({
        path: folderPath,
        directory: Directory.Documents
      });

      // Filtrer les fichiers de backup et trouver le plus récent
      const backupFiles = result.files
        .filter(file => file.name.startsWith('db-backup-') && file.name.endsWith('.sql'))
        .sort((a, b) => b.name.localeCompare(a.name)); // Tri décroissant par nom (timestamp)

      if (backupFiles.length > 0) {
        const latestFile = `${folderPath}/${backupFiles[0].name}`;
        console.log(`Latest backup file found: ${latestFile}`);
        return latestFile;
      }

      return null;
    } catch (error) {
      console.error('Error finding backup files:', error);
      return null;
    }
  }

  async getUnsyncedTontineMembers(): Promise<any[]> {
    if (!this.db) throw new Error('Database not initialized.');

    // Join with clients to get the name for display purposes
    const query = `
      SELECT tm.*, c.fullName as clientName
      FROM tontine_members tm
      LEFT JOIN clients c ON tm.clientId = c.id
      WHERE tm.isSync = 0
    `;

    const result = await this.db.query(query);
    return result.values || [];
  }

  async getUpdatedClients(): Promise<Client[]> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const result = await this.db.query('SELECT * FROM clients WHERE updated = 1');
    return result.values || [];
  }

  async markClientAsLocationSynced(clientId: string): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const sql = `UPDATE clients SET updated = 0 WHERE id = ?`;
    await this.db.run(sql, [clientId]);
    this.log.log(`Client with id ${clientId} marked as location synced.`);
  }

  async getUpdatedPhotoClients(): Promise<Client[]> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const result = await this.db.query('SELECT * FROM clients WHERE updatedPhoto = 1');
    return result.values || [];
  }

  async markClientAsPhotoSynced(clientId: string): Promise<void> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }
    const sql = `UPDATE clients SET updatedPhoto = 0 WHERE id = ?`;
    await this.db.run(sql, [clientId]);
    this.log.log(`Client with id ${clientId} marked as photo synced.`);
  }

  async updateClientPhotosAndInfo(data: { clientId: string; cardType: string; cardID: string; profilPhoto: string | null; cardPhoto: string | null; profilPhotoUrl?: string | null; cardPhotoUrl?: string | null; }): Promise<Client> {
    // Moved to ClientRepository.updatePhotosAndInfo
    throw new Error('Use ClientRepository.updatePhotosAndInfo instead of DatabaseService.updateClientPhotosAndInfo');
  }

  private mapRowToClient(row: any): Client {
    return {
      id: row.id,
      firstname: row.firstname,
      lastname: row.lastname,
      fullName: row.fullName,
      phone: row.phone,
      address: row.address,
      dateOfBirth: row.dateOfBirth,
      occupation: row.occupation,
      clientType: row.clientType,
      cardType: row.cardType,
      cardID: row.cardID,
      quarter: row.quarter,
      latitude: row.latitude,
      longitude: row.longitude,
      mll: row.mll,
      profilPhoto: row.profilPhoto,
      contactPersonName: row.contactPersonName,
      contactPersonPhone: row.contactPersonPhone,
      contactPersonAddress: row.contactPersonAddress,
      commercial: row.commercial,
      creditInProgress: row.creditInProgress === 1,
      businessCreditInProgress: row.businessCreditInProgress === 1,
      businessCreditAuthorized: row.businessCreditAuthorized === 1,
      businessCreditAuthorizedBy: row.businessCreditAuthorizedBy ?? undefined,
      businessCreditAuthorizedAt: row.businessCreditAuthorizedAt ?? undefined,
      isLocal: row.isLocal === 1,
      isSync: row.isSync === 1,
      syncDate: row.syncDate,
      createdAt: row.createdAt,
      syncHash: row.syncHash,
      code: row.code,
      cardPhoto: row.cardPhoto,
      updated: row.updated === 1,
      tontineCollector: row.tontineCollector,
      creditAssignmentStatus: row.creditAssignmentStatus ?? null,
      tontineAssignmentStatus: row.tontineAssignmentStatus ?? null
    } as Client;
  }

  private async ensureG8Columns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const recoveries = await this.db.query('PRAGMA table_info(recoveries)');
    const recoveryColumns = new Set((recoveries.values || []).map((row: any) => row.name));
    if (recoveryColumns.size > 0 && !recoveryColumns.has('reference')) {
      await this.db.execute('ALTER TABLE recoveries ADD COLUMN reference TEXT');
    }
    const info = await this.db.query('PRAGMA table_info(clients)');
    const names = new Set((info.values || []).map((row: any) => row.name));
    if (names.size > 0 && !names.has('localRenewalAttemptId')) {
      await this.db.execute('ALTER TABLE clients ADD COLUMN localRenewalAttemptId TEXT');
    }
  }

  private async ensureL3Columns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const info = await this.db.query('PRAGMA table_info(clients)');
    const names = new Set((info.values || []).map((row: any) => row.name));
    if (names.size > 0 && !names.has('creditAssignmentStatus')) {
      await this.db.execute('ALTER TABLE clients ADD COLUMN creditAssignmentStatus TEXT');
    }
    if (names.size > 0 && !names.has('tontineAssignmentStatus')) {
      await this.db.execute('ALTER TABLE clients ADD COLUMN tontineAssignmentStatus TEXT');
    }
    await this.db.execute('DROP TABLE IF EXISTS id_mappings');
  }

  private async ensureG4PayrollSchema(): Promise<void> {
    if (!this.db) {
      return;
    }
    await this.db.execute(`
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
      )
    `);
    const scaleInfo = await this.db.query('PRAGMA table_info(payroll_active_scale_copy)');
    const scaleCols = new Set((scaleInfo.values || []).map((row: { name: string }) => row.name));
    if (scaleCols.size > 0 && !scaleCols.has('overrideRate')) {
      await this.db.execute('ALTER TABLE payroll_active_scale_copy ADD COLUMN overrideRate REAL');
    }
    if (scaleCols.size > 0 && !scaleCols.has('overrideFlat')) {
      await this.db.execute('ALTER TABLE payroll_active_scale_copy ADD COLUMN overrideFlat REAL');
    }
    const slipInfo = await this.db.query('PRAGMA table_info(payroll_payslip_copy)');
    const slipCols = new Set((slipInfo.values || []).map((row: { name: string }) => row.name));
    if (slipCols.size > 0 && !slipCols.has('pdfPath')) {
      await this.db.execute('ALTER TABLE payroll_payslip_copy ADD COLUMN pdfPath TEXT');
    }
    await this.db.execute(`
      CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_daily_earning_copy_user_date
        ON payroll_daily_earning_copy (commercialUsername, businessDate)
    `);
    await this.db.execute(`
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

  private async ensureG1bColumns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const articleInfo = await this.db.query('PRAGMA table_info(articles)');
    const articleNames = new Set((articleInfo.values || []).map((row: any) => row.name));
    const articleCols: Array<[string, string]> = [
      ['packagingType', 'TEXT'],
      ['unitsPerPackage', 'INTEGER'],
      ['unitsPerHalfPackage', 'INTEGER'],
      ['wholesaleSalePrice', 'REAL'],
      ['halfWholesaleSalePrice', 'REAL'],
      ['salePacksJson', 'TEXT']
    ];
    for (const [column, definition] of articleCols) {
      if (articleNames.size > 0 && !articleNames.has(column)) {
        await this.db.execute(`ALTER TABLE articles ADD COLUMN ${column} ${definition}`);
      }
    }
    const collectionInfo = await this.db.query('PRAGMA table_info(tontine_collections)');
    const collectionNames = new Set((collectionInfo.values || []).map((row: any) => row.name));
    if (collectionNames.size > 0 && !collectionNames.has('deliveryClientReference')) {
      await this.db.execute('ALTER TABLE tontine_collections ADD COLUMN deliveryClientReference TEXT');
    }
  }

  private async ensureTontineSessionColumns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const info = await this.db.query('PRAGMA table_info(tontine_sessions)');
    const names = new Set((info.values || []).map((row: any) => row.name));
    for (const column of ['name', 'code', 'kind']) {
      if (!names.has(column)) {
        await this.db.execute(`ALTER TABLE tontine_sessions ADD COLUMN ${column} TEXT`);
      }
    }
  }

  private async ensureSyncV2Columns(): Promise<void> {
    if (!this.db) {
      return;
    }
    const standardCols: Array<[string, string]> = [
      ['serverId', 'INTEGER'],
      ['serverSeq', 'INTEGER NOT NULL DEFAULT 0'],
      ['syncState', "TEXT NOT NULL DEFAULT 'SYNCED'"],
      ['dirtyFields', 'TEXT'],
      ['deletedAt', 'TEXT']
    ];
    for (const { table } of SYNCED_LOCAL_TABLES) {
      const info = await this.db.query(`PRAGMA table_info(${table})`);
      const names = new Set((info.values || []).map((row: any) => row.name));
      if (names.size === 0) {
        continue;
      }
      for (const [col, def] of standardCols) {
        if (!names.has(col)) {
          await this.db.execute(`ALTER TABLE ${table} ADD COLUMN ${col} ${def}`);
        }
      }
    }
    const csiInfo = await this.db.query('PRAGMA table_info(commercial_stock_items)');
    const csiNames = new Set((csiInfo.values || []).map((row: any) => row.name));
    if (csiNames.size > 0) {
      const extraCols: Array<[string, string]> = [
        ['uid', 'TEXT'],
        ['serverId', 'INTEGER'],
        ['activityType', "TEXT DEFAULT 'CREDIT'"],
        ['serverSeq', 'INTEGER NOT NULL DEFAULT 0'],
        ['syncState', "TEXT NOT NULL DEFAULT 'SYNCED'"],
        ['deletedAt', 'TEXT']
      ];
      for (const [col, def] of extraCols) {
        if (!csiNames.has(col)) {
          await this.db.execute(`ALTER TABLE commercial_stock_items ADD COLUMN ${col} ${def}`);
        }
      }
      await this.db.execute('DROP INDEX IF EXISTS idx_csi_uid');
      await this.db.execute('CREATE UNIQUE INDEX IF NOT EXISTS idx_csi_uid ON commercial_stock_items(uid)');
    }
  }

  /**
   * ==========================================
   * TONTINE METHODS
   * ==========================================
   */

  /**
   * La synchro range une session sous son uid, le chargement direct sous son identifiant serveur :
   * sans fusion, elle apparaît deux fois et l'une des deux copies n'a aucun membre.
   */
  private async mergeDuplicateTontineSessions(): Promise<void> {
    if (!this.db) return;
    const pairs = await this.db.query(`
      SELECT copy.id AS copyId, synced.id AS syncedId
      FROM tontine_sessions copy
      JOIN tontine_sessions synced ON CAST(synced.serverId AS TEXT) = copy.id AND synced.id <> copy.id
    `);
    // Sans transaction : cette lecture peut tomber pendant une synchro, et SQLite n'en imbrique pas.
    // Les membres d'abord, la copie ensuite : interrompue, la fusion reprend à la lecture suivante.
    for (const { copyId, syncedId } of pairs.values ?? []) {
      for (const table of ['tontine_members', 'tontine_packs', 'tontine_stocks']) {
        await this.db.run(`UPDATE ${table} SET tontineSessionId = ? WHERE tontineSessionId = ?`, [syncedId, copyId], false);
      }
      await this.db.run('DELETE FROM tontine_sessions WHERE id = ?', [copyId], false);
    }
  }

  async saveTontineSession(session: any): Promise<void> {
    if (!this.db) throw new Error('Database not initialized.');
    // Déjà reçue par la synchro : on met à jour sa ligne au lieu d'en créer une seconde.
    const synced = await this.db.query(
      'SELECT id FROM tontine_sessions WHERE serverId = ? AND id <> ? LIMIT 1',
      [session.id, String(session.id)]
    );
    const localId = synced.values?.[0]?.id ?? String(session.id);
    const stmt = buildGuardedUpsert({
      table: 'tontine_sessions',
      pkColumn: 'id',
      columns: [
        'id', 'year', 'name', 'code', 'kind', 'startDate', 'endDate', 'status',
        'memberCount', 'totalCollected', 'societyShareAdjustmentMode',
        'isSync', 'syncDate', 'serverSeq', 'syncState', 'deletedAt'
      ],
      values: [
        localId, session.year, session.name ?? null, session.code ?? null, session.kind ?? null,
        session.startDate, session.endDate, session.status,
        session.memberCount ?? 0, session.totalCollected ?? 0, session.societyShareAdjustmentMode || 'DISABLED',
        1, new Date().toISOString(), session.serverSeq ?? 0, 'SYNCED', null
      ]
    });
    // Les sessions arrivent ensemble : une transaction par session se heurterait à la précédente.
    await this.db.run(stmt.statement!, stmt.values, false);
    await this.mergeDuplicateTontineSessions();
  }

  async getTontineSession(): Promise<any> {
    if (!this.db) throw new Error('Database not initialized.');
    await this.mergeDuplicateTontineSessions();
    const result = await this.db.query(`
      SELECT * FROM tontine_sessions
      ORDER BY CASE WHEN kind = 'ANNUAL' AND year = CAST(strftime('%Y','now') AS INTEGER) THEN 0 ELSE 1 END,
               CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END,
               year DESC, id DESC
      LIMIT 1
    `);
    return result.values?.[0] || null;
  }

  async listTontineSessions(): Promise<any[]> {
    if (!this.db) throw new Error('Database not initialized.');
    await this.mergeDuplicateTontineSessions();
    const result = await this.db.query(`
      SELECT * FROM tontine_sessions
      WHERE status IN ('ACTIVE', 'CLOSED')
      ORDER BY year DESC,
               CASE WHEN kind = 'ANNUAL' THEN 0 ELSE 1 END,
               startDate DESC
    `);
    return result.values || [];
  }

  async saveTontineMembers(members: any[]): Promise<void> {
    if (!this.db) throw new Error('Database not initialized.');
    if (!members.length) return;

    const now = new Date().toISOString();
    const set: capSQLiteSet[] = members.map(m => buildGuardedUpsert({
      table: 'tontine_members',
      pkColumn: 'id',
      columns: [
        'id', 'tontineSessionId', 'clientId', 'commercialUsername', 'totalContribution', 'deliveryStatus',
        'registrationDate', 'isLocal', 'isSync', 'syncDate', 'frequency', 'amount', 'notes',
        'updateScope', 'operationConsentCode', 'societyShare', 'availableContribution',
        'validatedMonths', 'currentMonthDays', 'societyShareOverride', 'societyShareStatus',
        'societyShareLocked', 'societyShareComputed', 'serverSeq', 'syncState', 'deletedAt'
      ],
      values: [
        String(m.id), m.tontineSessionId, m.clientId, m.commercialUsername, m.totalContribution ?? 0, m.deliveryStatus,
        m.registrationDate, m.isLocal ? 1 : 0, m.isSync ? 1 : 0, m.syncDate || now,
        m.frequency, m.amount, m.notes ?? null, m.updateScope || null, m.operationConsentCode || null,
        m.societyShare ?? 0, m.availableContribution ?? 0, m.validatedMonths ?? 0, m.currentMonthDays ?? 0,
        m.societyShareOverride ?? null, m.societyShareStatus || 'AUTO',
        m.societyShareLocked === true || m.societyShareLocked === 1 ? 1 : 0, m.societyShareComputed ?? null,
        m.serverSeq ?? 0, m.isSync === false ? 'DIRTY_CREATE' : 'SYNCED', null
      ]
    }));

    await this.db.executeSet(set);
    await this.reapplyPendingSocietyShares(members.map(m => String(m.id)));
  }

  /**
   * Part société saisie hors ligne et pas encore envoyée : l'import du serveur ne la connaît pas.
   * Elle est réappliquée (part, disponible) pour que la liste, la fiche et les reçus restent justes.
   */
  private async reapplyPendingSocietyShares(memberIds: string[]): Promise<void> {
    if (!this.db || memberIds.length === 0) {
      return;
    }
    try {
      const pending = await this.db.query('SELECT tontineMemberId, declaredSocietyShare FROM tontine_society_share_pending');
      const ids = new Set(memberIds);
      for (const row of (pending.values || []) as Array<{ tontineMemberId: string; declaredSocietyShare: number }>) {
        if (!ids.has(String(row.tontineMemberId))) {
          continue;
        }
        await this.db.run(
          `UPDATE tontine_members
              SET availableContribution = MAX(0, COALESCE(availableContribution, 0) + COALESCE(societyShare, 0) - ?),
                  societyShare = ?,
                  societyShareOverride = ?,
                  societyShareStatus = 'ADJUSTED'
            WHERE id = ? AND COALESCE(societyShareLocked, 0) = 0`,
          [row.declaredSocietyShare, row.declaredSocietyShare, row.declaredSocietyShare, row.tontineMemberId]
        );
      }
    } catch (error) {
      console.warn('Part société en attente non réappliquée après import', error);
    }
  }

  /**
   * Supprime en local les membres déjà synchronisés que le serveur ne renvoie plus
   * (ex. client réassigné à un autre commercial). Sans cela, ils restent affichés
   * comme « Client Inconnu » car leur client n'est plus téléchargé.
   *
   * Sécurités : on ne touche jamais aux membres locaux / non synchronisés, ni à ceux
   * qui ont des cotisations non synchronisées ou une livraison.
   *
   * @returns le nombre de membres supprimés
   */
  async purgeStaleSyncedTontineMembers(
    sessionId: string,
    commercialUsername: string,
    serverMemberIds: string[]
  ): Promise<number> {
    if (!this.db) throw new Error('Database not initialized.');
    if (!sessionId || !commercialUsername || serverMemberIds.length === 0) return 0;

    const serverIds = new Set(serverMemberIds.map(String));
    const local = await this.db.query(
      `SELECT id FROM tontine_members
       WHERE tontineSessionId = ? AND commercialUsername = ? AND isSync = 1 AND isLocal = 0`,
      [sessionId, commercialUsername]
    );
    const staleIds = (local.values || []).map((r: any) => String(r.id)).filter(id => !serverIds.has(id));

    let deleted = 0;
    for (const id of staleIds) {
      const blockers = await this.db.query(
        `SELECT
           (SELECT COUNT(*) FROM tontine_collections WHERE tontineMemberId = ? AND isSync = 0) AS unsyncedCollections,
           (SELECT COUNT(*) FROM tontine_deliveries WHERE tontineMemberId = ?) AS deliveries`,
        [id, id]
      );
      const row = blockers.values?.[0];
      if ((row?.unsyncedCollections ?? 0) > 0 || (row?.deliveries ?? 0) > 0) continue;

      await this.db.run('DELETE FROM tontine_member_amount_history WHERE tontineMemberId = ?', [id], false);
      await this.db.run('DELETE FROM tontine_collections WHERE tontineMemberId = ? AND isSync = 1', [id], false);
      await this.db.run('DELETE FROM tontine_members WHERE id = ? AND isSync = 1 AND isLocal = 0', [id], false);
      deleted++;
    }
    return deleted;
  }

  async getTontineMembers(sessionId: string, commercialUsername: string): Promise<any[]> {
    if (!this.db) throw new Error('Database not initialized.');

    let query = `
      SELECT tm.*, c.fullName as clientName, c.phone as clientPhone
      FROM tontine_members tm
      LEFT JOIN clients c ON tm.clientId = c.id
      WHERE tm.commercialUsername = ?
    `;

    const params = [commercialUsername];

    if (sessionId && sessionId.trim() !== '') {
      query += ` AND tm.tontineSessionId = ?`;
      params.push(sessionId);
    }

    const result = await this.db.query(query, params);
    return result.values || [];
  }

  async getTontineCollectionsByCommercial(commercialUsername: string): Promise<any[]> {
    if (!this.db) throw new Error('Database not initialized.');

    console.log('DatabaseService.getTontineCollectionsByCommercial: commercialUsername =', commercialUsername);

    // DIAGNOSTIC: Check total collections count
    const countQuery = 'SELECT COUNT(*) as total FROM tontine_collections';
    const countResult = await this.db.query(countQuery, []);
    console.log('DIAGNOSTIC: Total tontine_collections in DB:', countResult.values?.[0]?.total || 0);

    // DIAGNOSTIC: Check total members count
    const membersCountQuery = 'SELECT COUNT(*) as total FROM tontine_members';
    const membersCountResult = await this.db.query(membersCountQuery, []);
    console.log('DIAGNOSTIC: Total tontine_members in DB:', membersCountResult.values?.[0]?.total || 0);

    // DIAGNOSTIC: Check members for this commercial
    const commercialMembersQuery = 'SELECT COUNT(*) as total FROM tontine_members WHERE commercialUsername = ?';
    const commercialMembersResult = await this.db.query(commercialMembersQuery, [commercialUsername]);

    // DIAGNOSTIC: Sample some collections
    const sampleQuery = 'SELECT * FROM tontine_collections LIMIT 5';
    const sampleResult = await this.db.query(sampleQuery, []);

    // DIAGNOSTIC: Sample some members
    const sampleMembersQuery = 'SELECT id, commercialUsername FROM tontine_members LIMIT 5';
    const sampleMembersResult = await this.db.query(sampleMembersQuery, []);

    // Utilise JOIN pour supporter les données existantes (sans commercialUsername) et nouvelles
    const query = `
      SELECT tc.*
      FROM tontine_collections tc
      INNER JOIN tontine_members tm ON tc.tontineMemberId = tm.id
      WHERE tm.commercialUsername = ? OR tc.commercialUsername = ?
    `;


    const result = await this.db.query(query, [commercialUsername, commercialUsername]);

    console.log('DatabaseService.getTontineCollectionsByCommercial: Rows count:', result.values?.length || 0);

    return result.values || [];
  }

  async saveTontineCollections(collections: any[]): Promise<void> {
    if (!this.db) throw new Error('Database not initialized.');
    if (!collections.length) return;

    const now = new Date().toISOString();
    const set: capSQLiteSet[] = collections.map(c => buildGuardedUpsert({
      table: 'tontine_collections',
      pkColumn: 'id',
      columns: [
        'id', 'tontineMemberId', 'amount', 'collectionDate', 'commercialUsername',
        'isLocal', 'isSync', 'syncDate', 'isDeliveryCollection', 'notes',
        'operationConsentCode', 'confirmedAmount', 'societyShareAmount',
        'contributionMonth', 'advanceToNextMonth', 'serverSeq', 'syncState', 'deletedAt'
      ],
      values: [
        String(c.id), c.tontineMemberId, c.amount, c.collectionDate, c.commercialUsername,
        c.isLocal ? 1 : 0, c.isSync ? 1 : 0, c.syncDate || now,
        c.isDeliveryCollection ? 1 : 0, c.notes || null, c.operationConsentCode || null, c.confirmedAmount ?? null,
        c.societyShareAmount ?? 0, c.contributionMonth || null, c.advanceToNextMonth ? 1 : 0,
        c.serverSeq ?? 0, c.isSync === false ? 'DIRTY_CREATE' : 'SYNCED', null
      ]
    }));

    await this.db.executeSet(set);
  }

  /**
   * Collectes déjà synchronisées du commercial pour la session de l'année donnée : périmètre exact
   * de `GET /tontines/collections` (année de session, collecteur, collectes actives).
   */
  async getSyncedTontineCollectionIds(commercialUsername: string, sessionYear: number): Promise<string[]> {
    if (!this.db) throw new Error('Database not initialized.');
    if (!commercialUsername) return [];
    const result = await this.db.query(
      `SELECT tc.id
         FROM tontine_collections tc
         JOIN tontine_members tm ON CAST(tm.id AS TEXT) = CAST(tc.tontineMemberId AS TEXT)
         JOIN tontine_sessions s ON CAST(s.id AS TEXT) = CAST(tm.tontineSessionId AS TEXT)
        WHERE tc.isSync = 1 AND tc.isLocal = 0 AND tc.commercialUsername = ? AND CAST(s.year AS INTEGER) = ?`,
      [commercialUsername, sessionYear]
    );
    return (result.values || []).map((row: any) => String(row.id));
  }

  /**
   * Supprime des collectes synchronisées que le serveur ne renvoie plus (annulées, par ex. écart de
   * carnet accepté). Ne touche jamais une collecte locale non envoyée.
   */
  async deleteSyncedTontineCollections(ids: string[]): Promise<number> {
    if (!this.db) throw new Error('Database not initialized.');
    let deleted = 0;
    for (const id of ids) {
      const result = await this.db.run(
        'DELETE FROM tontine_collections WHERE id = ? AND isSync = 1 AND isLocal = 0',
        [id],
        false
      );
      deleted += result.changes?.changes ?? 0;
    }
    return deleted;
  }

  async getUnsyncedLocalCollectionIds(): Promise<string[]> {
    if (!this.db) throw new Error('Database not initialized.');
    const result = await this.db.query(
      'SELECT id FROM tontine_collections WHERE isLocal = 1 AND isSync = 0'
    );
    return (result.values || []).map((row: any) => String(row.id));
  }

  async getUnsyncedCollectionsTotals(): Promise<{ tontineMemberId: string, total: number }[]> {
    if (!this.db) throw new Error('Database not initialized.');
    const query = `
          SELECT tontineMemberId, SUM(amount) as total
          FROM tontine_collections
          WHERE isSync = 0
          GROUP BY tontineMemberId
      `;
    const result = await this.db.query(query);
    return result.values || [];
  }

  async saveTontineDeliveries(deliveries: any[]): Promise<void> {
    if (!this.db) throw new Error('Database not initialized.');
    deliveries = deliveries.filter(d => hasPersistableTontineDeliveryId(d?.id));
    if (!deliveries.length) return;
    deliveries = await this.withoutPendingLocalDeliver(deliveries);
    if (!deliveries.length) return;

    const queryItems = `
      INSERT INTO tontine_delivery_items(
            id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel
          ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          ON CONFLICT(id) DO UPDATE SET
            tontineDeliveryId = excluded.tontineDeliveryId,
            articleId = excluded.articleId,
            quantity = excluded.quantity,
            unitPrice = excluded.unitPrice,
            totalPrice = excluded.totalPrice,
            salePackMode = excluded.salePackMode,
            packCount = excluded.packCount,
            unitsPerPack = excluded.unitsPerPack,
            packLabel = excluded.packLabel
            `;

    const set: capSQLiteSet[] = [];
    const now = new Date().toISOString();

    for (const d of deliveries) {
      set.push(buildGuardedUpsert({
        table: 'tontine_deliveries',
        pkColumn: 'id',
        columns: [
          'id', 'reference', 'tontineMemberId', 'commercialUsername', 'requestDate', 'deliveryDate',
          'totalAmount', 'status', 'isLocal', 'isSync', 'syncDate', 'operationConsentCode',
          'needsDeliverSync', 'authenticityCode', 'plannedDeliveryDate', 'serverSeq', 'syncState', 'deletedAt'
        ],
        values: [
          String(d.id), d.reference || null, d.tontineMemberId, d.commercialUsername, d.requestDate, d.deliveryDate,
          d.totalAmount, d.status, d.isLocal ? 1 : 0, d.isSync ? 1 : 0, d.syncDate || now,
          d.operationConsentCode || null,
          d.needsDeliverSync ? 1 : 0,
          d.authenticityCode || null,
          d.plannedDeliveryDate || null,
          d.serverSeq ?? 0,
          d.isSync === false ? 'DIRTY_CREATE' : 'SYNCED',
          null
        ]
      }));

      if (d.items && d.items.length) {
        set.push({
          statement: 'DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?',
          values: [d.id]
        });
        for (const item of d.items) {
          set.push({
            statement: queryItems,
            values: [
              item.id, d.id, item.articleId, item.quantity, item.unitPrice, item.totalPrice,
              item.salePackMode || null, item.packCount || null, item.unitsPerPack || null, item.packLabel || null
            ]
          });
        }
      }
    }

    await this.db.executeSet(set);
  }

  /**
   * Une remise (needsDeliverSync = 1) ou une modification d'articles (needsItemsSync = 1) faite hors ligne
   * n'est pas encore sur le serveur : il renvoie l'ancienne commande. On garde la ligne locale tant que
   * l'envoi n'est pas fait, sauf si le serveur la dit déjà livrée.
   */
  private async withoutPendingLocalDeliver(deliveries: any[]): Promise<any[]> {
    const ids = deliveries.map(d => String(d.id));
    const placeholders = ids.map(() => '?').join(',');
    const result = await this.db!.query(
      `SELECT id FROM tontine_deliveries WHERE (needsDeliverSync = 1 OR needsItemsSync = 1) AND id IN (${placeholders})`,
      ids
    );
    const pending = new Set((result.values || []).map((row: any) => String(row.id)));
    if (pending.size === 0) {
      return deliveries;
    }
    return deliveries.filter(d => !pending.has(String(d.id))
      || String(d.status || '').toUpperCase() === 'DELIVERED');
  }

  async getTontineDeliveries(memberId: string, commercialUsername: string): Promise<any[]> {
    if (!this.db) throw new Error('Database not initialized.');

    let query = 'SELECT * FROM tontine_deliveries WHERE commercialUsername = ?';
    const params = [commercialUsername];

    if (memberId && memberId.trim() !== '') {
      query += ' AND tontineMemberId = ?';
      params.push(memberId);
    }

    // Get deliveries
    const deliveriesResult = await this.db.query(query, params);
    const deliveries = deliveriesResult.values || [];

    // Get items for each delivery
    for (const d of deliveries) {
      const itemsResult = await this.db.query('SELECT * FROM tontine_delivery_items WHERE tontineDeliveryId = ?', [d.id]);
      d.items = itemsResult.values || [];
    }

    return deliveries;
  }

  async saveTontineStocks(stocks: any[]): Promise<void> {
    if (!this.db) throw new Error('Database not initialized.');
    if (!stocks.length) return;

    const query = `
      INSERT INTO tontine_stocks(
        id, commercial, creditId, articleId, articleName, unitPrice,
        totalQuantity, availableQuantity, distributedQuantity, year, tontineSessionId
      ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        commercial = excluded.commercial,
        creditId = excluded.creditId,
        articleId = excluded.articleId,
        articleName = excluded.articleName,
        unitPrice = excluded.unitPrice,
        totalQuantity = excluded.totalQuantity,
        availableQuantity = excluded.availableQuantity,
        distributedQuantity = excluded.distributedQuantity,
        year = excluded.year,
        tontineSessionId = excluded.tontineSessionId
    `;

    const set: capSQLiteSet[] = stocks.map(s => ({
      statement: query,
      values: [
        s.id, s.commercial, s.creditId || null, s.articleId, s.articleName || null, s.unitPrice,
        s.totalQuantity, s.availableQuantity, s.distributedQuantity, s.year, s.tontineSessionId
      ]
    }));

    await this.db.executeSet(set);
  }

  // ==========================================
  // IMPROVED BACKUP RESTORATION SYSTEM
  // ==========================================

  /**
   * Core restoration logic using transactions and validation
   * Acts as the single source of truth for all restore operations
   */
  async restoreFromSql(sqlContent: string): Promise<RestoreResult> {
    if (!this.db) {
      throw new Error('Database not initialized.');
    }

    const startTime = Date.now();
    const monitor = new RestoreMonitor();
    // Use the injected validator
    const transactionManager = new TransactionManager(this.db);
    const integrityValidator = new DataIntegrityValidator(this.db);

    try {
      console.log(`🔄 Starting SQL restoration...`);

      if (!sqlContent || sqlContent.trim().length === 0) {
        throw new RestoreException('CRITICAL', '', 'SQL content is empty');
      }

      // Phase 1: Parse and validate SQL statements
      const validation = this.restoreValidator.validateBackupFile(sqlContent);
      if (!validation.isValid) {
        throw new RestoreException('CRITICAL', '', `Invalid backup format: ${validation.errors.join(', ')}`);
      }

      const statements = this.restoreValidator.parseSqlStatements(sqlContent);
      const expectedCounts = this.calculateExpectedCounts(statements);

      monitor.startMonitoring(statements.length);
      console.log(`📊 Parsed ${statements.length} SQL statements`);

      // Filet de sécurité : la sauvegarde est plus ancienne que la base courante. On garde donc une copie
      // de la base actuelle et on retient les saisies RM non envoyées pour les replacer après restauration.
      const unsyncedRmOps = await this.captureUnsyncedRmOps();
      await this.snapshotBeforeRestore();

      // Phase 2: Execute in transaction with monitoring
      await transactionManager.beginTransaction();

      // Désactiver temporairement les contraintes de clés étrangères pendant la restauration.
      // Indispensable : le script SQL effectue DELETE+INSERT table par table dans un ordre qui ne peut
      // pas satisfaire simultanément les contraintes parent→enfant et enfant→parent.
      // Les FK sont réactivées dans le bloc finally pour garantir leur remise en place même en cas d'erreur.
      await this.db!.execute('PRAGMA foreign_keys = OFF;');

      try {
        await this.executeStatementsWithProgress(statements, monitor);

        // Phase 3: Validate integrity before commit
        const integrityCheck = await integrityValidator.validateIntegrity(expectedCounts);

        if (integrityCheck.isValid) {
          await transactionManager.commitTransaction();
          console.log('✅ Transaction committed successfully');
        } else {
          console.warn('⚠️ Integrity check failed:', integrityCheck.summary);
          // Decided policy: Commit anyway if only counts mismatch? Or strictly rollback?
          // Given the requirement "gerer bien des erreur", safety is key.
          await transactionManager.rollbackTransaction();
          throw new RestoreException('CRITICAL', '', 'Integrity check failed: ' + integrityCheck.summary);
        }

        await this.reinjectUnsyncedRmOps(unsyncedRmOps);

        const duration = Date.now() - startTime;
        const result = monitor.generateReport();
        result.duration = duration;
        result.integrityCheck = integrityCheck;

        console.log(`🎉 Restoration completed in ${duration}ms: ${result.successfulStatements}/${result.totalStatements} successful`);
        await notifyRmDataRestored();

        return result;

      } catch (innerError: any) {
        // Capture inner execution errors
        if (innerError instanceof RestoreException) throw innerError;
        throw new RestoreException('CRITICAL', '', innerError.message || 'Error executing statements');
      }

    } catch (error: any) {
      await transactionManager.rollbackTransaction();
      console.error('❌ Restoration failed:', error);

      const duration = Date.now() - startTime;
      const restoreError = error instanceof RestoreException
        ? error
        : new RestoreException('CRITICAL', '', error.message || 'Unexpected error');

      return {
        success: false,
        totalStatements: monitor ? monitor.generateReport().totalStatements : 0,
        successfulStatements: monitor ? monitor.generateReport().successfulStatements : 0,
        failedStatements: monitor ? monitor.generateReport().failedStatements + 1 : 1,
        errors: [restoreError],
        duration: duration,
        tablesRestored: [],
        integrityCheck: { isValid: false, results: [], summary: 'Restoration failed' }
      };
    } finally {
      // Réactiver les contraintes de clés étrangères dans tous les cas (succès, erreur, rollback).
      try {
        await this.db!.execute('PRAGMA foreign_keys = ON;');
      } catch (pragmaError) {
        console.warn('⚠️ Failed to re-enable foreign keys after restore:', pragmaError);
      }
    }
  }

  /** Saisies RM non envoyées de la base courante (pour l'instantané). */
  exportUnsyncedRmOps(): Promise<RmOfflineOpRow[]> {
    return this.captureUnsyncedRmOps();
  }

  /** Replace des saisies RM (instantané) dans les files puis recharge celles-ci en mémoire. */
  async importRmOpRows(rows: RmOfflineOpRow[]): Promise<void> {
    await this.reinjectUnsyncedRmOps(planRmOpsReinjection(rows));
    await notifyRmDataRestored();
  }

  /** Saisies RM non envoyées de la base courante (illisible = on n'en retient aucune, sans bloquer). */
  private async captureUnsyncedRmOps(): Promise<RmOfflineOpRow[]> {
    try {
      const result = await this.db!.query(
        'SELECT queue_key, local_id, payload, is_sync, sync_error_id FROM rm_offline_ops WHERE is_sync = 0'
      );
      return planRmOpsReinjection((result.values ?? []) as RmOfflineOpRow[]);
    } catch (error) {
      console.warn('Capture des saisies RM avant restauration impossible:', error);
      return [];
    }
  }

  /** Replace les saisies non envoyées capturées avant la restauration (la version courante l'emporte). */
  private async reinjectUnsyncedRmOps(rows: RmOfflineOpRow[]): Promise<void> {
    if (!rows.length) {
      return;
    }
    try {
      for (const row of rows) {
        await this.db!.run(
          'DELETE FROM rm_offline_ops WHERE queue_key = ? AND local_id = ?',
          [row.queue_key, row.local_id]
        );
        await this.db!.run(
          `INSERT INTO rm_offline_ops (queue_key, local_id, payload, is_sync, sync_error_id, position)
           VALUES (?, ?, ?, 0, ?, (SELECT COALESCE(MAX(position), -1) + 1 FROM rm_offline_ops WHERE queue_key = ?))`,
          [row.queue_key, row.local_id, row.payload, row.sync_error_id ?? null, row.queue_key]
        );
      }
      console.log(`${rows.length} saisie(s) RM non envoyée(s) conservée(s) après restauration`);
    } catch (error) {
      console.error('Réinjection des saisies RM après restauration impossible:', error);
    }
  }

  /** Copie de la base courante avant d'écraser quoi que ce soit (db-prerestore-*, 3 conservées). */
  private async snapshotBeforeRestore(): Promise<void> {
    try {
      const data = await this.exportDatabase();
      const folderPath = 'elykia';
      await Filesystem.mkdir({ path: folderPath, directory: Directory.Documents, recursive: true })
        .catch(() => undefined);
      const stamp = new Date().toISOString().replace(/[:.]/g, '-');
      await Filesystem.writeFile({
        path: `${folderPath}/db-prerestore-${stamp}.sql`,
        data,
        directory: Directory.Documents,
        encoding: Encoding.UTF8
      });
      const listing = await Filesystem.readdir({ path: folderPath, directory: Directory.Documents });
      const old = listing.files
        .map(file => (typeof file === 'string' ? file : file.name))
        .filter(name => /^db-prerestore-.*\.sql$/.test(name))
        .sort();
      for (const name of old.slice(0, Math.max(0, old.length - 3))) {
        await Filesystem.deleteFile({ path: `${folderPath}/${name}`, directory: Directory.Documents });
      }
    } catch (error) {
      console.warn('Copie de sécurité avant restauration impossible:', error);
    }
  }

  /** Sauvegardes db-backup-* les plus récentes d'abord (chemins relatifs à Documents). */
  async listBackupFiles(limit = 5): Promise<string[]> {
    try {
      const folderPath = 'elykia';
      const result = await Filesystem.readdir({ path: folderPath, directory: Directory.Documents });
      return result.files
        .map(file => (typeof file === 'string' ? file : file.name))
        .filter(name => name.startsWith('db-backup-') && name.endsWith('.sql'))
        .sort((a, b) => b.localeCompare(a))
        .slice(0, limit)
        .map(name => `${folderPath}/${name}`);
    } catch (error) {
      console.error('Error listing backup files:', error);
      return [];
    }
  }

  /** Contenu d'une sauvegarde (null si illisible). */
  async readBackupFile(path: string): Promise<string | null> {
    try {
      const result = await Filesystem.readFile({ path, directory: Directory.Documents, encoding: Encoding.UTF8 });
      return typeof result.data === 'string' ? result.data : null;
    } catch {
      return null;
    }
  }

  /**
   * Helper to execute parsed statements
   */
  private async executeStatementsWithProgress(statements: SqlStatement[], monitor: RestoreMonitor): Promise<void> {
    let errorCount = 0;

    for (let i = 0; i < statements.length; i++) {
      const statement = statements[i];

      try {
        await this.db!.run(statement.content);
        monitor.updateProgress(i + 1, errorCount, statement.table);

        if (i > 0 && i % 100 === 0) {
          console.log(`📈 Progress: ${i + 1}/${statements.length} statements processed`);
        }

      } catch (error: any) {
        const severity = this.classifyError(error);
        const restoreError: RestoreError = {
          type: severity,
          statement: statement.content,
          error: error.message || 'Unknown DB error',
          table: statement.table,
          lineNumber: statement.lineNumber
        };

        monitor.recordError(restoreError);

        if (severity === 'CRITICAL') {
          throw new RestoreException(severity, statement.content, error.message, statement.table, statement.lineNumber);
        }

        errorCount++;
        console.warn(`⚠️ Non-critical error in statement ${i + 1} (${statement.table}):`, error.message);
      }
    }
  }

  /**
   * Restore from a file path (legacy/auto-found)
   */
  async restoreFromBackup(backupFilePath: string): Promise<RestoreResult> {
    try {
      console.log(`📂 Reading backup file from: ${backupFilePath}`);
      const result = await Filesystem.readFile({
        path: backupFilePath,
        directory: Directory.Documents,
        encoding: Encoding.UTF8
      });
      const sqlContent = result.data as string;
      return this.restoreFromSql(sqlContent);
    } catch (error: any) {
      console.error('Failed to read backup file for restore:', error);
      throw new Error(`Failed to read backup file: ${error.message}`);
    }
  }

  /**
   * Restore from manually selected file via SAF
   */
  async restoreFromManualSelection(): Promise<RestoreResult> {
    try {
      const selectedFile = await this.selectBackupFileManually();

      if (!selectedFile) {
        throw new Error('No backup file selected');
      }

      console.log(`📂 Processing manual selection: ${selectedFile.path}`);
      return this.restoreFromSql(selectedFile.content);

    } catch (error: any) {
      console.error('❌ Error in manual restoration flow:', error);
      throw error;
    }
  }

  private classifyError(error: any): 'CRITICAL' | 'WARNING' | 'INFO' {
    const errorMessage = (error.message || '').toLowerCase();

    // Define error patterns
    if (errorMessage.includes('syntax error') || errorMessage.includes('no such table')) {
      return 'CRITICAL';
    }

    if (errorMessage.includes('unique constraint failed')) {
      // Often acceptable in restoration if we are overwriting/merging
      return 'WARNING';
    }

    if (errorMessage.includes('foreign key constraint failed')) {
      return 'CRITICAL';
    }

    if (errorMessage.includes('database is locked')) {
      return 'CRITICAL';
    }

    return 'WARNING';
  }

  private calculateExpectedCounts(statements: SqlStatement[]): TableCounts {
    const counts: TableCounts = {};
    for (const statement of statements) {
      if (statement.type === 'INSERT') {
        const table = statement.table || 'unknown';
        counts[table] = (counts[table] || 0) + 1;
      }
    }
    return counts;
  }

  // ==================== DEPENDENCY MANAGEMENT ====================

  /**
   * Récupérer les distributions non synchronisées
   */
  async getUnsyncedDistributions(): Promise<Distribution[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `SELECT * FROM distributions WHERE isSync = 0 AND isLocal = 1`;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  /**
   * Récupérer les clients synchronisés
   */
  async getSyncedClients(): Promise<Client[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT *, COALESCE(fullName, firstname || ' ' || lastname) as name
      FROM clients
      WHERE isSync = 1
    `;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  /**
   * Récupérer les distributions synchronisées
   */
  async getSyncedDistributions(): Promise<Distribution[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT d.*, d.totalAmount as amount, d.reference,
      COALESCE(c.fullName, c.firstname || ' ' || c.lastname) as clientName
      FROM distributions d
      LEFT JOIN clients c ON d.clientId = c.id
      WHERE d.isSync = 1
    `;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }



  /**
   * Récupérer les membres tontine synchronisés
   */
  async getSyncedTontineMembers(): Promise<any[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT tm.*, COALESCE(c.fullName, c.firstname || ' ' || c.lastname) as name
      FROM tontine_members tm
      LEFT JOIN clients c ON tm.clientId = c.id
      WHERE tm.isSync = 1
    `;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  /**
   * Récupérer les collectes tontine non synchronisées
   */
  async getUnsyncedTontineCollections(): Promise<any[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `
      SELECT tc.*,
      COALESCE(c.fullName, (COALESCE(c.firstname, '') || ' ' || COALESCE(c.lastname, ''))) as clientName,
      tm.id as _debug_tmId,
      c.id as _debug_clientId
      FROM tontine_collections tc
      LEFT JOIN tontine_members tm ON tc.tontineMemberId = tm.id
      LEFT JOIN clients c ON tm.clientId = c.id
      WHERE tc.isSync = 0 AND tc.isLocal = 1
    `;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  /**
   * Récupérer les livraisons tontine non synchronisées
   */
  async getUnsyncedTontineDeliveries(): Promise<any[]> {
    if (!this.db) {
      console.error('Database not initialized.');
      return [];
    }
    const sql = `SELECT * FROM tontine_deliveries WHERE isSync = 0 AND isLocal = 1`;
    const ret = await this.db.query(sql);
    return ret.values || [];
  }

  /**
   * Mettre à jour l'ID du client pour une distribution
   */
  async updateDistributionClientId(distributionId: string, newClientId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const sql = `UPDATE distributions SET clientId = ? WHERE id = ?`;
    await this.db.run(sql, [newClientId, distributionId]);
    console.log(`Distribution ${distributionId} updated with new clientId: ${newClientId}`);
  }

  /**
   * Mettre à jour l'ID de la distribution pour un recouvrement
   */
  async updateRecoveryDistributionId(recoveryId: string, newDistributionId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const sql = `UPDATE recoveries SET distributionId = ? WHERE id = ?`;
    await this.db.run(sql, [newDistributionId, recoveryId]);
    console.log(`Recovery ${recoveryId} updated with new distributionId: ${newDistributionId}`);
  }

  /**
   * Mettre à jour l'ID du client pour un membre tontine
   */
  async updateTontineMemberClientId(memberId: string, newClientId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const sql = `UPDATE tontine_members SET clientId = ? WHERE id = ?`;
    await this.db.run(sql, [newClientId, memberId]);
    console.log(`Tontine member ${memberId} updated with new clientId: ${newClientId}`);
  }

  /**
   * Mettre à jour l'ID du membre pour une collecte tontine
   */
  async updateTontineCollectionMemberId(collectionId: string, newMemberId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const sql = `UPDATE tontine_collections SET memberId = ? WHERE id = ?`;
    await this.db.run(sql, [newMemberId, collectionId]);
    console.log(`Tontine collection ${collectionId} updated with new memberId: ${newMemberId}`);
  }

  /**
   * Mettre à jour l'ID du membre pour une livraison tontine
   */
  async updateTontineDeliveryMemberId(deliveryId: string, newMemberId: string): Promise<void> {
    if (!this.db) {
      console.error('Database not initialized.');
      return;
    }
    const sql = `UPDATE tontine_deliveries SET memberId = ? WHERE id = ?`;
    await this.db.run(sql, [newMemberId, deliveryId]);
    console.log(`Tontine delivery ${deliveryId} updated with new memberId: ${newMemberId}`);
  }

  // ========== Méthodes de comptage pour la validation de l'initialisation ==========

  /**
   * Compte le nombre de clients pour un commercial
   */
  async countClients(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM clients WHERE commercial = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre de distributions pour un commercial
   */
  async countDistributions(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM distributions WHERE commercialId = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre de recouvrements pour un commercial (N derniers jours)
   */
  async countRecoveries(commercialUsername: string, days: number = 30): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const daysAgo = new Date();
    daysAgo.setDate(daysAgo.getDate() - days);
    const dateFrom = daysAgo.toISOString();

    const sql = `SELECT COUNT(*) as count FROM recoveries WHERE commercialId = ? AND createdAt >= ?`;
    const result = await this.db.query(sql, [commercialUsername, dateFrom]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre de membres de tontine pour un commercial
   */
  async countTontineMembers(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM tontine_members WHERE commercialUsername = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre de collectes de tontine pour un commercial (N derniers jours)
   */
  async countTontineCollections(commercialUsername: string, days: number = 30): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const daysAgo = new Date();
    daysAgo.setDate(daysAgo.getDate() - days);
    const dateFrom = daysAgo.toISOString();

    const sql = `SELECT COUNT(*) as count FROM tontine_collections WHERE commercialUsername = ? AND collectionDate >= ?`;
    const result = await this.db.query(sql, [commercialUsername, dateFrom]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre de livraisons de tontine pour un commercial (N derniers jours)
   */
  async countTontineDeliveries(commercialUsername: string, days: number = 30): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const daysAgo = new Date();
    daysAgo.setDate(daysAgo.getDate() - days);
    const dateFrom = daysAgo.toISOString();

    const sql = `SELECT COUNT(*) as count FROM tontine_deliveries WHERE commercialUsername = ? AND requestDate >= ?`;
    const result = await this.db.query(sql, [commercialUsername, dateFrom]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre total d'articles
   */
  async countArticles(): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM articles`;
    const result = await this.db.query(sql, []);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre total de localités
   */
  async countLocalities(): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM localities`;
    const result = await this.db.query(sql, []);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte le nombre d'items (lignes) dans le stock tontine pour un commercial
   */
  async countTontineStockItems(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM tontine_stocks WHERE commercial = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte la quantité totale disponible dans le stock tontine pour un commercial
   */
  async countTontineStockAvailable(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COALESCE(SUM(availableQuantity), 0) as total FROM tontine_stocks WHERE commercial = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].total : 0;
  }

  /**
   * Compte le nombre d'items (lignes) dans le stock commercial pour un commercial
   * Validation basée sur le stock actuel (commercial_stock_items)
   */
  async countCommercialStockItems(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COUNT(*) as count FROM commercial_stock_items WHERE commercialUsername = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].count : 0;
  }

  /**
   * Compte la quantité totale restante dans le stock commercial
   * Validation basée sur le stock actuel (commercial_stock_items)
   */
  async countCommercialStockRemaining(commercialUsername: string): Promise<number> {
    if (!this.db) {
      console.error('Database not initialized.');
      return 0;
    }
    const sql = `SELECT COALESCE(SUM(quantityRemaining), 0) as total FROM commercial_stock_items WHERE commercialUsername = ?`;
    const result = await this.db.query(sql, [commercialUsername]);
    return result.values && result.values.length > 0 ? result.values[0].total : 0;
  }

  async replaceFinanceMirror(
    commercialUsername: string,
    creditBalance: number,
    deposits: { id: number; businessDate: string; amount: number; receiptNumber: string; authenticityCode: string; status: string }[],
    gaps: { id: number; businessDate: string; remaining: number; status: string; deferUntil: string | null; note: string | null }[]
  ): Promise<void> {
    if (!this.db) {
      return;
    }
    // Une seule transaction : si une ligne échoue, l'ancienne copie reste intacte.
    const sqlSet: { statement: string; values: any[] }[] = [
      { statement: 'DELETE FROM finance_deposit_copy WHERE commercialUsername = ?', values: [commercialUsername] },
      { statement: 'DELETE FROM finance_gap_copy WHERE commercialUsername = ?', values: [commercialUsername] },
      {
        statement: 'INSERT OR REPLACE INTO finance_credit_copy (commercialUsername, balance) VALUES (?, ?)',
        values: [commercialUsername, creditBalance ?? 0],
      },
    ];
    for (const deposit of deposits) {
      sqlSet.push({
        statement: `INSERT OR REPLACE INTO finance_deposit_copy
          (id, commercialUsername, businessDate, amount, receiptNumber, authenticityCode, status)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
        values: [deposit.id, commercialUsername, deposit.businessDate, deposit.amount, deposit.receiptNumber, deposit.authenticityCode, deposit.status],
      });
    }
    for (const gap of gaps) {
      sqlSet.push({
        statement: `INSERT OR REPLACE INTO finance_gap_copy
          (id, commercialUsername, businessDate, remaining, status, deferUntil, note)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
        values: [gap.id, commercialUsername, gap.businessDate, gap.remaining, gap.status, gap.deferUntil, gap.note],
      });
    }
    await this.db.executeSet(sqlSet);
  }

  async listFinanceDeposits(commercialUsername: string): Promise<any[]> {
    if (!this.db) {
      return [];
    }
    const result = await this.db.query(
      'SELECT * FROM finance_deposit_copy WHERE commercialUsername = ? ORDER BY businessDate DESC',
      [commercialUsername]
    );
    return result.values ?? [];
  }

  async listFinanceGaps(commercialUsername: string): Promise<any[]> {
    if (!this.db) {
      return [];
    }
    const result = await this.db.query(
      'SELECT * FROM finance_gap_copy WHERE commercialUsername = ? ORDER BY businessDate DESC',
      [commercialUsername]
    );
    return result.values ?? [];
  }

  async financeCreditBalance(commercialUsername: string): Promise<number> {
    if (!this.db) {
      return 0;
    }
    const result = await this.db.query(
      'SELECT balance FROM finance_credit_copy WHERE commercialUsername = ?',
      [commercialUsername]
    );
    return result.values && result.values.length > 0 ? Number(result.values[0].balance) : 0;
  }

  async localDue(commercialUsername: string, day: string): Promise<{ credit: number; tontine: number; membershipFee: number }> {
    if (!this.db) {
      return { credit: 0, tontine: 0, membershipFee: 0 };
    }
    const credit = await this.db.query(
      // Même règle que le registre du serveur : l'encaissé plus le reliquat généré, moins le reliquat utilisé.
      `SELECT COALESCE(SUM(amount + COALESCE(reliquatGeneratedAmount, 0) - COALESCE(reliquatUsedAmount, 0)), 0) AS total
       FROM recoveries
       WHERE commercialId = ? AND substr(paymentDate, 1, 10) = ?`,
      [commercialUsername, day]
    );
    const tontine = await this.db.query(
      `SELECT COALESCE(SUM(amount), 0) AS total FROM tontine_collections
       WHERE commercialUsername = ? AND substr(collectionDate, 1, 10) = ?`,
      [commercialUsername, day]
    );
    const membershipFee = await this.db.query(
      `SELECT COALESCE(SUM(membershipFeeAmount), 0) AS total FROM tontine_members
       WHERE commercialUsername = ? AND substr(registrationDate, 1, 10) = ?`,
      [commercialUsername, day]
    );
    return {
      credit: credit.values && credit.values.length > 0 ? Number(credit.values[0].total) : 0,
      tontine: tontine.values && tontine.values.length > 0 ? Number(tontine.values[0].total) : 0,
      membershipFee: membershipFee.values && membershipFee.values.length > 0 ? Number(membershipFee.values[0].total) : 0,
    };
  }

  async saveLocalDaySheet(row: {
    commercialUsername: string;
    businessDate: string;
    creditAmount: number;
    tontineAmount: number;
    membershipFeeAmount?: number;
    note: string;
    synced: number;
  }): Promise<void> {
    if (!this.db) {
      return;
    }
    await this.db.run(
      `INSERT OR REPLACE INTO finance_day_sheet_local
        (businessDate, commercialUsername, creditAmount, tontineAmount, adhesionAmount, fieldControlAmount, tontineMembershipFeeAmount, note, signedAt, synced)
       VALUES (?, ?, ?, ?, 0, 0, ?, ?, ?, ?)`,
      [row.businessDate, row.commercialUsername, row.creditAmount, row.tontineAmount, row.membershipFeeAmount ?? 0, row.note, new Date().toISOString(), row.synced]
    );
  }

  async listUnsyncedDaySheets(commercialUsername: string): Promise<any[]> {
    if (!this.db) {
      return [];
    }
    const result = await this.db.query(
      'SELECT * FROM finance_day_sheet_local WHERE commercialUsername = ? AND synced = 0',
      [commercialUsername]
    );
    return result.values ?? [];
  }

  /** @param state 1 = reçue par le serveur, 2 = refusée par le serveur (journée close) : elle ne repart plus. */
  async markDaySheetSynced(commercialUsername: string, businessDate: string, state: 1 | 2 = 1): Promise<void> {
    if (!this.db) {
      return;
    }
    await this.db.run(
      'UPDATE finance_day_sheet_local SET synced = ? WHERE commercialUsername = ? AND businessDate = ?',
      [state, commercialUsername, businessDate]
    );
  }
}
