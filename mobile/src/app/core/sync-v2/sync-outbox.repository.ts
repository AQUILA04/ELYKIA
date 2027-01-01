import { Injectable } from '@angular/core';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { DatabaseService } from '../services/database.service';
import {
  MediaOutboxItem,
  OutboxMutation,
  OutboxStatus,
  SyncConflictRecord,
  SyncCursorState,
  SyncEntityType,
  resolveMutationPriority
} from './sync-v2.models';
import { generateUuidV7 } from './uid.util';

export interface EnqueueMutationInput {
  mutationId?: string;
  commercialUsername: string;
  aggregateType: SyncEntityType;
  aggregateUid: string;
  operation: string;
  payload: Record<string, any>;
  dirtyFields?: string[];
  dependsOnUid?: string | null;
  baseServerSeq?: number;
  priority?: number;
  operationConsentCode?: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class SyncOutboxRepository {
  private static readonly BASE_BACKOFF_MS = 30_000;
  private static readonly MAX_BACKOFF_MS = 15 * 60_000;

  constructor(private readonly databaseService: DatabaseService) {}

  /**
   * Construit le statement SQL d'insertion dans `sync_outbox` afin qu'il puisse
   * être exécuté dans la MÊME transaction SQLite que la projection locale.
   */
  buildEnqueueStatement(input: EnqueueMutationInput): { mutation: OutboxMutation; statement: capSQLiteSet } {
    const now = new Date().toISOString();
    const mutation: OutboxMutation = {
      mutationId: input.mutationId ?? generateUuidV7(),
      commercialUsername: input.commercialUsername,
      aggregateType: input.aggregateType,
      aggregateUid: input.aggregateUid,
      operation: input.operation.toUpperCase(),
      payload: input.payload,
      dirtyFields: input.dirtyFields ?? [],
      dependsOnUid: input.dependsOnUid ?? null,
      baseServerSeq: input.baseServerSeq ?? 0,
      status: 'PENDING',
      priority: input.priority ?? resolveMutationPriority(input.aggregateType, input.operation),
      retryCount: 0,
      nextRetryAt: null,
      lastErrorCode: null,
      lastErrorMessage: null,
      existingEntityUid: null,
      operationConsentCode: input.operationConsentCode ?? null,
      createdAt: now,
      updatedAt: now
    };

    const statement: capSQLiteSet = {
      statement: `INSERT INTO sync_outbox (
        mutationId, commercialUsername, aggregateType, aggregateUid, operation,
        payloadJson, dirtyFieldsJson, dependsOnUid, baseServerSeq, status,
        priority, retryCount, nextRetryAt, lastErrorCode, lastErrorMessage,
        existingEntityUid, operationConsentCode, createdAt, updatedAt
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      values: [
        mutation.mutationId,
        mutation.commercialUsername,
        mutation.aggregateType,
        mutation.aggregateUid,
        mutation.operation,
        JSON.stringify(mutation.payload ?? {}),
        JSON.stringify(mutation.dirtyFields),
        mutation.dependsOnUid,
        mutation.baseServerSeq,
        mutation.status,
        mutation.priority,
        0,
        null,
        null,
        null,
        null,
        mutation.operationConsentCode,
        mutation.createdAt,
        mutation.updatedAt
      ]
    };

    return { mutation, statement };
  }

  async enqueue(input: EnqueueMutationInput): Promise<OutboxMutation> {
    // Coalesce UPDATE_INFO / UPDATE_LOCATION sur un même agrégat encore PENDING
    if (input.operation === 'UPDATE_INFO' || input.operation === 'UPDATE_LOCATION') {
      const existing = await this.findPendingByAggregate(
        input.commercialUsername,
        input.aggregateType,
        input.aggregateUid,
        input.operation
      );
      if (existing) {
        const mergedPayload = { ...existing.payload, ...input.payload };
        const mergedDirty = Array.from(new Set([...existing.dirtyFields, ...(input.dirtyFields ?? [])]));
        const now = new Date().toISOString();
        await this.databaseService.execute(
          `UPDATE sync_outbox
           SET payloadJson = ?, dirtyFieldsJson = ?, updatedAt = ?, status = 'PENDING', nextRetryAt = NULL
           WHERE mutationId = ?`,
          [JSON.stringify(mergedPayload), JSON.stringify(mergedDirty), now, existing.mutationId]
        );
        return { ...existing, payload: mergedPayload, dirtyFields: mergedDirty, status: 'PENDING', updatedAt: now };
      }
    }

    const { mutation, statement } = this.buildEnqueueStatement(input);
    await this.databaseService.executeSet([statement]);
    return mutation;
  }

  async findPendingByAggregate(
    commercialUsername: string,
    aggregateType: SyncEntityType,
    aggregateUid: string,
    operation: string
  ): Promise<OutboxMutation | null> {
    const res = await this.databaseService.query(
      `SELECT * FROM sync_outbox
       WHERE commercialUsername = ? AND aggregateType = ? AND aggregateUid = ? AND operation = ?
         AND status IN ('PENDING', 'FAILED_RETRYABLE')
       ORDER BY createdAt ASC LIMIT 1`,
      [commercialUsername, aggregateType, aggregateUid, operation.toUpperCase()]
    );
    const row = res?.values?.[0];
    return row ? this.mapOutboxRow(row) : null;
  }

  async findById(mutationId: string): Promise<OutboxMutation | null> {
    const res = await this.databaseService.query(
      `SELECT * FROM sync_outbox WHERE mutationId = ? LIMIT 1`,
      [mutationId]
    );
    const row = res?.values?.[0];
    return row ? this.mapOutboxRow(row) : null;
  }

  /**
   * Récupère un lot de mutations prêtes à être poussées, triées topologiquement
   * (`priority ASC, createdAt ASC`) en respectant strictement `dependsOnUid` :
   * aucune mutation enfant n'est incluse si son parent est en échec ou bloqué.
   */
  async fetchReadyBatch(
    commercialUsername: string,
    limit: number = 50,
    nowIso: string = new Date().toISOString()
  ): Promise<OutboxMutation[]> {
    const res = await this.databaseService.query(
      `SELECT * FROM sync_outbox
       WHERE commercialUsername IN (?, '*')
         AND status IN ('PENDING', 'FAILED_RETRYABLE')
         AND (nextRetryAt IS NULL OR nextRetryAt <= ?)
       ORDER BY priority ASC, createdAt ASC
       LIMIT ?`,
      [commercialUsername, nowIso, limit * 2]
    );

    const candidates = (res?.values ?? []).map((r: any) => this.mapOutboxRow(r));
    if (candidates.length === 0) {
      return [];
    }

    // Récupère les aggregateUid parents actuellement bloqués/échoués.
    // CLIENT:RENEW porte l'UID d'un client déjà connu du serveur : son refus
    // ne doit pas retenir la vente déjà saisie (CH-05 A / anomalie V112).
    const blockedRes = await this.databaseService.query(
      `SELECT DISTINCT aggregateUid FROM sync_outbox
       WHERE commercialUsername = ?
         AND status IN ('FAILED_PERMANENT', 'CONFLICT', 'BLOCKED_BY_PARENT')
         AND NOT (aggregateType = 'CLIENT' AND operation = 'RENEW')`,
      [commercialUsername]
    );
    const blockedParentUids = new Set<string>(
      (blockedRes?.values ?? []).map((r: any) => String(r.aggregateUid))
    );

    // Résout les dépendances intra-lot : un enfant peut partir dans le MÊME lot que son parent
    // car le serveur traite les mutations dans l'ordre du tableau et résout par sync_uid !
    const selected: OutboxMutation[] = [];
    for (const m of candidates) {
      if (selected.length >= limit) {
        break;
      }
      if (m.dependsOnUid && blockedParentUids.has(m.dependsOnUid)) {
        continue;
      }
      selected.push(m);
    }

    return selected;
  }

  async listAllForCommercial(
    commercialUsername: string,
    statuses?: OutboxStatus[]
  ): Promise<OutboxMutation[]> {
    if (statuses && statuses.length > 0) {
      const placeholders = statuses.map(() => '?').join(', ');
      const res = await this.databaseService.query(
        `SELECT * FROM sync_outbox
         WHERE commercialUsername = ? AND status IN (${placeholders})
         ORDER BY priority ASC, createdAt ASC`,
        [commercialUsername, ...statuses]
      );
      return (res?.values ?? []).map((r: any) => this.mapOutboxRow(r));
    }
    const res = await this.databaseService.query(
      `SELECT * FROM sync_outbox
       WHERE commercialUsername = ? AND status <> 'ACKED'
       ORDER BY priority ASC, createdAt ASC`,
      [commercialUsername]
    );
    return (res?.values ?? []).map((r: any) => this.mapOutboxRow(r));
  }

  async countPending(commercialUsername: string): Promise<number> {
    const res = await this.databaseService.query(
      `SELECT COUNT(*) AS total FROM sync_outbox
       WHERE commercialUsername = ? AND status IN ('PENDING', 'IN_FLIGHT', 'FAILED_RETRYABLE')`,
      [commercialUsername]
    );
    return Number(res?.values?.[0]?.total ?? 0);
  }

  async countErrors(commercialUsername: string): Promise<number> {
    const res = await this.databaseService.query(
      `SELECT COUNT(*) AS total FROM sync_outbox
       WHERE commercialUsername = ? AND status IN ('FAILED_PERMANENT', 'BLOCKED_BY_PARENT', 'CONFLICT')`,
      [commercialUsername]
    );
    return Number(res?.values?.[0]?.total ?? 0);
  }

  async hasPendingFinancialMutations(commercialUsername: string): Promise<boolean> {
    const res = await this.databaseService.query(
      `SELECT COUNT(*) AS total FROM sync_outbox
       WHERE commercialUsername = ?
         AND status IN ('PENDING', 'FAILED_RETRYABLE')
         AND aggregateType IN ('DISTRIBUTION', 'RECOVERY', 'ORDER', 'TONTINE_MEMBER', 'TONTINE_COLLECTION', 'TONTINE_COLLECTION_CANCEL_REQUEST', 'TONTINE_DELIVERY')`,
      [commercialUsername]
    );
    return Number(res?.values?.[0]?.total ?? 0) > 0;
  }

  async markAcked(mutationId: string): Promise<void> {
    const now = new Date().toISOString();
    await this.databaseService.execute(
      `UPDATE sync_outbox
       SET status = 'ACKED', lastErrorCode = NULL, lastErrorMessage = NULL, nextRetryAt = NULL, updatedAt = ?
       WHERE mutationId = ?`,
      [now, mutationId]
    );
  }

  async markRetryableFailure(mutationId: string, errorMessage: string, retryCount: number): Promise<void> {
    const nextRetries = retryCount + 1;
    const rawDelay = Math.min(
      SyncOutboxRepository.BASE_BACKOFF_MS * Math.pow(2, Math.min(nextRetries - 1, 6)),
      SyncOutboxRepository.MAX_BACKOFF_MS
    );
    const jitter = Math.floor(Math.random() * 5_000);
    const nextRetryAt = new Date(Date.now() + rawDelay + jitter).toISOString();
    const now = new Date().toISOString();

    await this.databaseService.execute(
      `UPDATE sync_outbox
       SET status = 'FAILED_RETRYABLE', retryCount = ?, nextRetryAt = ?, lastErrorCode = 'NETWORK_ERROR',
           lastErrorMessage = ?, updatedAt = ?
       WHERE mutationId = ?`,
      [nextRetries, nextRetryAt, errorMessage.slice(0, 500), now, mutationId]
    );
  }

  /**
   * Marque une mutation en refus métier définitif et bloque automatiquement
   * tous ses enfants en cascade (`BLOCKED_BY_PARENT`) dans `sync_outbox`.
   */
  async markPermanentFailure(
    mutationId: string,
    aggregateUid: string,
    commercialUsername: string,
    errorCode: string,
    errorMessage: string,
    existingEntityUid?: string | null
  ): Promise<void> {
    const now = new Date().toISOString();
    const failed = await this.findById(mutationId);
    const renewRefusalKeepsClientKnown = failed?.aggregateType === 'CLIENT' && failed.operation === 'RENEW';
    const statements: capSQLiteSet[] = [
      {
        statement: `UPDATE sync_outbox
                    SET status = 'FAILED_PERMANENT', lastErrorCode = ?, lastErrorMessage = ?,
                        existingEntityUid = ?, nextRetryAt = NULL, updatedAt = ?
                    WHERE mutationId = ?`,
        values: [errorCode, errorMessage.slice(0, 500), existingEntityUid ?? null, now, mutationId]
      }
    ];
    if (!renewRefusalKeepsClientKnown) {
      statements.push({
        statement: `UPDATE sync_outbox
                    SET status = 'BLOCKED_BY_PARENT', lastErrorCode = 'PARENT_FAILED',
                        lastErrorMessage = ?, updatedAt = ?
                    WHERE commercialUsername = ? AND dependsOnUid = ?
                      AND status IN ('PENDING', 'FAILED_RETRYABLE')`,
        values: [`Bloqué par le parent (${errorMessage.slice(0, 180)})`, now, commercialUsername, aggregateUid]
      });
    }
    await this.databaseService.executeSet(statements);
  }

  /**
   * Réinitialise une mutation refusée (et débloque ses enfants) après correction utilisateur.
   */
  async retryMutationAndChildren(mutationId: string, commercialUsername: string): Promise<void> {
    const mutation = await this.findById(mutationId);
    if (!mutation) {
      return;
    }
    const now = new Date().toISOString();
    await this.databaseService.executeSet([
      {
        statement: `UPDATE sync_outbox
                    SET status = 'PENDING', nextRetryAt = NULL, lastErrorCode = NULL,
                        lastErrorMessage = NULL, updatedAt = ?
                    WHERE mutationId = ?`,
        values: [now, mutationId]
      },
      {
        statement: `UPDATE sync_outbox
                    SET status = 'PENDING', nextRetryAt = NULL, lastErrorCode = NULL,
                        lastErrorMessage = NULL, updatedAt = ?
                    WHERE commercialUsername = ? AND dependsOnUid = ? AND status = 'BLOCKED_BY_PARENT'`,
        values: [now, commercialUsername, mutation.aggregateUid]
      }
    ]);
  }

  /**
   * Rattache les opérations enfants bloquées d'un client local en doublon vers
   * l'entité canonique existante côté serveur (`existingEntityUid`), en une seule transaction SQLite.
   */
  async reattachChildrenToExistingClient(
    rejectedClientUid: string,
    existingClientUid: string,
    commercialUsername: string
  ): Promise<number> {
    const now = new Date().toISOString();
    const childrenRes = await this.databaseService.query(
      `SELECT * FROM sync_outbox
       WHERE commercialUsername = ? AND dependsOnUid = ? AND status <> 'ACKED'`,
      [commercialUsername, rejectedClientUid]
    );
    const children = (childrenRes?.values ?? []).map((r: any) => this.mapOutboxRow(r));
    const statements: capSQLiteSet[] = [];

    for (const child of children) {
      const updatedPayload = { ...child.payload };
      if (updatedPayload['clientUid'] === rejectedClientUid) {
        updatedPayload['clientUid'] = existingClientUid;
      }
      statements.push({
        statement: `UPDATE sync_outbox
                    SET dependsOnUid = NULL, payloadJson = ?, status = 'PENDING',
                        lastErrorCode = NULL, lastErrorMessage = NULL, updatedAt = ?
                    WHERE mutationId = ?`,
        values: [JSON.stringify(updatedPayload), now, child.mutationId]
      });
    }

    // Met à jour les projections locales enfants vers existingClientUid puis retire le brouillon client
    statements.push(
      { statement: `UPDATE accounts SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `UPDATE distributions SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `UPDATE recoveries SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `UPDATE orders SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `UPDATE tontine_members SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `UPDATE client_reliquats SET clientId = ? WHERE clientId = ?`, values: [existingClientUid, rejectedClientUid] },
      { statement: `DELETE FROM sync_outbox WHERE commercialUsername = ? AND aggregateUid = ? AND operation = 'CREATE'`, values: [commercialUsername, rejectedClientUid] },
      { statement: `DELETE FROM clients WHERE id = ? AND syncState <> 'SYNCED'`, values: [rejectedClientUid] }
    );

    await this.databaseService.executeSet(statements);
    return children.length;
  }

