import { Injectable } from '@angular/core';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { DatabaseService } from '../services/database.service';
import { buildFieldLevelMergeUpdate, buildGuardedUpsert } from './guarded-upsert.util';
import {
  PushMutationResult,
  SyncCursorState,
  SyncDelete,
  SyncEntityType,
  SyncRecord
} from './sync-v2.models';
import { SyncOutboxRepository } from './sync-outbox.repository';
import { generateUuidV7 } from './uid.util';
import { SyncedSubstituteLink, replaceLocalSubstituteStatements } from '../services/article-substitute.service';

const ENTITY_TABLE_MAP: Partial<Record<SyncEntityType, string>> = {
  PARAMETER: 'parameters',
  ARTICLE: 'articles',
  LOCALITY: 'localities',
  COMMERCIAL_STOCK: 'commercial_stock_items',
  CLIENT: 'clients',
  ACCOUNT: 'accounts',
  DISTRIBUTION: 'distributions',
  RECOVERY: 'recoveries',
  ORDER: 'orders',
  RELIQUAT: 'client_reliquats',
  TONTINE_SESSION: 'tontine_sessions',
  TONTINE_PACK: 'tontine_packs',
  TONTINE_MEMBER: 'tontine_members',
  TONTINE_AMOUNT_HISTORY: 'tontine_member_amount_history',
  TONTINE_COLLECTION: 'tontine_collections',
  TONTINE_DELIVERY: 'tontine_deliveries'
};

/**
 * Applique atomiquement dans SQLite les lots reçus du serveur (`/bootstrap`, `/pull`, ACK `/push`) :
 * - Zéro `syncHash`, zéro `INSERT OR REPLACE`, zéro réécriture de clé primaire.
 * - `GuardedUpsert` natif (`WHERE syncState = 'SYNCED' AND excluded.serverSeq >= table.serverSeq`).
 * - Merge automatique par champ pour les entités en état `DIRTY_UPDATE` : les colonnes modifiées
 *   localement (`dirtyFields`) ne sont JAMAIS écrasées par un pull serveur.
 * - Tombstones protégés : un `DELETE` serveur sur une ligne `DIRTY_*` passe la ligne en `CONFLICT`
 *   au lieu de détruire silencieusement la saisie locale.
 */
@Injectable({
  providedIn: 'root'
})
export class SyncApplierService {
  constructor(
    private readonly databaseService: DatabaseService,
    private readonly outboxRepository: SyncOutboxRepository
  ) {}

  async applyPageAtomically(
    upserts: SyncRecord[],
    deletes: SyncDelete[],
    nextCursorState: SyncCursorState | null,
    commercialUsername: string,
    forceAcceptServerAck: boolean = false
  ): Promise<{ appliedUpserts: number; appliedDeletes: number; domainsChanged: SyncEntityType[] }> {
    const statements: capSQLiteSet[] = [];
    const domainsChanged = new Set<SyncEntityType>();
    const now = new Date().toISOString();

    // 1. Pré-charger les lignes DIRTY_UPDATE existantes pour les tables mutables (clients, tontine_members)
    const dirtyClients = await this.loadDirtyUpdateMap('clients', upserts, 'CLIENT');
    const dirtyMembers = await this.loadDirtyUpdateMap('tontine_members', upserts, 'TONTINE_MEMBER');

    for (const record of upserts) {
      domainsChanged.add(record.entityType);

      if (!forceAcceptServerAck && record.entityType === 'CLIENT' && dirtyClients.has(record.uid)) {
        const mergeStmt = buildFieldLevelMergeUpdate(
          'clients',
          record.uid,
          this.mapClientColumns(record, now),
          dirtyClients.get(record.uid)!,
          record.serverSeq
        );
        if (mergeStmt) {
          statements.push(mergeStmt);
        }
        continue;
      }

      if (!forceAcceptServerAck && record.entityType === 'TONTINE_MEMBER' && dirtyMembers.has(record.uid)) {
        const mergeStmt = buildFieldLevelMergeUpdate(
          'tontine_members',
          record.uid,
          this.mapTontineMemberColumns(record, now),
          dirtyMembers.get(record.uid)!,
          record.serverSeq
        );
        if (mergeStmt) {
          statements.push(mergeStmt);
        }
        continue;
      }

      statements.push(...this.buildUpsertStatementsForRecord(record, now, forceAcceptServerAck));
    }

    // 2. Tombstones DELETE protégés (ne détruit jamais une ligne locale DIRTY_*)
    // Le serveur liste les parents d'abord : on supprime les enfants avant, pour les clés étrangères.
    for (const del of [...deletes].reverse()) {
      domainsChanged.add(del.entityType);
      const table = ENTITY_TABLE_MAP[del.entityType];
      if (!table) {
        continue;
      }
      if (del.entityType === 'PARAMETER') {
        statements.push({
          statement: `DELETE FROM parameters WHERE syncUid = ?`,
          values: [del.uid]
        });
        continue;
      }

      // Le stock commercial porte l'identifiant de synchro dans `uid` ; `id` y est un compteur local.
      const key = del.entityType === 'COMMERCIAL_STOCK' ? 'uid' : 'id';
      const dirtyRow = await this.findDirtyRowForTombstone(table, del.uid, key);
      if (dirtyRow) {
        statements.push({
          statement: `UPDATE ${table} SET syncState = 'CONFLICT', serverSeq = MAX(COALESCE(serverSeq, 0), ?) WHERE ${key} = ?`,
          values: [del.serverSeq, del.uid]
        });
        await this.outboxRepository.recordConflict({
          commercialUsername,
          entityType: del.entityType,
          entityUid: del.uid,
          localSnapshot: dirtyRow,
          serverSnapshot: { deletedOnServer: true, serverSeq: del.serverSeq },
          overriddenFields: ['*'],
          resolution: 'OPEN'
        });
      } else {
        statements.push(...this.buildCascadeChildDeletes(del.entityType, del.uid));
        statements.push({
          statement: `DELETE FROM ${table} WHERE ${key} = ? AND COALESCE(syncState, 'SYNCED') = 'SYNCED'`,
          values: [del.uid]
        });
      }
    }

    // 3. Mise à jour du curseur dans la MÊME transaction SQLite atomique
    if (nextCursorState) {
      statements.push(this.outboxRepository.buildSaveCursorStatement(nextCursorState));
    }

    if (statements.length > 0) {
      await this.databaseService.executeSet(statements);
    }

    return {
      appliedUpserts: upserts.length,
      appliedDeletes: deletes.length,
      domainsChanged: Array.from(domainsChanged)
    };
  }

