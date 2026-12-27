# Plan d'Architecture — Refonte de l'Initialisation Offline et de la Synchronisation Mobile (Sync Engine v2)

## 1. Objectif & Audit factuel de l'existant

L'objectif est de remplacer l'architecture actuelle d'initialisation offline et de synchronisation mobile par un **moteur de synchronisation moderne, déterministe, incrémental, sans `syncHash` et sans `id_mappings`**, couvrant à la fois le **Mobile** (Ionic 9 / Angular 21 / Capacitor SQLite) et le **Backend** (Spring Boot 4 / Spring Modulith / PostgreSQL 15).

### 1.1 Diagnostic précis des limites actuelles dans le dépôt

| Problème constaté | Preuves dans le code actuel | Impact terrain & maintenance |
|---|---|---|
| **1. Le faux `syncHash` (base64 JSON) et des mises à jour silencieusement ignorées** | [`BaseRepository.generateHash`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/base.repository.ts#L57-L66) et [`DatabaseService.generateHash`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/database.service.ts#L174-L183) font `btoa(JSON.stringify(filteredData))`. Dans [`DistributionRepository.saveAll`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/distribution.repository.ts#L24-L48), le hash ignore `paidAmount`, `remainingAmount`, `advance` et `carnetVerified`. | Charge toute la table en RAM (`SELECT id, syncHash`) à chaque lot ; plante sur Unicode (`btoa`) ; un paiement fait en agence ou via Espace Client peut ne **jamais** mettre à jour le solde du crédit sur le téléphone. |
| **2. Cinq stratégies d'UPSERT contradictoires + duplication massive** | `ArticleRepository`/`AccountRepository`/`DistributionRepository` (SELECT + hash + INSERT/UPDATE séparés) ; [`ClientRepository.saveAll`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/client.repository.ts#L82-L136) et [`LocalityRepository.saveAll`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/locality.repository.ts#L37-L47) (`ON CONFLICT DO UPDATE` sans garde `WHERE` sur les lignes dirty) ; [`RecoveryRepository`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/recovery.repository.ts#L33), [`TontineMemberRepository`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/tontine-member.repository.ts#L22), [`TontineCollectionRepository`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/tontine-collection.repository.ts#L81) (`INSERT OR REPLACE`). En parallèle, [`DatabaseService`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/database.service.ts) (3 735 lignes) duplique `saveArticles`, `saveDistributions*`, `saveAccounts`, `saveTontine*`. | `INSERT OR REPLACE` exécute un **`DELETE` implicite + `INSERT`** qui détruit les colonnes omises (ex. `tontinePackId`, `formulaType`, `packName`, `packPrice` dans `TontineMemberRepository.saveAll`, ou `warehouseStock`/`adhesionsJson`), viole les FK et écrase aveuglément une modification locale non poussée. |
| **3. Le cauchemar du `id_mappings` & des réécritures en cascade (`PK rewriting`)** | Une création hors ligne reçoit un UUID dans `id`, puis `markAsSynced(localId, serverId)` réécrit `id` en place et cascade manuellement vers toutes les tables enfants ([`DistributionRepository.markAsSynced`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/distribution.repository.ts#L213-L230), [`TontineMemberRepository.markAsSynced`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/repositories/tontine-member.repository.ts#L55-L63)). Les `FOREIGN KEY` ont dû être **commentées** dans [`DatabaseService.createTables`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/database.service.ts#L350-L660) pour éviter `SQLITE_CONSTRAINT_FOREIGNKEY (787)`. | Source #1 des doublons (`uuid` + `serverId` côte à côte), orphelins, pertes de rattachement sur cascades à 3–4 niveaux (`Client → Distribution → Recovery`, `Client → TontineMember → TontineCollection/Delivery`), et prolifération de rustines (`id_mappings`, `getServerId()`, `reconcileIncomingServer*`, `healSyncedLocalDuplicates`, `purgeSyncedOrphans`, `SyncDependencyMatcherService`). |
| **4. Initialisation « Purge & Full Pull » destructrice** | [`InitialLoadingPage`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/features/initial-loading/initial-loading.page.ts#L37-L55) (17 étapes), [`ClientService.fetchPageAndSave`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/client.service.ts#L232-L240) (`deleteSyncedForReinit`), [`DistributionService.initializeDistributions`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/distribution.service.ts#L109-L111) (`deleteSyncedDistributions`), [`SyncOrchestratorService`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/sync/sync-orchestrator.service.ts#L184-L233) (`cleanTontineData` + `RollbackManagerService`). | Retélécharge **100 %** du portefeuille chaque jour sur 3G/4G instable ; coupure réseau après purge = base amputée ; nécessite [`InitializationValidationService`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/initialization-validation.service.ts#L21-L23) avec des tolérances arbitraires (5 % / 1 %). |
| **5. Absence d'Outbox transactionnel & d'idempotence bout-en-bout** | [`SyncMasterService`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/sync-master.service.ts#L123-L236) enchaîne 12 services ad hoc avec des tableaux `failedClientIds` en mémoire et 10+ flags dispersés (`isLocal`, `isSync`, `updated*`, `pendingRenewal`, `needsDeliverSync`, `needsItemsSync`). [`OnlineFirstWriteCoordinator`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/online-first-write.coordinator.ts) duplique le chemin online vs offline. [`SynchronizationService`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/synchronization.service.ts) legacy reste injecté dans 4 fichiers. | Si la connexion coupe *après* commit serveur et *avant* réception de la réponse HTTP, le retry peut créer des doublons ; [`MobileController.syncReliquats`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/bootstrap/web/MobileController.java#L134-L152) envoie un total absolu au lieu d'un delta ; le module RM a dû bâtir sa propre file séparée ([`RmOfflineOpsQueueStore`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/rm/rm-offline-ops-queue.base.ts)). |
| **6. Zéro révision serveur monotone ni gestion de conflits** | [`BaseEntity`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/entities/entity/BaseEntity.java#L55-L60) possède `DATE_MOD` (`@JsonIgnore`), sans curseur monotone ni tombstones de réaffectation/archivage. | Impossible de savoir de façon fiable si le serveur a avancé sans comparer toute la ligne ni de détecter un archivage/relais portefeuille sans purge complète. |

---

## 2. Architecture Cible : Sync Engine v2 (6 Piliers)

Sans se laisser limiter par l'existant, l'architecture cible repose sur un moteur de synchronisation de niveau production **100 % natif à PostgreSQL 15 + Spring Boot 4 + Capacitor SQLite** (aucune brique infra externe à opérer sur Contabo).

```mermaid
flowchart TB
    subgraph Mobile["Mobile ELYKIA (Ionic 9 / Angular 21 / SQLite WAL)"]
        UI["Ecrans Commercial & RM (NgRx / Signals)"]
        Write["Write Facade (1 seul chemin local-first)"]
        SQLite[("SQLite Local (WAL + FK ON)<br/>PK & FK = sync_uid (UUID immuable)<br/>Zéro id_mappings, zéro PK rewriting<br/>server_seq + sync_state + sync_outbox + sync_cursors")]
        Engine["SyncEngine Unique<br/>(Push Batch + Pull Delta + Fast-Path)"]
        UI --> Write
        Write -->|"Transaction SQLite atomique<br/>(Projection + Outbox)"| SQLite
        Write -.->|"Fast-Path si en ligne"| Engine
        Engine <-->|"Guarded UPSERT / Tombstones / Ack"| SQLite
    end

    subgraph Backend["Backend Spring Modulith (Module CLOSED: mobilesync)"]
        Cap["GET /api/v2/mobile/sync/capabilities"]
        Boot["GET /api/v2/mobile/sync/bootstrap"]
        Pull["GET /api/v2/mobile/sync/pull?cursor=N"]
        Push["POST /api/v2/mobile/sync/push"]
        Media["POST /api/v2/mobile/sync/media"]
        Domains["Modules metier (client, sale, tontine,<br/>inventory, commercialstock, carnet, payroll)"]
        PG[("PostgreSQL 15<br/>Tables metier: id BIGINT (interne) + sync_uid UUID UNIQUE<br/>mobile_sync_event (seq BIGSERIAL, xid8)<br/>mobile_mutation_receipt (idempotence)")]
        Push --> Domains
        Domains -->|"Meme transaction ACID"| PG
        PG -->|"Triggers / Change Feed"| PG
        Boot --> PG
        Pull --> PG
    end

    Engine -->|"1. Push lot ordonne en sync_uid (mutation_id)"| Push
    Engine -->|"2. Pull delta en sync_uid depuis cursor"| Pull
    Engine -->|"1re connexion / curseur expire"| Boot
    Engine -->|"3. Photos basse priorite (client_uid)"| Media
```

---

### Pilier 1 — Élimination totale de `id_mappings` et des cascades : Identité Universelle Immuable (`sync_uid` UUIDv7) de bout en bout

C'est la pierre angulaire qui **supprime le problème à la racine** au lieu de le contourner :

#### Principe fondamental
1. **Un seul identifiant permanent (`sync_uid` UUID) de la naissance jusqu'à la fin de vie**, identique dans SQLite, sur le réseau (protocole v2) et dans PostgreSQL :
   - **Côté PostgreSQL** : les clés primaires internes `id BIGINT` existantes restent **100 % inchangées** (aucune casse sur le Web Admin, l'Espace Client, la BI, les rapports, Elykia IA, ni les anciens APK v1). On ajoute simplement une colonne **`sync_uid UUID NOT NULL UNIQUE`** sur les ~15 tables synchronisées avec le mobile.
   - **Création sur Mobile (hors ligne ou en ligne)** : le mobile génère un **UUIDv7** (`sync_uid`) et l'envoie tel quel au serveur. PostgreSQL enregistre **exactement ce `sync_uid`**.
   - **Création sur Serveur (Web Admin / Espace Client)** : PostgreSQL génère automatiquement `sync_uid UUID DEFAULT gen_random_uuid()`.
   - **Backfill déterministe des données historiques (`V134`)** : pour toutes les lignes déjà existantes en base avant `V134`, PostgreSQL calcule `sync_uid` par une fonction pure déterministe **`elykia_legacy_sync_uid(entity_type, server_id)`** (hash déterministe formaté UUID RFC 4122, sans extension externe). Le même algorithme exact existe côté TypeScript mobile → **même un appareil mis à jour hors ligne (`v52 → v53`) ayant des saisies en attente liées à d'anciens IDs numériques serveur convertit ses références vers le `sync_uid` exact sans aucun appel réseau !**
2. **Côté SQLite Mobile** :
   - **`uid TEXT PRIMARY KEY` = `sync_uid`** (ne change **JAMAIS** de toute la vie de l'enregistrement !).
   - **Toutes les clés étrangères locales pointent vers des `uid`** (`client_uid`, `distribution_uid`, `order_uid`, `tontine_session_uid`, `tontine_member_uid`, `tontine_delivery_uid`, `article_uid`).
   - `server_id INTEGER` (nullable tant que non poussé) est un simple champ secondaire informatif, **jamais** une clé primaire ni une clé étrangère.
   - **`PRAGMA foreign_keys = ON` est réactivé sur tout le schéma SQLite !**
   - Les tables/mécanismes `id_mappings`, `getServerId()`, `markAsSynced(localId, serverId)`, `reconcileIncomingServerClients`, `reconcileIncomingServerDistributions`, `healSyncedLocalDuplicates`, `purgeSyncedOrphans`, `SyncDependencyMatcherService` sont **intégralement supprimés**.

#### Illustration d'une cascade terrain à 4 niveaux (0 mapping, 0 réécriture)

```mermaid
sequenceDiagram
    participant T as Commercial (Hors ligne)
    participant DB as SQLite (FK ON)
    participant API as Backend POST /api/v2/mobile/sync/push
    participant PG as PostgreSQL

    Note over T,DB: Jour 1 & 2 hors ligne — creation en cascade
    T->>DB: 1. INSERT locality (uid = U_loc) + outbox M1
    T->>DB: 2. INSERT client (uid = U_cli, locality_uid = U_loc) + outbox M2
    T->>DB: 3. INSERT account (uid = U_acc, client_uid = U_cli) + outbox M3
    T->>DB: 4. INSERT distribution (uid = U_dist, client_uid = U_cli) + items + outbox M4
    T->>DB: 5. INSERT recovery (uid = U_rec, dist_uid = U_dist, client_uid = U_cli) + outbox M5
    T->>DB: 6. INSERT tontine_member (uid = U_tm, client_uid = U_cli) + outbox M6
    T->>DB: 7. INSERT tontine_collection (uid = U_tc, member_uid = U_tm) + outbox M7
    T->>DB: 8. INSERT tontine_delivery (uid = U_td, member_uid = U_tm) + outbox M8
    Note right of DB: Toutes les FK SQLite sont valides immediatement.<br/>Aucun ID ne changera jamais.

    Note over DB,PG: Retour reseau — 1 seul push batch ordonne topologiquement
    DB->>API: POST /push [M1(U_loc), M2(U_cli), M3(U_acc), M4(U_dist), M5(U_rec), M6(U_tm), M7(U_tc), M8(U_td)]
    API->>PG: M1: INSERT locality(sync_uid=U_loc) -> id=101
    API->>PG: M2: lookup locality(sync_uid=U_loc)->101 ; INSERT client(sync_uid=U_cli) -> id=5001
    API->>PG: M3: lookup client(sync_uid=U_cli)->5001 ; INSERT account(sync_uid=U_acc) -> id=6001
    API->>PG: M4: lookup client(sync_uid=U_cli)->5001 ; INSERT credit(sync_uid=U_dist) -> id=8001
    API->>PG: M5: lookup credit(sync_uid=U_dist)->8001 ; INSERT credit_timeline(sync_uid=U_rec) -> id=9001
    API->>PG: M6: lookup client(sync_uid=U_cli)->5001 ; INSERT tontine_member(sync_uid=U_tm) -> id=3001
    API->>PG: M7: lookup tontine_member(sync_uid=U_tm)->3001 ; INSERT tontine_collection(sync_uid=U_tc) -> id=7001
    API->>PG: M8: lookup tontine_member(sync_uid=U_tm)->3001 ; INSERT tontine_delivery(sync_uid=U_td) -> id=4001
    API-->>DB: 200 OK { results: [APPLIED x8 avec server_seq & champs calcules] }

    Note over DB: COTE MOBILE A L'ACK :<br/>- 0 reecriture de PK<br/>- 0 UPDATE en cascade sur les enfants<br/>- 0 entree id_mappings<br/>Simple UPDATE sync_state='SYNCED', server_seq=? WHERE uid=?
```

#### Et si le parent échoue (refus métier 4xx) ou s'il y a dédoublonnage côté serveur ?
1. **Dépendance DAG dans `sync_outbox`** : chaque mutation déclare `depends_on_uid` (ex. `M4` dépend de `U_cli`). Si `M2 (CREATE_CLIENT U_cli)` échoue avec un refus métier `4xx` (ex. faute de frappe sur CNI/téléphone), `M3..M8` ne sont **pas** envoyées dans le vide : elles passent automatiquement en statut `BLOCKED_BY_PARENT` jusqu'à résolution de `M2`.
   - Si le commercial corrige la fiche client et relance : `U_cli` reste identique, `M2` passe, puis `M3..M8` partent immédiatement en cascade !
2. **Cas rare de doublon déjà existant en agence** (ex. le commercial a créé un client `U_cli` hors ligne dont le téléphone appartient déjà au client existant `U_existing` en agence, ou un compte déjà ouvert en agence) :
   - Le serveur renvoie `status = 'REJECTED'`, `errorCode = 'DUPLICATE_ENTITY'`, `existingEntityUid = U_existing`, `existingEntitySummary = {...}`.
   - L'UI d'erreur propose un bouton explicite **« Rattacher les opérations en attente au client existant »** : une seule transaction SQLite met à jour `client_uid` vers `U_existing` sur la projection et dans `sync_outbox` (grâce à `ON UPDATE CASCADE` natif SQLite ou une fonction dédiée), supprime le brouillon `U_cli`, et débloque toute la cascade.
   - Pour les référentiels idempotents par nom (`Locality` créée avec le même nom normalisé) : le serveur peut soit retourner `CONFLICT/DUPLICATE_ENTITY` avec `existingEntityUid`, soit supporter un alias transparent `mobile_uid_alias(alias_uid -> canonical_uid)` côté serveur afin que les mutations du lot qui pointent vers `U_loc` soient résolues sans échec !

---

### Pilier 2 — Monotonic Change Feed PostgreSQL (`seq BIGSERIAL` + `xid8`) : Fin définitive des `syncHash`

Pourquoi **ne pas** utiliser `updated_at` (`DATE_MOD`) seul pour le delta pull ?
1. **Piège des transactions concurrentes PostgreSQL** : une transaction `T1` démarre à `10:00:00.100`, `T2` démarre à `.200` et commit à `.250`, le mobile pull jusqu'à `.250`, puis `T1` commit à `.300` avec `DATE_MOD = .100` → **`T1` est perdue à jamais**.
2. **Invisibilité des retraits de périmètre** : quand un client passe `ARCHIVED`, est réaffecté du commercial A au commercial B, ou qu'une collecte/vente est annulée, le commercial A doit recevoir un **tombstone `DELETE`** explicite.

**Solution canonique (`mobile_sync_event`)** :
- Table append-only PostgreSQL portant `seq BIGSERIAL PRIMARY KEY`, `txid XID8 NOT NULL DEFAULT pg_current_xact_id()`, `entity_type`, `entity_uid UUID`, `entity_id VARCHAR(64)`, `scope_type` (`GLOBAL` | `AGENCY` | `COMMERCIAL`), `scope_key`, `op` (`UPSERT` | `DELETE`).
- Ne stocke **aucun payload JSON** (léger sur disque) : à la lecture `GET /pull`, on déduplique par `(entity_type, entity_uid)` (on garde le `MAX(seq)` et la dernière `op`) puis on hydrate l'état courant en batch (`WHERE sync_uid IN (...)`).
- **Garantie zéro événement manqué (`xid8`)** : `GET /pull?cursor=C` ne lit que les événements dont `txid < pg_snapshot_xmin(pg_current_snapshot())` (transactions strictement commitées avant toute transaction encore ouverte). Le `nextCursor` renvoyé est sûr à 100 %.
- **Bootstrap initial résumable** : `GET /bootstrap` capture `snapshotCursor` avant de paginer par keyset (`WHERE id > :afterId ORDER BY id ASC`) et retourne chaque entité avec son `uid` (`sync_uid`) et `serverSeq`. Le mobile mémorise `(bootstrap_entity, bootstrap_after_id)` dans SQLite après chaque page → une coupure 4G à 70 % reprend exactement à 70 % !
- **Rétention (45 jours)** : job ShedLock nocturne purgeant `mobile_sync_event` > 45 j et mettant à jour `mobile_sync_meta.oldest_available_seq`. Si un mobile hors ligne > 45 j appelle `pull` avec `cursor < oldest_available_seq`, le serveur répond `410 GONE (RESET_REQUIRED)` et le mobile lance un re-bootstrap propre **tout en préservant intégralement sa `sync_outbox`**.

```mermaid
sequenceDiagram
    participant M as Mobile SyncEngine
    participant S as SQLite (WAL + FK ON)
    participant B as Backend /api/v2/mobile/sync

    Note over M,B: Cycle standard (demarrage, reprise, auto-sync, pull-to-refresh)
    M->>S: Lire mutations PENDING (sync_outbox) triees par priorite & DAG
    alt Mutations en attente
        M->>B: POST /push { syncConsentCode, mutations: [...] }
        Note right of B: Pour chaque mutation:<br/>1. Check mobile_mutation_receipt(mutation_id)<br/>2. Resout parent_uid via sync_uid (index unique)<br/>3. Execute service metier (REQUIRES_NEW)<br/>4. Ecrit receipt + retourne entite canonique + server_seq
        B-->>M: 200 { results: [APPLIED/CONFLICT/REJECTED] }
        M->>S: Transaction atomique: ACK outbox + GuardedUpsert entites canoniques (meme uid!)
    end

    loop tant que hasMore == true
        M->>S: Lire sync_cursors[commercial] -> cursor = 14820
        M->>B: GET /pull?cursor=14820&limit=300
        Note right of B: mobile_sync_event WHERE seq > 14820 AND txid < safe_xmin<br/>Deduplique par (entity_type, entity_uid)<br/>Hydrate etat courant (en sync_uid) + tombstones DELETE
        B-->>M: 200 { upserts: [...], deletes: [...], nextCursor: 15104, hasMore }
        M->>S: 1 Transaction atomique:<br/>- GuardedUpsert(upserts) par uid<br/>- GuardedDelete(deletes) par uid<br/>- UPDATE sync_cursors SET cursor = 15104
    end
    M-->>M: Rafraichissement cible du Store NgRx (uniquement les domaines touches)
```

---

### Pilier 3 — Guarded SQLite UPSERT atomique (Zéro `syncHash`, Zéro `INSERT OR REPLACE`)

Une seule primitive d'écriture générique dans `SyncApplierService` pour **toutes** les tables :

```sql
INSERT INTO distributions (
    uid, server_id, client_uid, commercial_username, reference,
    total_amount, paid_amount, remaining_amount, advance, daily_payment,
    status, carnet_verified, server_seq, sync_state, updated_at
) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYNCED', ?)
ON CONFLICT(uid) DO UPDATE SET
    server_id        = excluded.server_id,
    reference        = excluded.reference,
    total_amount     = excluded.total_amount,
    paid_amount      = excluded.paid_amount,
    remaining_amount = excluded.remaining_amount,
    advance          = excluded.advance,
    daily_payment    = excluded.daily_payment,
    status           = excluded.status,
    carnet_verified  = excluded.carnet_verified,
    server_seq       = excluded.server_seq,
    updated_at       = excluded.updated_at
WHERE distributions.sync_state = 'SYNCED'
  AND excluded.server_seq >= distributions.server_seq;
```

**Ce que cette seule clause `WHERE` garantit nativement :**
1. **Zéro `syncHash`, zéro `SELECT` préalable** : SQLite compare `excluded.server_seq >= current.server_seq` en O(1) via la PK `uid`.
2. **Protection contre le réordonnancement réseau** : une vieille réponse (`server_seq` inférieur) est ignorée automatiquement.
3. **Protection absolue du travail hors ligne** : si `sync_state != 'SYNCED'`, le pull serveur n'écrase **jamais** la ligne locale.
4. **Merge au niveau champ (pour `clients` et `tontine_members`)** : si `sync_state = 'DIRTY_UPDATE'` avec `dirty_fields = '["phone","latitude"]'`, les colonnes *non dirty* venues du serveur (`credit_in_progress`, `secretary_verification_status`, `activation_status`, `server_seq`) sont mises à jour tout en conservant `phone` et `latitude` intacts jusqu'au push.
5. **Préservation des colonnes purement locales** : `warehouse_stock_cache`, `local_photo_path`, `adhesions_json` ne sont jamais détruites contrairement à `INSERT OR REPLACE`.
6. **Tombstone protégé** : un `DELETE` serveur exécute `DELETE FROM <table> WHERE uid = ? AND sync_state = 'SYNCED'`. Si la ligne a des modifications locales en attente (`sync_state != 'SYNCED'`), elle bascule en `sync_state = 'CONFLICT'` (aucune perte silencieuse).

---

### Pilier 4 — Transactional Outbox Unifié + Fast-Path + Idempotence Serveur

Un **seul** chemin d'écriture pour les 2 modes (online & offline) et les 2 profils (Commercial & Chef de Recouvrement RM) :

1. **Écriture atomique locale** : l'action utilisateur exécute en **une transaction SQLite** :
   - mise à jour de la projection locale (l'UI répond en < 15 ms, même sans réseau),
   - insertion dans `sync_outbox` avec `mutation_id` (UUIDv7, clé d'idempotence serveur), `aggregate_type`, `aggregate_uid` (`sync_uid`), `operation`, `payload_json` (commande/patch métier exact en `uid`), `depends_on_uid`, `base_server_seq`, `priority`.
2. **Fast-Path opportuniste** : si le mode hybride est actif et le backend joignable, `SyncEngine.flushNow(mutationId)` pousse immédiatement cette mutation via `/api/v2/mobile/sync/push` :
   - **Succès** → `ACKED` + `GuardedUpsert` de l'entité canonique serveur en < 300 ms (zéro orphelin même si la 4G coupe au milieu).
   - **Refus métier immédiat (`REJECTED` HTTP 4xx)** → compensation propre de la projection locale + retour `FeedbackService` au commercial.
   - **Timeout / perte réseau** → la mutation reste `PENDING` dans `sync_outbox` et sera rejouée avec backoff exponentiel + jitter.
3. **Calculs dérivés sans dérive (Projection Optimiste)** :
   - Les totaux calculés par le serveur (`tontine_members.total_contribution`, `society_share`, `available_contribution`, `distributions.remaining_amount`, `commercial_stock_items.quantity_remaining`) distinguent `server_base` et `pending_local_delta`. Dès que le serveur ack + renvoie l'entité canonique, la dérive retombe mathématiquement à **0 FCFA**.
4. **Idempotence serveur universelle (`mobile_mutation_receipt` + `UNIQUE(sync_uid)`)** :
   - Double verrouillage PostgreSQL : `mutation_id UUID PRIMARY KEY` dans `mobile_mutation_receipt` **et** `sync_uid UUID UNIQUE` sur la table métier, écrits dans la **même transaction ACID**.
   - Rejouer 1, 2 ou 10 fois le même batch retourne le **même résultat exact** sans jamais créer de doublon financier ni client.

---

### Pilier 5 — Matrice explicite de conflits par nature métier

| Catégorie | Entités | Politique de synchro & conflits |
|---|---|---|
| **Référentiels & Miroirs lecture seule** | `articles`, `parameters`, `tontine_sessions`, `tontine_packs`, `commercial_stock`, `tontine_stocks`, `payroll_mirror`, `finance_mirror` | **Server-Wins strict** (`excluded.server_seq >= current.server_seq`). |
| **Faits financiers immuables (Append-Only)** | `recoveries`, `tontine_collections`, `distributions` (création), `orders`, `tontine_deliveries` (création), `reliquat_movements` (deltas `+/-`, plus de total absolu !) | **Append-Only + Idempotence (`mutation_id` + `sync_uid`)**. Jamais d'écrasement mutuel ; refus métier serveur → statut `REJECTED` avec code structuré (`CREDIT_ALREADY_SETTLED`, `INSUFFICIENT_STOCK`, `SESSION_CLOSED`, `CLIENT_RENEWAL_REQUIRED`). |
| **Entités mutables (Patch par intention)** | `clients` (`UPDATE_INFO`, `UPDATE_LOCATION`, `UPDATE_PHOTO`, `RENEW`), `localities`, `tontine_members` (`UPDATE_SUBSCRIPTION`, `ADJUST_SOCIETY_SHARE`), `tontine_deliveries` (`MARK_DELIVERED`, `UPDATE_ITEMS`), `accounts`, opérations RM | **Command/Patch avec `base_server_seq` + Merge par champ** : si le serveur n'a pas modifié les mêmes champs depuis `base_server_seq` → merge auto. Si collision sur un champ vérifié par l'agence (ex. identité validée secrétariat) → **Server-Wins** + journalisation ; sinon **CONFLICT** résoluble dans l'UI. |
| **Médias lourds** | Photos profil & CNI clients (`profilPhoto`, `cardPhoto`) | **File `media_outbox` découplée** identifiée par `client_uid` (basse priorité, reprise sur erreur, jamais dans le JSON du push métier). |

---

### Pilier 6 — Performance SQLite & Consolidation du code Mobile

- **SQLite `WAL` mode + `PRAGMA foreign_keys = ON` + `PRAGMA busy_timeout = 5000`** : lectures UI fluides pendant les transactions batch + intégrité référentielle garantie par SQLite lui-même.
- **Un seul `SyncEngine`** remplace 10 services concurrents/dupliqués (`DataInitializationService`, `SyncMasterService`, `SyncOrchestratorService`, `SequentialSyncManager`, `SynchronizationService`, `SyncManagerService`, `OnlineListRefreshService`, `OnlineFirstWriteCoordinator`, `DataCleanerService`, `RollbackManagerService`).
- **Allègement radical de `DatabaseService`** (de ~3 735 lignes à < 600 lignes de pure plomberie SQLite/migrations/transactions).
- **Démarrage matinal < 1 seconde** : 1 seul appel delta au lieu de 17 étapes de purge + re-téléchargement complet.

---

## 3. User Review Required & Points d'arbitrage

> [!IMPORTANT]
> **Coexistence Zero-Downtime avec les APK v1 en production + Upgrade offline sûr (`v52 → v53`)**
> - Les endpoints `/api/v1/...` existants restent intacts pendant la transition des téléphones sur le terrain.
> - Grâce au **backfill déterministe `elykia_legacy_sync_uid(entity_type, server_id)`** exécuté à la fois en SQL (`V134`) et en TypeScript lors de la migration SQLite `v52 → v53`, un téléphone qui met à jour son APK **même en étant hors ligne avec des saisies en attente liées à d'anciens IDs numériques** convertit de façon 100 % déterministe toutes ses FK vers les `sync_uid` exacts du serveur, sans perte de données et sans appel réseau préalable.

> [!WARNING]
> **Triggers PostgreSQL vs Application Events pour alimenter `mobile_sync_event`**
> 1. **(Recommandé) Triggers PostgreSQL `AFTER INSERT OR UPDATE OR DELETE`** (Flyway `V134`) sur les ~15 tables synchronisées.
>    - Capture **100 %** des écritures (JPA, `@Modifying` JPQL, SQL natif, relais portefeuille en masse, archivage) ; zéro couplage dans les 21 autres modules Spring Modulith ; génération automatique des tombstones lors d'un changement de `commercial_username` ou d'un passage à `ARCHIVED`.
>    - Validé par une suite d'intégration **Testcontainers PostgreSQL 15 + Flyway** (`MobileSyncEngineIntegrationTest`) car les tests unitaires `create-drop` ne jouent pas Flyway.
> 2. **Alternative** : uniquement `@EventListener` / `@EntityListeners` Java (risque élevé d'oubli sur les requêtes `@Modifying` / SQL natives).

> [!CAUTION]
> **Périmètre Commercial + Chef de Recouvrement (RM)**
> Nous proposons de livrer le socle complet et le flux **Commercial** dans les Lots 1 à 4, puis d'aligner le flux **RM** (`rm_offline_ops`) sur le même `SyncEngine` / `sync_outbox` en Lot 5 afin de maîtriser le risque.

---

## 4. Open Questions

Avant de démarrer l'implémentation, merci de confirmer vos choix sur ces 4 points :

1. **Alimentation de `mobile_sync_event`** : Validez-vous les **triggers PostgreSQL (Flyway `V134`)** (capture exhaustive y compris requêtes bulk + zéro couplage Modulith), ou préférez-vous une capture purement applicative Java ?
2. **Rétention du Change Log & fenêtre historique mobile** : Rétention de **45 jours** sur `mobile_sync_event` (au-delà : re-bootstrap transparent préservant `sync_outbox`) et fenêtre de **30 jours** sur les recouvrements/collectes — cela vous convient-il ?
3. **Conflits simultanés sur les fiches `clients` (terrain vs secrétariat)** : Préférez-vous un **merge automatique par champ** (avec priorité serveur/secrétariat sur collision d'un même champ + notification non bloquante au commercial), ou un **écran de résolution manuelle** côté mobile ?
4. **Rythme de livraison** : Souhaitez-vous avancer **lot par lot** (Lot 1 Backend → Lot 2 Mobile SQLite `v53` & Pull Delta → Lot 3 Outbox Push & Fast-Path → Lot 4 UI Sync & Suppression Legacy → Lot 5 RM + E2E Full-System & Docs) ou en un bloc consolidé sur une branche feature dédiée ?

---

## 5. Proposed Changes (Conception technique détaillée par composant)

---

### Composant 1 : Backend — Nouveau module Modulith `mobilesync` & Flyway `V134`

#### [NEW] `backend/src/main/resources/db/migration/V134__mobile_sync_engine_v2.sql`
1. **Fonction déterministe de backfill `sync_uid`** (PostgreSQL natif, zéro extension) :
   ```sql
   CREATE OR REPLACE FUNCTION elykia_legacy_sync_uid(p_entity_type TEXT, p_server_id BIGINT)
   RETURNS UUID
   LANGUAGE SQL IMMUTABLE STRICT AS $$
       -- Hash MD5 déterministe mis au format UUID RFC 4122 (version 3/5-like, variant 8..b)
       -- Algorithme strictement identique côté TypeScript mobile pour la migration v52 -> v53 offline.
       SELECT (
           substr(h, 1, 8) || '-' ||
           substr(h, 9, 4) || '-' ||
           '5' || substr(h, 14, 3) || '-' ||
           to_hex((('x' || substr(h, 17, 2))::bit(8)::int & 63) | 128) || substr(h, 19, 2) || '-' ||
           substr(h, 21, 12)
       )::UUID
       FROM (SELECT md5('elykia:sync:v2:' || lower(p_entity_type) || ':' || p_server_id::TEXT) AS h) s;
   $$;
   ```
2. **Ajout de `sync_uid UUID NOT NULL UNIQUE DEFAULT gen_random_uuid()`** (avec backfill via `elykia_legacy_sync_uid`) uniquement sur les ~15 tables synchronisées avec le mobile :
   - Référentiels : `articles`, `locality`, `tontine_session`, `tontine_pack`, `tontine_pack_item`.
   - Portefeuille & ventes : `client`, `account`, `credit`, `credit_articles`, `credit_timeline`, `orders`, `order_item`, `client_reliquat`, `commercial_stock_position`.
   - Tontine : `tontine_member`, `tontine_collection`, `tontine_delivery`, `tontine_delivery_item`, `tontine_member_amount_history`.
3. **Tables du moteur de synchronisation** :
   - **`mobile_sync_event`** (`seq BIGSERIAL PK`, `txid XID8 DEFAULT pg_current_xact_id()`, `entity_type`, `entity_uid UUID NOT NULL`, `entity_id VARCHAR(64)`, `scope_type`, `scope_key`, `op`, `occurred_at`). Index `(scope_type, scope_key, seq)` et `(occurred_at)`.
   - **`mobile_mutation_receipt`** (`mutation_id UUID PK`, `commercial_username`, `aggregate_type`, `aggregate_uid UUID`, `server_entity_id`, `status`, `error_code`, `error_message`, `response_json JSONB`, `server_seq BIGINT`, `created_at`).
   - **`mobile_uid_alias`** (`alias_uid UUID PK`, `entity_type`, `canonical_uid UUID NOT NULL`, `created_at`) — pour la résolution transparente d'entités dédoublonnées par clé naturelle (ex. `locality` créée avec le même nom normalisé).
   - **`mobile_sync_meta`** (`id INTEGER PK`, `oldest_available_seq BIGINT NOT NULL DEFAULT 0`, `updated_at`).
4. **Triggers PostgreSQL légers** sur les tables synchronisées, gérant :
   - `INSERT` / `UPDATE` → événement `UPSERT` sur le scope courant,
   - `UPDATE` changeant `commercial_username` / `tontine_collector` → `DELETE` sur l'ancien commercial + `UPSERT` sur le nouveau,
   - `UPDATE` passant `activation_status = 'ARCHIVED'` ou `visibility = 'DELETED'` → `DELETE` tombstone,
   - `client_commercial_assignment` (`ACTIVE` ↔ `INACTIVE`) → `UPSERT` / `DELETE` sur le `client.sync_uid` concerné.
5. **Mise à jour de `backend/src/main/resources/ai/schema-catalog.json`** (règle `update-ai-schema-catalog-on-ddl-change`).

#### [NEW] Module `backend/src/main/java/com/optimize/elykia/mobilesync/`
- **`package-info.java`** : `@ApplicationModule(id = "mobilesync", displayName = "Mobile Sync Engine v2", type = CLOSED, allowedDependencies = {"entities", "securities", "shared", "client", "organization", "inventory", "sale", "tontine", "carnet", "finance", "commercialstock :: api", "payroll :: api"})` — **zéro cycle Modulith**.
- **`web/MobileSyncV2Controller.java`** (`/api/v2/mobile/sync`) :
  - `GET /capabilities` : `{ protocolVersion: 2, minSupportedClientVersion, serverTimeUtc, retentionDays: 45, maxBatchSize: 500 }`.
  - `GET /bootstrap?entityType=...&afterId=...&limit=500` : pagination keyset, filtrage strict depuis le JWT (`commercialUsername` / `agencyId`), chaque DTO exposé avec `uid` (`sync_uid`) et `parentUid`s + `serverSeq`.
  - `GET /pull?cursor=<seq>&limit=500` : garde `cursor >= oldestAvailableSeq` (sinon `410 GONE`), filtre `txid < pg_snapshot_xmin(pg_current_snapshot())`, déduplication par `(entity_type, entity_uid)`, hydratation batch en `uid`, retour `{ nextCursor, hasMore, upserts, deletes }`.
  - `POST /push` : exécution ordonnée topologiquement, chaque mutation dans `REQUIRES_NEW` :
    1. Lookup `mobile_mutation_receipt(mutation_id)` → si déjà traité, retourne le reçu exact (**idempotence absolue**).
    2. Résolution des parents directement par `sync_uid` (et `mobile_uid_alias` en repli) — **aucune table de mapping côté client**.
    3. Appel du service métier canonique existant (`ClientService`, `ClientLifecycleService`, `CreditSaleService`, `CreditRecoveryUseCase`, `TontineService`, `TontineDeliveryService`, `ClientReliquatService` en mode delta `+/-`, etc.), en passant le `sync_uid` fourni par le mobile.
    4. Persistance du `mobile_mutation_receipt` dans la même transaction + retour `{ mutationId, status, uid, serverId, serverSeq, canonicalEntity?, errorCode?, errorMessage?, existingEntityUid? }`.
  - `POST /media` : upload découplé des photos client indexées par `clientUid` + `mediaKind` + `Idempotency-Key`.
- **`application/MobileSyncRetentionJob.java`** : `@Scheduled` + `@SchedulerLock` (compatible multi-instances Contabo).

---

### Composant 2 : Mobile — Socle SQLite `v53` (FK ON, `uid` PK/FK) & `SyncEngine`

#### [MODIFY] `mobile/src/app/core/services/database.service.ts` & `migration.service.ts`
- **Passage SQLite `v52` → `v53`** :
  - `PRAGMA journal_mode = WAL; PRAGMA synchronous = NORMAL; PRAGMA busy_timeout = 5000; PRAGMA foreign_keys = ON;`.
  - Tables techniques : `sync_cursors`, `sync_outbox`, `media_outbox`, `sync_conflicts`.
  - Toutes les tables métier synchronisées adoptent `uid TEXT PRIMARY KEY` (= `sync_uid`), `server_id INTEGER`, `server_seq INTEGER NOT NULL DEFAULT 0`, `sync_state TEXT NOT NULL DEFAULT 'SYNCED'`, `dirty_fields TEXT`, et des **FK réelles (`REFERENCES parent(uid) ON UPDATE CASCADE`)** !
  - **Migration sans perte `v52 → v53` (100 % offline-capable)** :
    1. Pour chaque ligne existante avec `id` numérique (déjà synchronisée) : `uid = legacySyncUid(entityType, id)` (identique au backfill PostgreSQL `V134`!), `server_id = id`, `sync_state = 'SYNCED'`.
    2. Pour chaque ligne locale non synchronisée (`isLocal = 1, isSync = 0`) : si `id` est déjà un UUID valide, `uid = id` ; sinon génère un UUIDv7 et réécrit les références locales une seule fois dans la transaction de migration.
    3. Convertit toutes les colonnes FK enfants (`clientId`, `distributionId`, `tontineMemberId`, `tontineDeliveryId`, `tontineSessionId`, `articleId`) via la même table de correspondance locale en mémoire de migration.
    4. Migre automatiquement toute ligne dirty (`isSync = 0`, `updated* = 1`, `pendingRenewal = 1`, `needsDeliverSync = 1`, `needsItemsSync = 1`) en entrée `sync_outbox` `PENDING` avec ses `depends_on_uid`.
    5. **Supprime la table `id_mappings` et toutes les colonnes `syncHash`**.
  - Allège `DatabaseService` en sortant toutes les méthodes `save*` métier et `generateHash`.

#### [NEW] `mobile/src/app/core/sync-v2/`
- **`uid.util.ts`** : générateur **UUIDv7** (monotone dans le temps) + `legacySyncUid(entityType, serverId)` (strictement identique à `elykia_legacy_sync_uid` SQL, vérifié par vecteur de test partagé backend/mobile!).
- **`sync-engine.service.ts`** : orchestrateur unique single-flight (`IDLE | BOOTSTRAPPING | PUSHING | PULLING | ERROR`), exposant `syncState$`, `pendingCount$`, `conflictCount$`, `ensureInitialized()`, `syncNow()`, `enqueueAndOptionallyFlush()`.
- **`sync-outbox.repository.ts`** : file transactionnelle `sync_outbox` filtrée par `commercial_username`, tri topologique (`priority ASC, created_at ASC` + DAG `depends_on_uid`), propagation `BLOCKED_BY_PARENT`, backoff exponentiel + jitter, réaffectation explicite sur `existingEntityUid` en cas de doublon parent.
- **`sync-applier.service.ts`** : transaction SQLite atomique par page (`GuardedUpsert` par `uid` + `GuardedDelete` + `field-level merge` + `UPDATE sync_cursors`).
- **`sync-bootstrap.service.ts`** : bootstrap résumable page par page via `(bootstrap_entity, bootstrap_after_id)`.
- **`sync-conflict.service.ts`** : politique de conflit + actions utilisateur (merge, server-wins, rattachement à `existingEntityUid`).
- **`media-outbox.service.ts`** : upload asynchrone résumable des photos client par `client_uid`.

---

### Composant 3 : Mobile — Migration des Repositories, Écritures, Écrans & Nettoyage Legacy

#### [MODIFY] Repositories (`mobile/src/app/core/repositories/*.repository.ts`)
- Suppression de `generateHash`, `getServerId`, `saveIdMapping`, `markAsSynced(localId, serverId)`, `deleteSyncedForReinit`, `deleteSyncedDistributions`, `deleteSynced`, `purgeSyncedOrphans`, `reconcileIncomingServer*`, `healSyncedLocalDuplicates`.
- Remplacement de tous les `saveAll` / `INSERT OR REPLACE` par le `GuardedUpsert` typé sur `uid`.
- Filtrage strict par `commercial_username` conservé partout (`user-specific-data-access`).

#### [MODIFY] Services d'écriture métier & Écrans Sync
- Unification des écritures (`client`, `account`, `locality`, `distribution`, `recovery`, `reliquat` en delta, `order`, `tontine-write`) via `SyncEngine.enqueueAndOptionallyFlush(...)`.
- [`InitialLoadingPage`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/features/initial-loading/initial-loading.page.ts) : délègue à `SyncEngine.ensureInitialized(username)` (bootstrap résumable à la 1re connexion ; delta < 1 s ensuite).
- `sync-automatic`, `sync-manual`, `sync-errors` : pilotés directement par `sync_outbox` et `sync_conflicts` (y compris visibilité claire des enfants `BLOCKED_BY_PARENT` et bouton de rattachement sur doublon).
- `AutoSyncSchedulerService` + listener réseau Capacitor : synchro incrémentale automatique au retour réseau.

#### [DELETE] Code legacy / redondant (après bascule vérifiée)
- `synchronization.service.ts`, `sync-manager.service.ts`, `sync-orchestrator.service.ts`, `sequential-sync-manager.service.ts`, `data-cleaner.service.ts`, `rollback-manager.service.ts`, `integrity-validator.service.ts`, `sync-dependency-matcher.service.ts`, `online-list-refresh.service.ts`, `online-first-write.coordinator.ts`.

---

## 6. Feuille de route incrémentale

| Lot | Périmètre | Livrable vérifiable |
|---|---|---|
| **Lot 1 — Backend `mobilesync` (`sync_uid` + Change Feed + Bootstrap + Pull + Push Idempotent)** | Flyway `V134` (`elykia_legacy_sync_uid`, `sync_uid` sur les 15 tables, `mobile_sync_event`, `mobile_mutation_receipt`, `mobile_uid_alias`, triggers PostgreSQL), module Modulith `CLOSED` `mobilesync`, endpoints `/api/v2/mobile/sync/*`, job ShedLock, `schema-catalog.json`. | `mvn test` vert (`ModularityTests` + `FlywayProductionUpgradeIntegrationTest` + `MobileSyncEngineIntegrationTest` sur Postgres 15 réel : cascades 4 niveaux, `xid8`, tombstones, idempotence 3x). |
| **Lot 2 — Mobile SQLite `v53` (`uid` PK/FK, FK ON) + `SyncEngine` Pull Delta & Bootstrap** | `uid.util.ts` (UUIDv7 + `legacySyncUid` testé contre vecteurs Postgres), migration offline-safe `v52 → v53`, `SyncApplierService` (`GuardedUpsert` sans `syncHash` ni `INSERT OR REPLACE`), `SyncBootstrapService`, nouvel `InitialLoadingPage`. | Tests Vitest (`migration-v53`, `sync-applier`, `sync-bootstrap`, parité UUID Postgres/TS) verts ; démarrage à chaud < 1 s. |
| **Lot 3 — Mobile Transactional Outbox + Fast-Path + Push Batch** | `SyncOutboxRepository` (DAG `depends_on_uid`, `BLOCKED_BY_PARENT`), `SyncEngine.enqueueAndOptionallyFlush`, migration de toutes les écritures métier (y compris reliquats en delta `+/-`) et `MediaOutboxService`. | Tests Vitest : cascade 4 niveaux hors ligne → 1 push (0 PK rewrite, 0 `id_mappings`), coupure réseau mi-requête + retry idempotent, refus parent + rattachement `existingEntityUid`. |
| **Lot 4 — Refactor UI Sync & Suppression complète du Legacy** | Écrans `initial-loading`, `sync-automatic`, `sync-manual`, `sync-errors`, suppression des 10 services legacy et de `id_mappings`/`syncHash`/`DatabaseService.save*`. | `npm run test:ci` et `npm run build` mobile 100 % verts. |
| **Lot 5 — Unification RM + E2E Full-System + Documentation & Versions** | Branchement RM sur `sync_outbox`, mise à jour `mobile/e2e/system/`, bump versions (`mobile/package.json`, `environment.ts`, `environment.prod.ts`, `backend/pom.xml`), `docs/CHANGELOG.md`, `user-guide/docs/mobile_app.md` + régénération RAG, `memory-bank/`. | Suite E2E Full-System (`mobile/e2e/system/`) + CI backend & mobile 100 % verts. |

---

## 7. Verification Plan

### Automated Tests
1. **Backend — Modularité & Intégration PostgreSQL 15 + Flyway** :
   ```bash
   cd backend && mvn test -Dtest=ModularityTests,FlywayProductionUpgradeIntegrationTest,MobileSyncEngineIntegrationTest
   ```
   - **Parité `elykia_legacy_sync_uid`** : vecteur de tests partagé vérifiant que SQL et TypeScript génèrent le même UUID au bit près pour `(entity_type, server_id)`.
   - **Cascade 4 niveaux en 1 batch sans `id_mappings`** : `Locality(U_loc) → Client(U_cli) → Account(U_acc) + Distribution(U_dist) → Recovery(U_rec)` et `Client(U_cli) → TontineMember(U_tm) → TontineCollection(U_tc) + TontineDelivery(U_td)` poussés en un seul `POST /push` → tous persistés avec le `sync_uid` exact et liés aux bons `id` PostgreSQL.
   - **Visibilité concurrente (`xid8`)** : transaction T1 ouverte avant T2 commitées dans le désordre → T1 jamais perdue au pull suivant.
   - **Réaffectation de portefeuille & archivage** : transfert `comA → comB` émet `DELETE(U_cli)` chez `comA` et `UPSERT(U_cli)` chez `comB` ; passage `ARCHIVED` émet `DELETE(U_cli)`.
   - **Idempotence Push** : rejeu 3x du même lot `POST /push` → 0 doublon, mêmes `uid` et `serverId`.
   - **Expiration curseur (`410 GONE`)** et **cloisonnement strict `commercial_username`/`agencyId` (`403`)**.

2. **Mobile — Tests unitaires & d'intégration SQLite (Vitest)** :
   ```bash
   cd mobile && npm run test:ci
   ```
   - `migration-v53.spec.ts` : migration 100 % offline d'une base `v52` contenant des parents synchronisés (IDs numériques) + enfants locaux non synchronisés (UUIDs) → toutes les FK vérifiées sous `PRAGMA foreign_keys = ON` + `PRAGMA foreign_key_check` vide !
   - `sync-applier.service.spec.ts` : `GuardedUpsert` par `uid`, immunité face à un `server_seq` ancien, protection des lignes `DIRTY_*`, field-level merge, tombstones sur lignes dirty → `CONFLICT`.
   - `sync-outbox.repository.spec.ts` : cascade 4 niveaux (0 PK rewrite), propagation `BLOCKED_BY_PARENT` sur refus 4xx parent, rattachement sur `existingEntityUid`, backoff exponentiel, isolation `commercial_username`.
   - `sync-engine.service.spec.ts` : bootstrap interrompu puis repris, fast-path online + coupure réseau + retry idempotent sans doublon, re-bootstrap `410 GONE` préservant `sync_outbox`.

3. **E2E Full-System (Playwright contre Backend + Postgres + MinIO réels)** :
   ```bash
   cd mobile && npm run test:e2e:system
   ```
   - Parcours complet : bootstrap → mode offline → création en cascade (client + vente + recouvrement + membre tontine + collecte + livraison) → encaissement parallèle en agence côté web → retour réseau → push + pull delta → vérification des invariants ACID (`InvariantAsserter`), 0 doublon, 0 orphelin.

### Manual Verification (Terrain / Android Capacitor)
1. **Cascade 100 % hors ligne (mode avion)** : créer un client + vente + recouvrement + adhésion/collecte tontine hors ligne, réactiver le réseau, couper le réseau 200 ms après le clic « Synchroniser », puis réactiver → vérifier zéro doublon et intégrité complète sur Web Admin et Mobile.
2. **Démarrage matinal (Delta Pull)** : enregistrer un paiement en caisse côté web admin, rouvrir l'app mobile → synchronisation < 2 s et solde `remainingAmount` mis à jour immédiatement (ce que l'ancien `syncHash` ratait).
3. **Upgrade APK hors ligne (`v52 → v53`)** : installer la nouvelle APK sur un appareil en mode avion ayant des saisies locales non synchronisées (dont des recouvrements liés à d'anciens crédits) → vérifier l'absence d'erreur FK puis la synchronisation complète au retour du réseau.