  async deleteMutation(mutationId: string): Promise<void> {
    await this.databaseService.execute(`DELETE FROM sync_outbox WHERE mutationId = ?`, [mutationId]);
  }

  /** Saisie supprimée avant d'être reçue : son envoi est retiré de la file. */
  async deleteUnsentCreate(aggregateUid: string): Promise<void> {
    await this.databaseService.execute(
      `DELETE FROM sync_outbox WHERE aggregateUid = ? AND operation = 'CREATE' AND status <> 'ACKED'`,
      [aggregateUid]
    );
  }

  async pruneOldAcked(olderThanDays: number = 7): Promise<void> {
    const cutoff = new Date(Date.now() - olderThanDays * 86_400_000).toISOString();
    await this.databaseService.execute(
      `DELETE FROM sync_outbox WHERE status = 'ACKED' AND updatedAt < ?`,
      [cutoff]
    );
  }

  // --------------------------------------------------------------------------
  // Curseurs (`sync_cursors`)
  // --------------------------------------------------------------------------

  async getCursorState(commercialUsername: string, scope: string = 'MAIN'): Promise<SyncCursorState> {
    const res = await this.databaseService.query(
      `SELECT * FROM sync_cursors WHERE commercialUsername = ? AND scope = ? LIMIT 1`,
      [commercialUsername, scope]
    );
    const row = res?.values?.[0];
    if (!row) {
      return {
        commercialUsername,
        scope,
        cursor: 0,
        bootstrapState: 'NONE',
        bootstrapEntity: null,
        bootstrapAfterId: 0,
        snapshotCursor: 0,
        lastSyncedAt: null
      };
    }
    return {
      commercialUsername: row.commercialUsername,
      scope: row.scope,
      cursor: Number(row.cursor ?? 0),
      bootstrapState: (row.bootstrapState as SyncCursorState['bootstrapState']) ?? 'NONE',
      bootstrapEntity: (row.bootstrapEntity as SyncEntityType) ?? null,
      bootstrapAfterId: Number(row.bootstrapAfterId ?? 0),
      snapshotCursor: Number(row.snapshotCursor ?? 0),
      lastSyncedAt: row.lastSyncedAt ?? null
    };
  }