  /**
   * Applique l'ACK serveur d'une mutation poussée :
   * - Zéro réécriture de clé primaire (l'UUID reste identique à jamais).
   * - Si le serveur a dû appliquer sa priorité sur certains champs lors d'un merge (`serverOverriddenFields`),
   *   journalise une notice `AUTO_SERVER_WINS` non bloquante dans `sync_conflicts`.
   */
  async applyPushAck(
    result: PushMutationResult,
    entityType: SyncEntityType,
    commercialUsername: string
  ): Promise<void> {
    if (result.canonicalEntity) {
      await this.applyPageAtomically([result.canonicalEntity], [], null, commercialUsername, true);
    } else {
      const table = ENTITY_TABLE_MAP[entityType];
      if (table && entityType !== 'PARAMETER') {
        const now = new Date().toISOString();
        await this.databaseService.execute(
          `UPDATE ${table}
           SET serverId = COALESCE(?, serverId),
               serverSeq = MAX(COALESCE(serverSeq, 0), ?),
               syncState = 'SYNCED',
               dirtyFields = NULL,
               isSync = 1,
               isLocal = 0,
               syncDate = ?
           WHERE id = ?`,
          [result.serverId, result.serverSeq ?? 0, now, result.uid]
        );
      }
    }

    await this.outboxRepository.markAcked(result.mutationId);

    if (result.serverOverriddenFields && result.serverOverriddenFields.length > 0) {
      await this.outboxRepository.recordConflict({
        commercialUsername,
        entityType,
        entityUid: result.uid,
        localSnapshot: null,
        serverSnapshot: result.canonicalEntity?.payload ?? null,
        overriddenFields: result.serverOverriddenFields,
        resolution: 'AUTO_SERVER_WINS'
      });
    }
  }

  // --------------------------------------------------------------------------
  // Builders d'UPSERT typés par entité (colonnes locales préservées)
  // --------------------------------------------------------------------------

