/** Schéma mobile en production (`main`, SQLite v46) : point de départ du test de mise à jour. Ne pas modifier. */
export const SCHEMA_V46 = `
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
            syncHash TEXT
        );

        -- Table des paramètres globaux
        CREATE TABLE IF NOT EXISTS parameters (
            key TEXT PRIMARY KEY,
            value TEXT,
            description TEXT,
            syncDate DATETIME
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
            packagingType TEXT,
            unitsPerPackage INTEGER,
            unitsPerHalfPackage INTEGER,
            wholesaleSalePrice REAL,
            halfWholesaleSalePrice REAL,
            stockQuantity INTEGER,
            warehouseStock INTEGER,
            warehouseStockAt TEXT,
            state TEXT DEFAULT 'ENABLED',
            isSync BOOLEAN DEFAULT 0,
            lastUpdate DATETIME,
            syncHash TEXT
        );

        CREATE TABLE IF NOT EXISTS article_sale_packs (
            articleId TEXT NOT NULL,
            quantity INTEGER NOT NULL,
            salePrice REAL NOT NULL,
            PRIMARY KEY (articleId, quantity)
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
            tontineCollector TEXT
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
            carnetVerifiedBy TEXT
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
            articleName TEXT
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

        -- Table de mapping des IDs locaux vers serveur
        CREATE TABLE IF NOT EXISTS id_mappings (
            localId TEXT NOT NULL,
            serverId TEXT NOT NULL,
            entityType TEXT NOT NULL, -- 'client', 'distribution', 'recovery', 'account'
            syncDate DATETIME DEFAULT CURRENT_TIMESTAMP,
            PRIMARY KEY (localId, entityType)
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
            startDate TEXT,
            endDate TEXT,
            status TEXT,
            memberCount INTEGER,
            totalCollected REAL,
            societyShareAdjustmentMode TEXT,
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
            linkedDeliveryId TEXT,
            linkedDeliveryReference TEXT,
            notes TEXT,
            operationConsentCode TEXT,
            confirmedAmount REAL,
            societyShareAmount REAL DEFAULT 0 CHECK(TYPEOF(societyShareAmount) IN ('integer', 'real') OR societyShareAmount IS NULL),
            contributionMonth TEXT,
            advanceToNextMonth BOOLEAN DEFAULT 0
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
            FOREIGN KEY(tontineMemberId) REFERENCES tontine_members(id)
            -- IMPORTANT:
            -- Pas de contrainte FOREIGN KEY(tontineMemberId) ici non plus, même raison que ci-dessus.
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
            packLabel TEXT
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