  buildSaveCursorStatement(state: SyncCursorState): capSQLiteSet {
    return {
      statement: `INSERT INTO sync_cursors (
        commercialUsername, scope, cursor, bootstrapState, bootstrapEntity,
        bootstrapAfterId, snapshotCursor, lastSyncedAt
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(commercialUsername, scope) DO UPDATE SET
        cursor = excluded.cursor,
        bootstrapState = excluded.bootstrapState,
        bootstrapEntity = excluded.bootstrapEntity,
        bootstrapAfterId = excluded.bootstrapAfterId,
        snapshotCursor = excluded.snapshotCursor,
        lastSyncedAt = excluded.lastSyncedAt`,
      values: [
        state.commercialUsername,
        state.scope,
        state.cursor,
        state.bootstrapState,
        state.bootstrapEntity,
        state.bootstrapAfterId,
        state.snapshotCursor,
        state.lastSyncedAt
      ]
    };
  }

  async saveCursorState(state: SyncCursorState): Promise<void> {
    await this.databaseService.executeSet([this.buildSaveCursorStatement(state)]);
  }

  // --------------------------------------------------------------------------
  // Conflits & Notices de merge (`sync_conflicts`)
  // --------------------------------------------------------------------------

  async recordConflict(conflict: Omit<SyncConflictRecord, 'conflictId' | 'createdAt'>): Promise<SyncConflictRecord> {
    const full: SyncConflictRecord = {
      ...conflict,
      conflictId: generateUuidV7(),
      createdAt: new Date().toISOString()
    };
    await this.databaseService.execute(
      `INSERT INTO sync_conflicts (
        conflictId, commercialUsername, entityType, entityUid,
        localSnapshotJson, serverSnapshotJson, overriddenFieldsJson, resolution, createdAt
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        full.conflictId,
        full.commercialUsername,
        full.entityType,
        full.entityUid,
        full.localSnapshot ? JSON.stringify(full.localSnapshot) : null,
        full.serverSnapshot ? JSON.stringify(full.serverSnapshot) : null,
        JSON.stringify(full.overriddenFields ?? []),
        full.resolution,
        full.createdAt
      ]
    );
    return full;
  }

  async listConflicts(commercialUsername: string): Promise<SyncConflictRecord[]> {
    const res = await this.databaseService.query(
      `SELECT * FROM sync_conflicts
       WHERE commercialUsername = ? AND resolution <> 'RESOLVED'
       ORDER BY createdAt DESC LIMIT 100`,
      [commercialUsername]
    );
    return (res?.values ?? []).map((r: any) => ({
      conflictId: r.conflictId,
      commercialUsername: r.commercialUsername,
      entityType: r.entityType as SyncEntityType,
      entityUid: r.entityUid,
      localSnapshot: safeParseJson(r.localSnapshotJson, null),
      serverSnapshot: safeParseJson(r.serverSnapshotJson, null),
      overriddenFields: safeParseJson(r.overriddenFieldsJson, []),
      resolution: r.resolution,
      createdAt: r.createdAt
    }));
  }

  async markConflictResolved(conflictId: string): Promise<void> {
    await this.databaseService.execute(
      `UPDATE sync_conflicts SET resolution = 'RESOLVED' WHERE conflictId = ?`,
      [conflictId]
    );
  }

  // --------------------------------------------------------------------------
  // Médias découplés (`media_outbox`)
  // --------------------------------------------------------------------------

  async enqueueMedia(input: Omit<MediaOutboxItem, 'mediaId' | 'status' | 'retryCount' | 'lastError' | 'createdAt'>): Promise<MediaOutboxItem> {
    const item: MediaOutboxItem = {
      ...input,
      mediaId: generateUuidV7(),
      status: 'PENDING',
      retryCount: 0,
      lastError: null,
      createdAt: new Date().toISOString()
    };
    await this.databaseService.execute(
      `INSERT INTO media_outbox (
        mediaId, commercialUsername, entityType, entityUid, fieldName,
        localFilePath, cardType, cardNumber, status, retryCount, lastError, createdAt
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, NULL, ?)`,
      [
        item.mediaId,
        item.commercialUsername,
        item.entityType,
        item.entityUid,
        item.fieldName,
        item.localFilePath,
        item.cardType ?? null,
        item.cardNumber ?? null,
        item.createdAt
      ]
    );
    return item;
  }

  async fetchPendingMedia(commercialUsername: string, limit: number = 10): Promise<MediaOutboxItem[]> {
    const res = await this.databaseService.query(
      `SELECT * FROM media_outbox
       WHERE commercialUsername = ? AND status = 'PENDING'
       ORDER BY createdAt ASC LIMIT ?`,
      [commercialUsername, limit]
    );
    return (res?.values ?? []).map((r: any) => ({
      mediaId: r.mediaId,
      commercialUsername: r.commercialUsername,
      entityType: r.entityType,
      entityUid: r.entityUid,
      fieldName: r.fieldName,
      localFilePath: r.localFilePath,
      cardType: r.cardType ?? null,
      cardNumber: r.cardNumber ?? null,
      status: r.status,
      retryCount: Number(r.retryCount ?? 0),
      lastError: r.lastError ?? null,
      createdAt: r.createdAt
    }));
  }

  async markMediaAcked(mediaId: string): Promise<void> {
    await this.databaseService.execute(
      `UPDATE media_outbox SET status = 'ACKED', lastError = NULL WHERE mediaId = ?`,
      [mediaId]
    );
  }

  async markMediaFailed(mediaId: string, errorMessage: string): Promise<void> {
    await this.databaseService.execute(
      `UPDATE media_outbox SET retryCount = retryCount + 1, lastError = ? WHERE mediaId = ?`,
      [errorMessage.slice(0, 500), mediaId]
    );
  }

  private mapOutboxRow(row: any): OutboxMutation {
    return {
      mutationId: String(row.mutationId),
      commercialUsername: String(row.commercialUsername),
      aggregateType: row.aggregateType as SyncEntityType,
      aggregateUid: String(row.aggregateUid),
      operation: String(row.operation),
      payload: safeParseJson(row.payloadJson, {}),
      dirtyFields: safeParseJson(row.dirtyFieldsJson, []),
      dependsOnUid: row.dependsOnUid ?? null,
      baseServerSeq: Number(row.baseServerSeq ?? 0),
      status: row.status as OutboxStatus,
      priority: Number(row.priority ?? 50),
      retryCount: Number(row.retryCount ?? 0),
      nextRetryAt: row.nextRetryAt ?? null,
      lastErrorCode: row.lastErrorCode ?? null,
      lastErrorMessage: row.lastErrorMessage ?? null,
      existingEntityUid: row.existingEntityUid ?? null,
      operationConsentCode: row.operationConsentCode ?? null,
      createdAt: String(row.createdAt),
      updatedAt: String(row.updatedAt)
    };
  }
}

function safeParseJson<T>(raw: string | null | undefined, fallback: T): T {
  if (!raw) {
    return fallback;
  }
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}
