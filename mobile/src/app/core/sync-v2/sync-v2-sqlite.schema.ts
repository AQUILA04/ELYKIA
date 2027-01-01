import { toPushDeliveryItem } from '../utils/tontine-delivery-item-quantity.util';
import { SQLiteDBConnection } from '@capacitor-community/sqlite';
import { generateUuidV7, isNumericServerId, isUuid, legacySyncUid } from './uid.util';
import { resolveMutationPriority, SyncEntityType } from './sync-v2.models';

/**
 * DDL des 4 tables techniques du Mobile Sync Engine v2 (SQLite v53).
 */
export function syncV2SqliteDdl(): string {
  return `
    CREATE TABLE IF NOT EXISTS sync_cursors (
      commercialUsername TEXT NOT NULL,
      scope TEXT NOT NULL DEFAULT 'MAIN',
      cursor INTEGER NOT NULL DEFAULT 0,
      bootstrapState TEXT NOT NULL DEFAULT 'NONE',
      bootstrapEntity TEXT,
      bootstrapAfterId INTEGER NOT NULL DEFAULT 0,
      snapshotCursor INTEGER NOT NULL DEFAULT 0,
      lastSyncedAt TEXT,
      PRIMARY KEY (commercialUsername, scope)
    );

    CREATE TABLE IF NOT EXISTS sync_outbox (
      mutationId TEXT PRIMARY KEY,
      commercialUsername TEXT NOT NULL,
      aggregateType TEXT NOT NULL,
      aggregateUid TEXT NOT NULL,
      operation TEXT NOT NULL,
      payloadJson TEXT NOT NULL,
      dirtyFieldsJson TEXT DEFAULT '[]',
      dependsOnUid TEXT,
      baseServerSeq INTEGER NOT NULL DEFAULT 0,
      status TEXT NOT NULL DEFAULT 'PENDING',
      priority INTEGER NOT NULL DEFAULT 50,
      retryCount INTEGER NOT NULL DEFAULT 0,
      nextRetryAt TEXT,
      lastErrorCode TEXT,
      lastErrorMessage TEXT,
      existingEntityUid TEXT,
      operationConsentCode TEXT,
      createdAt TEXT NOT NULL,
      updatedAt TEXT NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_sync_outbox_ready
      ON sync_outbox (commercialUsername, status, priority, createdAt);
    CREATE INDEX IF NOT EXISTS idx_sync_outbox_depends
      ON sync_outbox (commercialUsername, dependsOnUid, status);
    CREATE INDEX IF NOT EXISTS idx_sync_outbox_aggregate
      ON sync_outbox (aggregateType, aggregateUid, status);

    CREATE TABLE IF NOT EXISTS media_outbox (
      mediaId TEXT PRIMARY KEY,
      commercialUsername TEXT NOT NULL,
      entityType TEXT NOT NULL,
      entityUid TEXT NOT NULL,
      fieldName TEXT NOT NULL,
      localFilePath TEXT NOT NULL,
      cardType TEXT,
      cardNumber TEXT,
      status TEXT NOT NULL DEFAULT 'PENDING',
      retryCount INTEGER NOT NULL DEFAULT 0,
      lastError TEXT,
      createdAt TEXT NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_media_outbox_pending
      ON media_outbox (commercialUsername, status, createdAt);

    CREATE TABLE IF NOT EXISTS sync_conflicts (
      conflictId TEXT PRIMARY KEY,
      commercialUsername TEXT NOT NULL,
      entityType TEXT NOT NULL,
      entityUid TEXT NOT NULL,
      localSnapshotJson TEXT,
      serverSnapshotJson TEXT,
      overriddenFieldsJson TEXT DEFAULT '[]',
      resolution TEXT NOT NULL DEFAULT 'OPEN',
      createdAt TEXT NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_sync_conflicts_commercial
      ON sync_conflicts (commercialUsername, resolution, createdAt DESC);
  `;
}

