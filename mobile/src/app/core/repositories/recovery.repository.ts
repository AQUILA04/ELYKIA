import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { Recovery } from '../../models/recovery.model';
import { DatabaseService } from '../services/database.service';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { buildGuardedUpsert } from '../sync-v2/guarded-upsert.util';

@Injectable({
    providedIn: 'root'
})
export class RecoveryRepository extends BaseRepository<Recovery, string> {
    protected tableName = 'recoveries';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    async saveAll(entities: Recovery[]): Promise<void> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }

        const sqlSet: capSQLiteSet[] = [];
        const now = new Date().toISOString();

        for (const recovery of entities) {
            if (!recovery || recovery.id === undefined) {
                continue;
            }
            const recoveryIdStr = String(recovery.id);
            const isSynced = !!recovery.isSync;
            const syncState = isSynced ? 'SYNCED' : 'DIRTY_CREATE';
            const serverSeq = Number((recovery as any).serverSeq ?? 0);

            sqlSet.push(buildGuardedUpsert({
                table: 'recoveries',
                columns: [
                    'id', 'amount', 'paymentDate', 'paymentMethod', 'notes', 'distributionId', 'clientId',
                    'commercialId', 'isLocal', 'isSync', 'syncDate', 'isDefaultStake', 'createdAt',
                    'reliquatGeneratedAmount', 'reliquatUsedAmount', 'operationConsentCode', 'confirmedAmount',
                    'serverSeq', 'syncState', 'reference'
                ],
                insertOnlyColumns: ['createdAt'],
                values: [
                    recoveryIdStr,
                    recovery.amount ?? 0,
                    recovery.paymentDate ?? null,
                    recovery.paymentMethod ?? null,
                    recovery.notes ?? null,
                    recovery.distribution?.id ?? recovery.distributionId ?? null,
                    recovery.client?.id ?? recovery.clientId ?? null,
                    recovery.commercialId ?? null,
                    recovery.isLocal ? 1 : 0,
                    isSynced ? 1 : 0,
                    now,
                    recovery.isDefaultStake ? 1 : 0,
                    recovery.createdAt ?? now,
                    recovery.reliquatGeneratedAmount ?? 0,
                    recovery.reliquatUsedAmount ?? 0,
                    recovery.operationConsentCode ?? null,
                    recovery.confirmedAmount ?? null,
                    serverSeq,
                    syncState,
                    recovery.reference ?? null
                ],
                forceAcceptServerAck: !isSynced
            }));
        }

        try {
            if (sqlSet.length > 0) {
                await this.databaseService.executeSet(sqlSet);
            }
        } catch (error) {
            console.error('Failed to save recoveries in repository.', error);
            throw error;
        }
    }

    /**
     * Get unsynced recoveries with pagination
     * @param commercialUsername Commercial username
     * @param limit Max number of items
     * @param offset Offset
     */
    override async findUnsynced(commercialUsername: string, limit: number, offset: number): Promise<Recovery[]> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        const sql = `SELECT * FROM recoveries WHERE isSync = 0 AND isLocal = 1 AND commercialId = ? ORDER BY createdAt ASC LIMIT ? OFFSET ?`;
        const result = await this.databaseService.query(sql, [commercialUsername, limit, offset]);
        return (result.values || []).map((row: any) => this.mapRowToRecovery(row));
    }

    async markAsSynced(localId: string): Promise<void> {
        if (!this.databaseService['db']) return;
        await this.databaseService.execute(
            `UPDATE recoveries SET isSync = 1, isLocal = 0, syncDate = datetime('now') WHERE id = ?`,
            [localId]
        );
    }

    /**
     * Supprime tous les recouvrements déjà synchronisés (isSync = 1) pour un commercial.
     * Appelé avant de réinsérer les données du serveur lors de l'initialisation,
     * pour éviter les doublons causés par le décalage d'ID entre mobile et backend.
     * Les recouvrements non synchronisés (isSync = 0) sont préservés.
     */
    async deleteSynced(commercialId: string): Promise<void> {
        if (!this.databaseService['db']) return;
        await this.databaseService.execute(
            `DELETE FROM recoveries WHERE isSync = 1 AND commercialId = ?`,
            [commercialId]
        );
        console.log(`[RecoveryRepository] Synced recoveries deleted for ${commercialId} before re-initialization.`);
    }

    private mapRowToRecovery(row: any): Recovery {
        return {
            ...row,
            isLocal: row.isLocal === 1,
            isSync: row.isSync === 1,
            isDefaultStake: row.isDefaultStake === 1,
            reliquatGeneratedAmount: row.reliquatGeneratedAmount || 0,
            reliquatUsedAmount: row.reliquatUsedAmount || 0
        } as Recovery;
    }

    // ==================== SPECIFIC QUERY METHODS ====================

    /**
     * Get all recoveries that have not been synchronized with the server
     * @returns Array of unsynced recoveries
     */
    async getUnsynced(): Promise<Recovery[]> {
        if (!this.databaseService['db']) {
            console.error('Database not initialized.');
            return [];
        }
        const sql = `SELECT * FROM recoveries WHERE isSync = 0 AND isLocal = 1`;
        const ret = await this.databaseService.query(sql);
        return ret.values || [];
    }

    /**
     * Get recoveries created on a specific date for a commercial
     * @param commercialUsername Commercial username
     * @param date Date string (YYYY-MM-DD)
     * @returns Array of recoveries with client names
     */
    async findByCommercialAndDate(commercialUsername: string, date: string): Promise<any[]> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        const sql = `
            SELECT r.*, c.fullName as clientName
            FROM recoveries r
            LEFT JOIN clients c ON r.clientId = c.id
            WHERE r.commercialId = ? AND r.createdAt LIKE ?
        `;
        const result = await this.databaseService.query(sql, [commercialUsername, `${date}%`]);
        return (result.values || []).map((row: any) => ({
            ...this.mapRowToRecovery(row),
            clientName: row.clientName
        }));
    }

    /**
     * Delete recoveries by distribution IDs
     * @param distributionIds List of distribution IDs
     */
    async deleteByDistributionIds(distributionIds: string[]): Promise<void> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        if (distributionIds.length === 0) return;

        const placeholders = distributionIds.map(() => '?').join(',');
        const sql = `DELETE FROM recoveries WHERE distributionId IN (${placeholders})`;
        await this.databaseService.execute(sql, distributionIds);
    }

    /**
     * Count recoveries for a specific client on a specific date
     * @param clientId Client ID
     * @param date Date string (YYYY-MM-DD)
     * @returns Number of recoveries
     */
    async countByClientAndDate(clientId: string, date: string): Promise<number> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        // We use paymentDate for the check as it represents the date of the recovery
        const sql = `SELECT COUNT(*) as total FROM recoveries WHERE clientId = ? AND paymentDate LIKE ?`;
        const result = await this.databaseService.query(sql, [clientId, `${date}%`]);
        return result.values?.[0]?.total || 0;
    }

    /**
     * Get unsynced recoveries that belong to closed (SETTLED) distributions
     * These should be synced before creating new distributions to ensure the server closes the old one.
     */
    async findUnsyncedForClosedDistributions(commercialUsername: string): Promise<Recovery[]> {
        if (!this.databaseService['db']) {
            throw new Error('Database not initialized.');
        }
        const sql = `
            SELECT r.*
            FROM recoveries r
            INNER JOIN distributions d ON r.distributionId = d.id
            WHERE r.isSync = 0
              AND r.isLocal = 1
              AND r.commercialId = ?
              AND d.status = 'SETTLED'
            ORDER BY r.createdAt ASC
        `;
        const result = await this.databaseService.query(sql, [commercialUsername]);
        return (result.values || []).map((row: any) => this.mapRowToRecovery(row));
    }

}