  private buildUpsertStatementsForRecord(
    record: SyncRecord,
    now: string,
    forceAck: boolean
  ): capSQLiteSet[] {
    const p = record.payload ?? {};
    switch (record.entityType) {
      case 'PARAMETER':
        return [{
          statement: `INSERT INTO parameters (key, value, description, syncDate, syncUid)
                      VALUES (?, ?, ?, ?, ?)
                      ON CONFLICT(key) DO UPDATE SET
                        value = excluded.value,
                        description = excluded.description,
                        syncDate = excluded.syncDate,
                        syncUid = excluded.syncUid`,
          values: [p['key'], p['value'] ?? null, p['description'] ?? null, now, record.uid]
        }];

      case 'ARTICLE': {
        const substitutes = Array.isArray(p['substitutes'])
          ? replaceLocalSubstituteStatements(record.uid, p['substitutes'] as SyncedSubstituteLink[])
          : [];
        return [buildGuardedUpsert({
          table: 'articles',
          columns: [
            'id', 'serverId', 'name', 'commercialName', 'marque', 'model', 'type',
            'creditSalePrice', 'sellingPrice', 'warehouseOnHandQuantity',
            'warehouseReservedQuantity', 'warehouseAvailableQuantity', 'warehouseStockAt',
            'state', 'isSync', 'lastUpdate', 'serverSeq', 'syncState'
          ],
          values: [
            record.uid, record.serverId, p['name'] ?? '', p['commercialName'] ?? p['name'] ?? '',
            p['marque'] ?? null, p['model'] ?? null, p['type'] ?? null,
            p['creditSalePrice'] ?? 0, p['sellingPrice'] ?? 0,
            p['warehouseOnHandQuantity'] ?? 0, p['warehouseReservedQuantity'] ?? 0,
            p['warehouseAvailableQuantity'] ?? 0, now, p['state'] ?? 'ENABLED',
            1, now, record.serverSeq, 'SYNCED'
          ],
          forceAcceptServerAck: forceAck
        }), ...substitutes];
      }

      case 'LOCALITY':
        return [buildGuardedUpsert({
          table: 'localities',
          columns: [
            'id', 'serverId', 'name', 'region', 'isActive', 'isLocal', 'isSync',
            'syncDate', 'createdAt', 'serverSeq', 'syncState', 'dirtyFields'
          ],
          insertOnlyColumns: ['createdAt'],
          values: [
            record.uid, record.serverId, p['name'] ?? '', p['region'] ?? 'Maritime',
            p['isActive'] === false ? 0 : 1, 0, 1, now, p['createdAt'] ?? now,
            record.serverSeq, 'SYNCED', null
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'COMMERCIAL_STOCK':
        // Un rafraîchissement en ligne écrit des positions sans `uid` : la position reçue les remplace,
        // sinon le même article compterait deux fois.
        return [{
          statement: `DELETE FROM commercial_stock_items
            WHERE uid IS NULL AND articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = ?`,
          values: [p['articleUid'], p['commercialUsername'] ?? '', p['activityType'] ?? 'CREDIT']
        }, buildGuardedUpsert({
          table: 'commercial_stock_items',
          pkColumn: 'uid',
          columns: [
            'uid', 'serverId', 'articleId', 'quantityRemaining', 'commercialUsername',
            'updatedAt', 'unitPrice', 'activityType', 'serverSeq', 'syncState'
          ],
          values: [
            record.uid, record.serverId, p['articleUid'], p['quantityRemaining'] ?? 0,
            p['commercialUsername'] ?? '', p['updatedAt'] ?? now,
            p['unitPrice'] ?? 0, p['activityType'] ?? 'CREDIT', record.serverSeq, 'SYNCED'
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'CLIENT': {
        if (String(record.payload?.['activationStatus'] ?? '').toUpperCase() === 'ARCHIVED') {
          return [
            ...this.buildCascadeChildDeletes('CLIENT', record.uid),
            { statement: `DELETE FROM clients WHERE id = ? AND COALESCE(syncState, 'SYNCED') = 'SYNCED'`, values: [record.uid] }
          ];
        }
        const cols = this.mapClientColumns(record, now);
        return [buildGuardedUpsert({
          table: 'clients',
          columns: ['id', ...Object.keys(cols), 'isLocal', 'isSync', 'syncDate', 'serverSeq', 'syncState', 'dirtyFields', 'updated', 'updatedInfo', 'pendingRenewal'],
          insertOnlyColumns: ['createdAt'],
          values: [record.uid, ...Object.values(cols), 0, 1, now, record.serverSeq, 'SYNCED', null, 0, 0, 0],
          forceAcceptServerAck: forceAck
        })];
      }

      case 'ACCOUNT':
        return [buildGuardedUpsert({
          table: 'accounts',
          columns: [
            'id', 'serverId', 'accountNumber', 'accountBalance', 'status', 'clientId',
            'commercialUsername', 'isLocal', 'isSync', 'syncDate', 'createdAt',
            'updated', 'serverSeq', 'syncState', 'dirtyFields'
          ],
          insertOnlyColumns: ['createdAt'],
          values: [
            record.uid, record.serverId, p['accountNumber'] ?? '', p['accountBalance'] ?? 0,
            p['status'] ?? 'ACTIF', p['clientUid'] ?? null, p['commercialUsername'] ?? null,
            0, 1, now, p['createdAt'] ?? now, 0, record.serverSeq, 'SYNCED', null
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'DISTRIBUTION': {
        const items: any[] = Array.isArray(p['items']) ? p['items'] : [];
        const stmts: capSQLiteSet[] = [
          buildGuardedUpsert({
            table: 'distributions',
            columns: [
              'id', 'serverId', 'reference', 'creditId', 'totalAmount', 'paidAmount',
              'advance', 'remainingAmount', 'dailyPayment', 'startDate', 'endDate',
              'status', 'clientId', 'commercialId', 'isLocal', 'isSync', 'syncDate',
              'createdAt', 'articleCount', 'creditPurpose', 'carnetVerified',
              'carnetVerifiedAt', 'carnetVerifiedBy', 'syncRefusal',
              'serverSeq', 'syncState', 'dirtyFields'
            ],
            insertOnlyColumns: ['createdAt'],
            values: [
              record.uid, record.serverId, p['reference'] ?? null, record.serverId != null ? String(record.serverId) : null,
              p['totalAmount'] ?? 0, p['paidAmount'] ?? 0, p['advance'] ?? 0,
              p['remainingAmount'] ?? 0, p['dailyPayment'] ?? 0, p['startDate'] ?? null,
              p['endDate'] ?? null, p['status'] ?? 'INPROGRESS', p['clientUid'] ?? null,
              p['commercialUsername'] ?? null, 0, 1, now, p['createdAt'] ?? now,
              items.length, p['creditPurpose'] ?? 'PERSONAL', p['carnetVerified'] ? 1 : 0,
              p['carnetVerifiedAt'] ?? null, p['carnetVerifiedBy'] ?? null, null,
              record.serverSeq, 'SYNCED', null
            ],
            forceAcceptServerAck: forceAck
          })
        ];
        if (items.length > 0) {
          stmts.push({
            statement: `DELETE FROM distribution_items WHERE distributionId = ?
                        AND EXISTS (SELECT 1 FROM distributions WHERE id = ? AND COALESCE(syncState, 'SYNCED') = 'SYNCED')`,
            values: [record.uid, record.uid]
          });
          for (const it of items) {
            stmts.push({
              statement: `INSERT INTO distribution_items (
                id, distributionId, articleId, quantity, unitPrice, totalPrice, substitutedFromArticleId
              ) VALUES (?, ?, ?, ?, ?, ?, ?)
              ON CONFLICT(id) DO UPDATE SET
                articleId = excluded.articleId,
                quantity = excluded.quantity,
                unitPrice = excluded.unitPrice,
                totalPrice = excluded.totalPrice,
                substitutedFromArticleId = excluded.substitutedFromArticleId`,
              values: [
                it.uid ?? generateUuidV7(), record.uid, it.articleUid ?? null,
                it.quantity ?? 0, it.unitPrice ?? 0, it.totalPrice ?? 0,
                it.substitutedFromArticleId ?? null
              ]
            });
          }
        }
        return stmts;
      }

      case 'RECOVERY':
        return [buildGuardedUpsert({
          table: 'recoveries',
          columns: [
            'id', 'serverId', 'amount', 'paymentDate', 'distributionId', 'clientId',
            'commercialId', 'isLocal', 'isSync', 'syncDate', 'createdAt',
            'isDefaultStake', 'reliquatGeneratedAmount', 'reliquatUsedAmount',
            'operationConsentCode', 'confirmedAmount', 'serverSeq', 'syncState', 'dirtyFields'
          ],
          insertOnlyColumns: ['createdAt'],
          values: [
            record.uid, record.serverId, p['amount'] ?? 0, p['paymentDate'] ?? now,
            p['distributionUid'] ?? null, p['clientUid'] ?? null, p['commercialUsername'] ?? null,
            0, 1, now, p['createdAt'] ?? now, p['isDefaultStake'] ? 1 : 0,
            p['reliquatGeneratedAmount'] ?? 0, p['reliquatUsedAmount'] ?? 0,
            p['operationConsentCode'] ?? null, p['confirmedAmount'] ?? null,
            record.serverSeq, 'SYNCED', null
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'ORDER': {
        const items: any[] = Array.isArray(p['items']) ? p['items'] : [];
        const stmts: capSQLiteSet[] = [
          buildGuardedUpsert({
            table: 'orders',
            columns: [
              'id', 'serverId', 'reference', 'totalAmount', 'startDate', 'status',
              'clientId', 'commercialId', 'isLocal', 'isSync', 'syncDate', 'createdAt',
              'articleCount', 'operationConsentCode', 'confirmedAmount',
              'serverSeq', 'syncState', 'dirtyFields'
            ],
            insertOnlyColumns: ['createdAt'],
            values: [
              record.uid, record.serverId, p['reference'] ?? '', p['totalAmount'] ?? 0,
              p['startDate'] ?? now, p['status'] ?? 'PENDING', p['clientUid'] ?? '',
              p['commercialUsername'] ?? '', 0, 1, now, p['createdAt'] ?? now,
              items.length, p['operationConsentCode'] ?? null, p['confirmedAmount'] ?? null,
              record.serverSeq, 'SYNCED', null
            ],
            forceAcceptServerAck: forceAck
          })
        ];
        if (items.length > 0) {
          stmts.push({
            statement: `DELETE FROM order_items WHERE orderId = ?
                        AND EXISTS (SELECT 1 FROM orders WHERE id = ? AND COALESCE(syncState, 'SYNCED') = 'SYNCED')`,
            values: [record.uid, record.uid]
          });
          for (const it of items) {
            stmts.push({
              statement: `INSERT INTO order_items (
                id, orderId, articleId, quantity, unitPrice, totalPrice, articleName, substitutedFromArticleId
              ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
              ON CONFLICT(id) DO UPDATE SET
                quantity = excluded.quantity,
                unitPrice = excluded.unitPrice,
                totalPrice = excluded.totalPrice`,
              values: [
                it.uid ?? generateUuidV7(), record.uid, it.articleUid ?? '',
                it.quantity ?? 0, it.unitPrice ?? 0, it.totalPrice ?? 0,
                it.articleName ?? null, it.substitutedFromArticleId ?? null
              ]
            });
          }
        }
        return stmts;
      }

      case 'RELIQUAT':
        return [buildGuardedUpsert({
          table: 'client_reliquats',
          columns: [
            'id', 'serverId', 'clientId', 'commercialId', 'totalAmount', 'lastRecoveryId',
            'lastAccountedDate', 'createdAt', 'updatedAt', 'isSync', 'syncDate', 'serverSeq', 'syncState'
          ],
          insertOnlyColumns: ['createdAt'],
          values: [
            record.uid, record.serverId, p['clientUid'] ?? null, p['commercialUsername'] ?? '',
            p['totalAmount'] ?? 0, p['lastRecoveryId'] ?? null, p['lastAccountedDate'] ?? null,
            now, now, 1, now, record.serverSeq, 'SYNCED'
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'TONTINE_SESSION':
        return [buildGuardedUpsert({
          table: 'tontine_sessions',
          columns: [
            'id', 'serverId', 'year', 'name', 'code', 'kind', 'startDate', 'endDate',
            'status', 'totalCollected', 'societyShareAdjustmentMode',
            'membershipFeeStaff', 'membershipFeeCustomerSpace', 'isSync',
            'syncDate', 'serverSeq', 'syncState'
          ],
          values: [
            record.uid, record.serverId, p['year'] ?? null, p['name'] ?? null,
            p['code'] ?? null, p['kind'] ?? 'ANNUAL', p['startDate'] ?? null,
            p['endDate'] ?? null, p['status'] ?? 'ACTIVE', p['totalCollected'] ?? 0,
            p['societyShareAdjustmentMode'] ?? null,
            p['membershipFeeStaff'] ?? 0, p['membershipFeeCustomerSpace'] ?? 0,
            1, now, record.serverSeq, 'SYNCED'
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'TONTINE_PACK': {
        const items: any[] = Array.isArray(p['items']) ? p['items'] : [];
        const stmts: capSQLiteSet[] = [
          buildGuardedUpsert({
            table: 'tontine_packs',
            columns: [
              'id', 'serverId', 'tontineSessionId', 'code', 'name', 'retailValue',
              'packPrice', 'discountAmount', 'associatedDailyStake', 'quota',
              'enrolledCount', 'status', 'enrollmentStartDate', 'enrollmentEndDate', 'serverSeq', 'syncState'
            ],
            values: [
              record.uid, record.serverId, p['tontineSessionUid'] ?? null, p['code'] ?? '',
              p['name'] ?? '', p['retailValue'] ?? 0, p['packPrice'] ?? 0,
              p['discountAmount'] ?? 0, p['associatedDailyStake'] ?? 0, p['quota'] ?? null,
              p['enrolledCount'] ?? 0, p['status'] ?? 'PUBLISHED',
              p['enrollmentStartDate'] ?? null, p['enrollmentEndDate'] ?? null, record.serverSeq, 'SYNCED'
            ],
            forceAcceptServerAck: forceAck
          })
        ];
        if (items.length > 0) {
          stmts.push({ statement: `DELETE FROM tontine_pack_items WHERE packId = ?`, values: [record.uid] });
          for (const it of items) {
            stmts.push({
              statement: `INSERT INTO tontine_pack_items (
                id, packId, articleId, articleName, quantity, tontineUnitPrice,
                retailLineAmount, allocatedLineAmount, serverId, slotLabel, defaultArticleId, variantsJson
              ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
              ON CONFLICT(id) DO UPDATE SET
                quantity = excluded.quantity,
                tontineUnitPrice = excluded.tontineUnitPrice`,
              values: [
                it.uid ?? generateUuidV7(), record.uid, it.articleUid ?? null,
                it.articleName ?? '', it.quantity ?? 0, it.tontineUnitPrice ?? 0,
                it.retailLineAmount ?? 0, it.allocatedLineAmount ?? 0,
                it.serverId ?? null, it.slotLabel ?? null, it.defaultArticleUid ?? null,
                JSON.stringify(it.variants ?? [])
              ]
            });
          }
        }
        return stmts;
      }

      case 'TONTINE_MEMBER': {
        const cols = this.mapTontineMemberColumns(record, now);
        return [buildGuardedUpsert({
          table: 'tontine_members',
          columns: ['id', ...Object.keys(cols), 'isLocal', 'isSync', 'syncDate', 'serverSeq', 'syncState', 'dirtyFields'],
          values: [record.uid, ...Object.values(cols), 0, 1, now, record.serverSeq, 'SYNCED', null],
          forceAcceptServerAck: forceAck
        })];
      }

      case 'TONTINE_AMOUNT_HISTORY':
        return [buildGuardedUpsert({
          table: 'tontine_member_amount_history',
          columns: [
            'id', 'serverId', 'tontineMemberId', 'amount', 'startDate', 'endDate',
            'creationDate', 'isSync', 'syncDate', 'serverSeq', 'syncState'
          ],
          values: [
            record.uid, record.serverId, p['tontineMemberUid'] ?? null, p['amount'] ?? 0,
            p['startDate'] ?? null, p['endDate'] ?? null, p['creationDate'] ?? now,
            1, now, record.serverSeq, 'SYNCED'
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'TONTINE_COLLECTION':
        return [buildGuardedUpsert({
          table: 'tontine_collections',
          columns: [
            'id', 'serverId', 'tontineMemberId', 'amount', 'collectionDate',
            'commercialUsername', 'isLocal', 'isSync', 'syncDate',
            'isDeliveryCollection', 'notes', 'operationConsentCode', 'confirmedAmount',
            'societyShareAmount', 'contributionMonth', 'advanceToNextMonth',
            'cotisationDate', 'receivedOn', 'deliveryClientReference', 'serverSeq', 'syncState', 'dirtyFields'
          ],
          values: [
            record.uid, record.serverId, p['tontineMemberUid'] ?? null, p['amount'] ?? 0,
            p['collectionDate'] ?? now, p['commercialUsername'] ?? null, 0, 1, now,
            p['isDeliveryCollection'] ? 1 : 0, p['notes'] ?? null,
            p['operationConsentCode'] ?? null, p['confirmedAmount'] ?? null,
            p['societyShareAmount'] ?? 0, p['contributionMonth'] ?? null,
            p['advanceToNextMonth'] ? 1 : 0, p['cotisationDate'] ?? null,
            p['receivedOn'] ?? null, p['deliveryReference'] ?? null, record.serverSeq, 'SYNCED', null
          ],
          forceAcceptServerAck: forceAck
        })];

      case 'TONTINE_DELIVERY': {
        const items: any[] = Array.isArray(p['items']) ? p['items'] : [];
        const stmts: capSQLiteSet[] = [
          buildGuardedUpsert({
            table: 'tontine_deliveries',
            columns: [
              'id', 'serverId', 'reference', 'tontineMemberId', 'commercialUsername',
              'requestDate', 'deliveryDate', 'totalAmount', 'status', 'isLocal', 'isSync',
              'syncDate', 'operationConsentCode', 'needsDeliverSync', 'needsItemsSync',
              'authenticityCode', 'plannedDeliveryDate', 'serverSeq', 'syncState', 'dirtyFields'
            ],
            values: [
              record.uid, record.serverId, p['reference'] ?? null, p['tontineMemberUid'] ?? null,
              p['commercialUsername'] ?? null, p['requestDate'] ?? null, p['deliveryDate'] ?? null,
              p['totalAmount'] ?? 0, p['status'] ?? 'PENDING', 0, 1, now,
              p['operationConsentCode'] ?? null, 0, 0, p['authenticityCode'] ?? null,
              p['plannedDeliveryDate'] ?? null, record.serverSeq, 'SYNCED', null
            ],
            forceAcceptServerAck: forceAck
          })
        ];
        if (items.length > 0) {
          stmts.push({
            statement: `DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?
                        AND EXISTS (SELECT 1 FROM tontine_deliveries WHERE id = ? AND COALESCE(syncState, 'SYNCED') = 'SYNCED')`,
            values: [record.uid, record.uid]
          });
          for (const it of items) {
            stmts.push({
              statement: `INSERT INTO tontine_delivery_items (
                id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, substitutedFromArticleId,
                salePackMode, packCount, unitsPerPack, packLabel
              ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
              ON CONFLICT(id) DO UPDATE SET
                quantity = excluded.quantity,
                unitPrice = excluded.unitPrice,
                totalPrice = excluded.totalPrice,
                salePackMode = excluded.salePackMode,
                packCount = excluded.packCount,
                unitsPerPack = excluded.unitsPerPack,
                packLabel = excluded.packLabel`,
              values: [
                it.uid ?? generateUuidV7(), record.uid, it.articleUid ?? null,
                it.quantity ?? 0, it.unitPrice ?? 0, it.totalPrice ?? 0,
                it.substitutedFromArticleId ?? null,
                it.salePackMode ?? null, it.packCount ?? null, it.unitsPerPack ?? null, it.packLabel ?? null
              ]
            });
          }
        }
        return stmts;
      }
      default:
        return [];
    }
  }

  private mapClientColumns(record: SyncRecord, now: string): Record<string, any> {
    const p = record.payload ?? {};
    return {
      serverId: record.serverId,
      firstname: p['firstname'] ?? '',
      lastname: p['lastname'] ?? '',
      fullName: p['fullName'] ?? `${p['firstname'] ?? ''} ${p['lastname'] ?? ''}`.trim(),
      phone: p['phone'] ?? null,
      address: p['address'] ?? null,
      dateOfBirth: p['dateOfBirth'] ?? null,
      occupation: p['occupation'] ?? null,
      clientType: p['clientType'] ?? 'CLIENT',
      cardType: p['cardType'] ?? null,
      cardID: p['cardID'] ?? null,
      quarter: p['quarter'] ?? null,
      commercial: p['commercial'] ?? null,
      tontineCollector: p['tontineCollector'] ?? null,
      latitude: p['latitude'] ?? 0,
      longitude: p['longitude'] ?? 0,
      mll: p['mll'] ?? null,
      contactPersonName: p['contactPersonName'] ?? null,
      contactPersonPhone: p['contactPersonPhone'] ?? null,
      contactPersonAddress: p['contactPersonAddress'] ?? null,
      code: p['code'] ?? null,
      creditInProgress: p['creditInProgress'] ? 1 : 0,
      businessCreditInProgress: p['businessCreditInProgress'] ? 1 : 0,
      businessCreditAuthorized: p['businessCreditAuthorized'] ? 1 : 0,
      businessCreditAuthorizedBy: p['businessCreditAuthorizedBy'] ?? null,
      businessCreditAuthorizedAt: p['businessCreditAuthorizedAt'] ?? null,
      profilPhotoUrl: p['profilPhotoUrl'] ?? null,
      cardPhotoUrl: p['cardPhotoUrl'] ?? null,
      profilPhotoThumbUrl: p['profilPhotoThumbUrl'] ?? null,
      cardPhotoThumbUrl: p['cardPhotoThumbUrl'] ?? null,
      activationStatus: p['activationStatus'] ?? 'ACTIVE',
      capturedAt: p['capturedAt'] ?? p['createdAt'] ?? now,
      lastRenewedAt: p['lastRenewedAt'] ?? null,
      phoneVerifiedWithClient: p['phoneVerifiedWithClient'] ? 1 : 0,
      activeCycleYear: p['activeCycleYear'] ?? null,
      secretaryVerificationStatus: p['secretaryVerificationStatus'] ?? 'NOT_REQUIRED',
      creditAssignmentStatus: p['creditAssignmentStatus'] ?? null,
      tontineAssignmentStatus: p['tontineAssignmentStatus'] ?? null,
      createdAt: p['createdAt'] ?? now
    };
  }

  private mapTontineMemberColumns(record: SyncRecord, _now: string): Record<string, any> {
    const p = record.payload ?? {};
    return {
      serverId: record.serverId,
      tontineSessionId: p['tontineSessionUid'] ?? null,
      clientId: p['clientUid'] ?? null,
      commercialUsername: p['commercialUsername'] ?? null,
      totalContribution: p['totalContribution'] ?? 0,
      deliveryStatus: p['deliveryStatus'] ?? 'NOT_DELIVERED',
      registrationDate: p['registrationDate'] ?? null,
      frequency: p['frequency'] ?? null,
      amount: p['amount'] ?? null,
      notes: p['notes'] ?? null,
      operationConsentCode: p['operationConsentCode'] ?? null,
      societyShare: p['societyShare'] ?? 0,
      availableContribution: p['availableContribution'] ?? 0,
      validatedMonths: p['validatedMonths'] ?? 0,
      currentMonthDays: p['currentMonthDays'] ?? 0,
      societyShareOverride: p['societyShareOverride'] ?? null,
      societyShareStatus: p['societyShareStatus'] ?? 'AUTO',
      societyShareLocked: p['societyShareLocked'] ? 1 : 0,
      societyShareComputed: p['societyShareComputed'] ?? null,
      tontinePackId: p['tontinePackId'] ?? null,
      formulaType: p['formulaType'] ?? 'FREE',
      packName: p['packName'] ?? null,
      packPrice: p['packPrice'] ?? null,
      packsJson: JSON.stringify(p['packs'] ?? []),
      membershipFeeAmount: p['membershipFeeAmount'] ?? 0,
      membershipFeeSource: p['membershipFeeSource'] ?? null
    };
  }

  private buildCascadeChildDeletes(entityType: SyncEntityType, parentUid: string): capSQLiteSet[] {
    switch (entityType) {
      case 'DISTRIBUTION':
        return [{ statement: `DELETE FROM distribution_items WHERE distributionId = ?`, values: [parentUid] }];
      case 'ORDER':
        return [{ statement: `DELETE FROM order_items WHERE orderId = ?`, values: [parentUid] }];
      case 'TONTINE_DELIVERY':
        return [{ statement: `DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?`, values: [parentUid] }];
      case 'TONTINE_PACK':
        return [{ statement: `DELETE FROM tontine_pack_items WHERE packId = ?`, values: [parentUid] }];
      case 'CLIENT':
        return [
          { statement: `DELETE FROM distribution_items WHERE distributionId IN (SELECT id FROM distributions WHERE clientId = ?)`, values: [parentUid] },
          { statement: `DELETE FROM recoveries WHERE clientId = ?`, values: [parentUid] },
          { statement: `DELETE FROM distributions WHERE clientId = ?`, values: [parentUid] },
          { statement: `DELETE FROM order_items WHERE orderId IN (SELECT id FROM orders WHERE clientId = ?)`, values: [parentUid] },
          { statement: `DELETE FROM orders WHERE clientId = ?`, values: [parentUid] },
          { statement: `DELETE FROM accounts WHERE clientId = ?`, values: [parentUid] }
        ];
      default:
        return [];
    }
  }

  private async loadDirtyUpdateMap(
    table: string,
    upserts: SyncRecord[],
    entityType: SyncEntityType
  ): Promise<Map<string, string[]>> {
    const ids = upserts.filter(u => u.entityType === entityType).map(u => u.uid);
    const map = new Map<string, string[]>();
    if (ids.length === 0) {
      return map;
    }
    const placeholders = ids.map(() => '?').join(', ');
    const res = await this.databaseService.query(
      `SELECT id, dirtyFields FROM ${table} WHERE id IN (${placeholders}) AND syncState = 'DIRTY_UPDATE'`,
      ids
    );
    for (const row of res?.values ?? []) {
      try {
        const parsed = row.dirtyFields ? JSON.parse(row.dirtyFields) : [];
        if (Array.isArray(parsed)) {
          map.set(String(row.id), parsed);
        }
      } catch {
        map.set(String(row.id), []);
      }
    }
    return map;
  }

  private async findDirtyRowForTombstone(table: string, uid: string, key = 'id'): Promise<Record<string, any> | null> {
    const res = await this.databaseService.query(
      `SELECT * FROM ${table} WHERE ${key} = ? AND COALESCE(syncState, 'SYNCED') <> 'SYNCED' LIMIT 1`,
      [uid]
    );
    return res?.values?.[0] ?? null;
  }
}