export const SYNCED_LOCAL_TABLES: Array<{ table: string; entityType: SyncEntityType }> = [
  { table: 'articles', entityType: 'ARTICLE' },
  { table: 'localities', entityType: 'LOCALITY' },
  { table: 'clients', entityType: 'CLIENT' },
  { table: 'accounts', entityType: 'ACCOUNT' },
  { table: 'distributions', entityType: 'DISTRIBUTION' },
  { table: 'recoveries', entityType: 'RECOVERY' },
  { table: 'orders', entityType: 'ORDER' },
  { table: 'client_reliquats', entityType: 'RELIQUAT' },
  { table: 'tontine_sessions', entityType: 'TONTINE_SESSION' },
  { table: 'tontine_packs', entityType: 'TONTINE_PACK' },
  { table: 'tontine_members', entityType: 'TONTINE_MEMBER' },
  { table: 'tontine_member_amount_history', entityType: 'TONTINE_AMOUNT_HISTORY' },
  { table: 'tontine_collections', entityType: 'TONTINE_COLLECTION' },
  { table: 'tontine_deliveries', entityType: 'TONTINE_DELIVERY' }
];

type AddColumnFn = (
  db: SQLiteDBConnection,
  tableName: string,
  columnName: string,
  columnDefinition: string
) => Promise<void>;

/**
 * Migration offline-safe `v52 -> v53` :
 * 1. Crée les tables `sync_cursors`, `sync_outbox`, `media_outbox`, `sync_conflicts`.
 * 2. Ajoute les colonnes standard `serverId`, `serverSeq`, `syncState`, `dirtyFields` sur toutes les tables synchronisées.
 * 3. Convertit de façon 100 % déterministe (sans appel réseau) tous les IDs numériques serveur existants en
 *    `legacySyncUid(entityType, serverId)` (parité exacte avec PostgreSQL V134) et met à jour les FK enfants.
 * 4. Préserve toutes les saisies locales non synchronisées (`isSync = 0` / `updated* = 1` / `pendingRenewal = 1`)
 *    et les enfile automatiquement dans `sync_outbox` avec leurs dépendances `dependsOnUid`.
 * 5. Supprime la table obsolète `id_mappings`.
 */
export async function runMigrateToV53SyncV2(
  db: SQLiteDBConnection,
  addColumnIfNotExists: AddColumnFn,
  logFn: (msg: string) => void | Promise<void>
): Promise<void> {
  await logFn('[Migration v53] Starting offline-safe migration to Mobile Sync Engine v2...');

  // 1. Créer les 4 tables du moteur Sync v2
  await db.execute(syncV2SqliteDdl());

  // 2. Ajouter les colonnes standard sur toutes les tables synchronisées
  for (const { table } of SYNCED_LOCAL_TABLES) {
    if (!(await tableExists(db, table))) {
      continue;
    }
    await addColumnIfNotExists(db, table, 'serverId', 'INTEGER');
    await addColumnIfNotExists(db, table, 'serverSeq', 'INTEGER NOT NULL DEFAULT 0');
    await addColumnIfNotExists(db, table, 'syncState', "TEXT NOT NULL DEFAULT 'SYNCED'");
    await addColumnIfNotExists(db, table, 'dirtyFields', 'TEXT');
    await addColumnIfNotExists(db, table, 'deletedAt', 'TEXT');
  }

  if (await tableExists(db, 'commercial_stock_items')) {
    await addColumnIfNotExists(db, 'commercial_stock_items', 'uid', 'TEXT');
    await addColumnIfNotExists(db, 'commercial_stock_items', 'serverId', 'INTEGER');
    await addColumnIfNotExists(db, 'commercial_stock_items', 'activityType', "TEXT DEFAULT 'CREDIT'");
    await addColumnIfNotExists(db, 'commercial_stock_items', 'serverSeq', 'INTEGER NOT NULL DEFAULT 0');
    await addColumnIfNotExists(db, 'commercial_stock_items', 'syncState', "TEXT NOT NULL DEFAULT 'SYNCED'");
    await addColumnIfNotExists(db, 'commercial_stock_items', 'deletedAt', 'TEXT');
    await db.execute(`DROP INDEX IF EXISTS idx_csi_uid`);
    await db.execute(`CREATE UNIQUE INDEX IF NOT EXISTS idx_csi_uid ON commercial_stock_items(uid)`);
  }

  // 3. Conversion déterministe des IDs numériques historiques -> sync_uid (sans réseau !)
  await db.execute('PRAGMA foreign_keys = OFF;', false);
  try {
    const idMapByEntity = new Map<SyncEntityType, Map<string, string>>();

    for (const { table, entityType } of SYNCED_LOCAL_TABLES) {
      if (!(await tableExists(db, table))) {
        continue;
      }
      const rowsRes = await db.query(`SELECT id FROM ${table}`);
      const rows = rowsRes?.values ?? [];
      const tableMap = new Map<string, string>();
      idMapByEntity.set(entityType, tableMap);

      for (const row of rows) {
        const rawId = String(row.id ?? '').trim();
        if (!rawId) {
          continue;
        }
        if (isUuid(rawId)) {
          tableMap.set(rawId, rawId);
          continue;
        }
        if (isNumericServerId(rawId)) {
          const newUid = legacySyncUid(entityType, rawId);
          tableMap.set(rawId, newUid);
          await db.run(
            `UPDATE ${table} SET id = ?, serverId = ? WHERE id = ?`,
            [newUid, Number(rawId), rawId]
          );
        } else {
          // Ancien identifiant local non-UUID (ex: REC-..., DIST-...) -> UUIDv7 permanent unique
          const newUid = generateUuidV7();
          tableMap.set(rawId, newUid);
          await db.run(`UPDATE ${table} SET id = ? WHERE id = ?`, [newUid, rawId]);
        }
      }
    }

    // 4. Mettre à jour les colonnes FK enfants vers les nouveaux sync_uid
    await rewriteForeignKeyColumn(db, 'accounts', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'distributions', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'distribution_items', 'distributionId', 'DISTRIBUTION', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'distribution_items', 'articleId', 'ARTICLE', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'recoveries', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'recoveries', 'distributionId', 'DISTRIBUTION', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'orders', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'order_items', 'orderId', 'ORDER', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'order_items', 'articleId', 'ARTICLE', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'client_reliquats', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'commercial_stock_items', 'articleId', 'ARTICLE', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_packs', 'tontineSessionId', 'TONTINE_SESSION', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_pack_items', 'packId', 'TONTINE_PACK', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_pack_items', 'articleId', 'ARTICLE', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_members', 'clientId', 'CLIENT', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_members', 'tontineSessionId', 'TONTINE_SESSION', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_member_amount_history', 'tontineMemberId', 'TONTINE_MEMBER', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_collections', 'tontineMemberId', 'TONTINE_MEMBER', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_deliveries', 'tontineMemberId', 'TONTINE_MEMBER', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_delivery_items', 'tontineDeliveryId', 'TONTINE_DELIVERY', idMapByEntity);
    await rewriteForeignKeyColumn(db, 'tontine_delivery_items', 'articleId', 'ARTICLE', idMapByEntity);

    // 5. Migrer les saisies locales non synchronisées (isSync = 0 / dirty) dans sync_outbox
    await migratePendingRowsToOutbox(db);

    // 6. Supprimer l'ancienne table id_mappings (devenue totalement inutile)
    await db.execute('DROP TABLE IF EXISTS id_mappings;');
  } finally {
    await db.execute('PRAGMA foreign_keys = ON;', false);
  }

  await logFn('[Migration v53] Offline-safe migration to Mobile Sync Engine v2 completed.');
}

async function rewriteForeignKeyColumn(
  db: SQLiteDBConnection,
  table: string,
  fkColumn: string,
  parentType: SyncEntityType,
  idMapByEntity: Map<SyncEntityType, Map<string, string>>
): Promise<void> {
  if (!(await tableExists(db, table))) {
    return;
  }
  const parentMap = idMapByEntity.get(parentType);
  const distinctRes = await db.query(
    `SELECT DISTINCT ${fkColumn} AS fkVal FROM ${table} WHERE ${fkColumn} IS NOT NULL AND ${fkColumn} <> ''`
  );
  for (const row of distinctRes?.values ?? []) {
    const rawFk = String(row.fkVal ?? '').trim();
    if (!rawFk || isUuid(rawFk)) {
      continue;
    }
    const mapped = parentMap?.get(rawFk)
      ?? (isNumericServerId(rawFk) ? legacySyncUid(parentType, rawFk) : null);
    if (mapped && mapped !== rawFk) {
      await db.run(`UPDATE ${table} SET ${fkColumn} = ? WHERE ${fkColumn} = ?`, [mapped, rawFk]);
    }
  }
}

async function migratePendingRowsToOutbox(db: SQLiteDBConnection): Promise<void> {
  const now = new Date().toISOString();

  // Localités créées hors ligne (sans commercial : la file les envoie avec le compte connecté)
  if (await tableExists(db, 'localities')) {
    const res = await db.query(`SELECT * FROM localities WHERE isSync = 0 AND isLocal = 1`);
    for (const l of res?.values ?? []) {
      await db.run(`UPDATE localities SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [l.id]);
      await insertOutboxRow(db, {
        commercialUsername: '*',
        aggregateType: 'LOCALITY',
        aggregateUid: String(l.id),
        operation: 'CREATE',
        payload: { name: l.name },
        dependsOnUid: null,
        now
      });
    }
  }

  // Clients créés / modifiés / renouvelés hors ligne, et photos changées
  if (await tableExists(db, 'clients')) {
    const res = await db.query(
      `SELECT * FROM clients
       WHERE isSync = 0 OR updated = 1 OR updatedInfo = 1 OR pendingRenewal = 1 OR updatedPhoto = 1`
    );
    for (const c of res?.values ?? []) {
      const isCreate = Number(c.isLocal) === 1 && Number(c.isSync) === 0;
      const renew = Number(c.pendingRenewal) === 1;
      const edited = Number(c.isSync) === 0 || Number(c.updated) === 1 || Number(c.updatedInfo) === 1;
      if (isCreate || renew || edited) {
        const op = renew ? 'RENEW' : (isCreate ? 'CREATE' : 'UPDATE_INFO');
        await db.run(`UPDATE clients SET syncState = ? WHERE id = ?`, [isCreate ? 'DIRTY_CREATE' : 'DIRTY_UPDATE', c.id]);
        // Les colonnes de photo contiennent un chemin de fichier : elles partent par la file des médias.
        const { cardPhoto: _card, profilPhoto: _profil, ...payload } = c;
        await insertOutboxRow(db, {
          commercialUsername: String(c.commercial ?? ''),
          aggregateType: 'CLIENT',
          aggregateUid: String(c.id),
          operation: op,
          // La version précédente ne relevait pas tout ce que le serveur exige aujourd'hui.
          payload: { ...payload, capturedByPreviousVersion: true },
          dependsOnUid: null,
          now
        });
      }
      if (isCreate || renew || Number(c.updatedPhoto) === 1) {
        await insertMediaRows(db, c, now);
      }
    }
  }

  // Comptes des clients créés hors ligne
  if (await tableExists(db, 'accounts')) {
    const res = await db.query(`SELECT * FROM accounts WHERE isSync = 0 AND isLocal = 1`);
    for (const a of res?.values ?? []) {
      await db.run(`UPDATE accounts SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [a.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(a.commercialUsername ?? ''),
        aggregateType: 'ACCOUNT',
        aggregateUid: String(a.id),
        operation: 'CREATE',
        payload: {
          clientUid: a.clientId,
          accountNumber: a.accountNumber,
          accountBalance: a.accountBalance ?? 0,
          status: a.status ?? 'ACTIF'
        },
        dependsOnUid: a.clientId ? String(a.clientId) : null,
        now
      });
    }
  }

  // Commandes prises hors ligne
  if (await tableExists(db, 'orders')) {
    const res = await db.query(`SELECT * FROM orders WHERE isSync = 0 AND isLocal = 1`);
    for (const o of res?.values ?? []) {
      const itemsRes = await db.query(`SELECT * FROM order_items WHERE orderId = ?`, [o.id]);
      await db.run(`UPDATE orders SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [o.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(o.commercialId ?? ''),
        aggregateType: 'ORDER',
        aggregateUid: String(o.id),
        operation: 'CREATE',
        payload: {
          clientUid: o.clientId,
          confirmedAmount: o.confirmedAmount,
          operationConsentCode: o.operationConsentCode,
          items: (itemsRes?.values ?? []).map((i: any) => ({
            articleUid: i.articleId,
            quantity: i.quantity,
            substitutedFromArticleId: i.substitutedFromArticleId ?? null
          }))
        },
        dependsOnUid: o.clientId ? String(o.clientId) : null,
        now
      });
    }
  }

  // Distributions créées hors ligne
  if (await tableExists(db, 'distributions')) {
    const res = await db.query(`SELECT * FROM distributions WHERE isSync = 0 AND isLocal = 1`);
    for (const d of res?.values ?? []) {
      const itemsRes = await db.query(`SELECT * FROM distribution_items WHERE distributionId = ?`, [d.id]);
      await db.run(`UPDATE distributions SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [d.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(d.commercialId ?? ''),
        aggregateType: 'DISTRIBUTION',
        aggregateUid: String(d.id),
        operation: 'CREATE',
        payload: {
          ...d,
          clientUid: d.clientId,
          items: (itemsRes?.values ?? []).map(toPushDeliveryItem)
        },
        dependsOnUid: d.clientId ? String(d.clientId) : null,
        now
      });
    }
  }

  // Recouvrements créés hors ligne
  if (await tableExists(db, 'recoveries')) {
    const res = await db.query(`SELECT * FROM recoveries WHERE isSync = 0 AND isLocal = 1`);
    for (const r of res?.values ?? []) {
      await db.run(`UPDATE recoveries SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [r.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(r.commercialId ?? ''),
        aggregateType: 'RECOVERY',
        aggregateUid: String(r.id),
        operation: 'CREATE',
        payload: {
          ...r,
          distributionUid: r.distributionId,
          clientUid: r.clientId,
          reference: r.reference ?? r.id,
          operationDate: r.paymentDate
        },
        dependsOnUid: r.distributionId ? String(r.distributionId) : null,
        now
      });
    }
  }

  // Membres tontine créés / modifiés hors ligne
  if (await tableExists(db, 'tontine_members')) {
    const res = await db.query(`SELECT * FROM tontine_members WHERE isSync = 0`);
    for (const m of res?.values ?? []) {
      const isCreate = Number(m.isLocal) === 1;
      await db.run(`UPDATE tontine_members SET syncState = ? WHERE id = ?`, [isCreate ? 'DIRTY_CREATE' : 'DIRTY_UPDATE', m.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(m.commercialUsername ?? ''),
        aggregateType: 'TONTINE_MEMBER',
        aggregateUid: String(m.id),
        operation: isCreate ? 'CREATE' : 'UPDATE',
        payload: { ...m, clientUid: m.clientId, tontineSessionUid: m.tontineSessionId },
        dependsOnUid: isCreate && m.clientId ? String(m.clientId) : null,
        now
      });
    }
  }

  // Collectes tontine créées hors ligne
  if (await tableExists(db, 'tontine_collections')) {
    const res = await db.query(`SELECT * FROM tontine_collections WHERE isSync = 0 AND isLocal = 1`);
    for (const c of res?.values ?? []) {
      await db.run(`UPDATE tontine_collections SET syncState = 'DIRTY_CREATE' WHERE id = ?`, [c.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(c.commercialUsername ?? ''),
        aggregateType: 'TONTINE_COLLECTION',
        aggregateUid: String(c.id),
        operation: 'CREATE',
        payload: { ...c, tontineMemberUid: c.tontineMemberId },
        dependsOnUid: c.tontineMemberId ? String(c.tontineMemberId) : null,
        now
      });
    }
  }

  // Livraisons tontine créées / remises hors ligne
  if (await tableExists(db, 'tontine_deliveries')) {
    const res = await db.query(
      `SELECT * FROM tontine_deliveries WHERE isSync = 0 OR needsDeliverSync = 1 OR needsItemsSync = 1`
    );
    for (const d of res?.values ?? []) {
      const itemsRes = await db.query(`SELECT * FROM tontine_delivery_items WHERE tontineDeliveryId = ?`, [d.id]);
      const isCreate = Number(d.isLocal) === 1 && Number(d.isSync) === 0;
      const op = isCreate ? 'CREATE' : (Number(d.needsDeliverSync) === 1 ? 'DELIVER' : 'REPLACE_ITEMS');
      await db.run(`UPDATE tontine_deliveries SET syncState = ? WHERE id = ?`, [isCreate ? 'DIRTY_CREATE' : 'DIRTY_UPDATE', d.id]);
      await insertOutboxRow(db, {
        commercialUsername: String(d.commercialUsername ?? ''),
        aggregateType: 'TONTINE_DELIVERY',
        aggregateUid: String(d.id),
        operation: op,
        payload: {
          ...d,
          tontineMemberUid: d.tontineMemberId,
          items: (itemsRes?.values ?? []).map(toPushDeliveryItem)
        },
        dependsOnUid: isCreate && d.tontineMemberId ? String(d.tontineMemberId) : null,
        now
      });
    }
  }
}

/** Photos d'un client à envoyer après sa fiche, comme à la saisie. */
async function insertMediaRows(db: SQLiteDBConnection, client: any, now: string): Promise<void> {
  for (const fieldName of ['profilPhoto', 'cardPhoto']) {
    const path = client[fieldName];
    if (!path) {
      continue;
    }
    await db.run(
      `INSERT INTO media_outbox (
        mediaId, commercialUsername, entityType, entityUid, fieldName,
        localFilePath, cardType, cardNumber, status, retryCount, createdAt
      ) VALUES (?, ?, 'CLIENT', ?, ?, ?, ?, ?, 'PENDING', 0, ?)`,
      [
        generateUuidV7(),
        String(client.commercial ?? ''),
        String(client.id),
        fieldName,
        String(path),
        client.cardType ?? null,
        client.cardID ?? null,
        now
      ]
    );
  }
}

async function insertOutboxRow(
  db: SQLiteDBConnection,
  row: {
    commercialUsername: string;
    aggregateType: SyncEntityType;
    aggregateUid: string;
    operation: string;
    payload: Record<string, any>;
    dependsOnUid: string | null;
    now: string;
  }
): Promise<void> {
  const priority = resolveMutationPriority(row.aggregateType, row.operation);
  await db.run(
    `INSERT OR IGNORE INTO sync_outbox (
      mutationId, commercialUsername, aggregateType, aggregateUid, operation,
      payloadJson, dirtyFieldsJson, dependsOnUid, baseServerSeq, status,
      priority, retryCount, createdAt, updatedAt
    ) VALUES (?, ?, ?, ?, ?, ?, '[]', ?, 0, 'PENDING', ?, 0, ?, ?)`,
    [
      generateUuidV7(),
      row.commercialUsername,
      row.aggregateType,
      row.aggregateUid,
      row.operation,
      JSON.stringify(row.payload),
      row.dependsOnUid,
      priority,
      row.now,
      row.now
    ]
  );
}

async function tableExists(db: SQLiteDBConnection, tableName: string): Promise<boolean> {
  const res = await db.query(
    `SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?`,
    [tableName]
  );
  return (res?.values?.length ?? 0) > 0;
}
