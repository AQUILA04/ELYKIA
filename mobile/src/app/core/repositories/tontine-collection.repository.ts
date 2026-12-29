import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { DatabaseService } from '../services/database.service';
import { TontineCollection } from '../../models/tontine.model';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { mapCollectionRow, toContributionMonth, toSqliteBool } from '../services/tontine-allocation.mapper';
import { buildGuardedUpsert } from '../sync-v2/guarded-upsert.util';

@Injectable({
    providedIn: 'root'
})
export class TontineCollectionRepository extends BaseRepository<TontineCollection, string> {
    protected tableName = 'tontine_collections';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    override async findUnsynced(commercialUsername: string, limit: number, offset: number): Promise<TontineCollection[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const sql = `SELECT * FROM tontine_collections WHERE isSync = 0 AND isLocal = 1 AND commercialUsername = ? LIMIT ? OFFSET ?`;
        const result = await this.databaseService.query(sql, [commercialUsername, limit, offset]);
        return (result.values || []).map((row: any) => mapCollectionRow(row));
    }

    async markAsSynced(localId: string, serverId: string): Promise<void> {
        if (!this.databaseService['db'] || localId === serverId) return;
        await this.databaseService.execute(
            `UPDATE tontine_collections SET isSync = 1, isLocal = 0, id = ?, syncDate = datetime('now', 'localtime') WHERE id = ?`,
            [serverId, localId]
        );
    }

    /**
     * Deletes pending Local UUID rows that already have a synced server-id twin
     * (via id_mappings). Used to heal devices after the hybrid sync bug that
     * inserted a server row without rewriting the local UUID row.
     * @returns number of orphan rows deleted
     */
    async purgeSyncedOrphans(): Promise<number> {
        if (!this.databaseService['db']) return 0;

        const result = await this.databaseService.query(
            `SELECT tc.id AS localId
             FROM tontine_collections tc
             WHERE tc.isLocal = 1 AND tc.isSync = 0
               AND tc.serverId IS NOT NULL
               AND EXISTS (
                 SELECT 1 FROM tontine_collections c2
                 WHERE c2.id = CAST(tc.serverId AS TEXT) OR CAST(c2.serverId AS TEXT) = CAST(tc.serverId AS TEXT)
               )`
        );

        const orphanIds: string[] = (result.values || []).map((row: any) => String(row.localId));
        if (orphanIds.length === 0) {
            return 0;
        }

        for (const localId of orphanIds) {
            await this.databaseService.execute(
                `DELETE FROM tontine_collections WHERE id = ? AND isLocal = 1 AND isSync = 0`,
                [localId]
            );
        }

        console.log(`[TontineCollectionRepository] Purged ${orphanIds.length} synced orphan collection(s).`);
        return orphanIds.length;
    }

    /**
     * Override save to update member total contribution for manual collection recording
     */
    override async save(entity: TontineCollection): Promise<void> {
        return this.saveAll([entity], true);
    }

    async saveAll(entities: TontineCollection[], updateMemberTotal: boolean = false): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        if (!entities.length) return;

        const now = new Date().toISOString();
        const set: capSQLiteSet[] = entities.map(c => {
            const col = c as any;
            const isSynced = toSqliteBool(col.isSync) === 1;
            const syncState = isSynced ? 'SYNCED' : 'DIRTY_CREATE';
            const serverSeq = Number(col.serverSeq ?? 0);
            return buildGuardedUpsert({
                table: 'tontine_collections',
                columns: [
                    'id', 'tontineMemberId', 'amount', 'collectionDate', 'commercialUsername',
                    'isLocal', 'isSync', 'syncDate', 'isDeliveryCollection', 'notes',
                    'operationConsentCode', 'confirmedAmount', 'societyShareAmount',
                    'contributionMonth', 'advanceToNextMonth',                     'cotisationDate', 'receivedOn', 'deliveryClientReference',
                    'cancelRequestPending', 'serverSeq', 'syncState'
                ],
                values: [
                    col.id, col.tontineMemberId, col.amount, col.collectionDate, col.commercialUsername,
                    toSqliteBool(col.isLocal), isSynced ? 1 : 0, col.syncDate || now,
                    toSqliteBool(col.isDeliveryCollection), col.notes || null,
                    col.operationConsentCode || null, col.confirmedAmount ?? null,
                    col.societyShareAmount ?? 0,
                    col.contributionMonth || toContributionMonth(null, col.collectionDate) || null,
                    toSqliteBool(col.advanceToNextMonth),
                    col.cotisationDate ?? null, col.receivedOn ?? null, col.deliveryClientReference ?? null,
                    toSqliteBool(col.cancelRequestPending),
                    serverSeq, syncState
                ],
                forceAcceptServerAck: !isSynced
            });
        });

        await this.databaseService.executeSet(set);

        // Update totalContribution only if explicitly requested (for manual collection recording)
        if (updateMemberTotal) {
            // Group amounts by memberId to handle multiple collections for the same member in one batch
            const memberAmounts = new Map<string, number>();

            entities.forEach(c => {
                const current = memberAmounts.get(c.tontineMemberId) || 0;
                memberAmounts.set(c.tontineMemberId, current + (c.amount || 0));
            });

            for (const [memberId, amountToAdd] of memberAmounts.entries()) {
                await this.incrementMemberTotalContribution(memberId, amountToAdd);
            }
        }
    }

    /**
     * Increment the totalContribution for a member.
     * Safer than recalculating from scratch if local history is incomplete.
     * @param memberId ID of the tontine member
     * @param amount Amount to add
     */
    async incrementMemberTotalContribution(memberId: string, amount: number): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const updateQuery = `
            UPDATE tontine_members
            SET totalContribution = COALESCE(totalContribution, 0) + ?
            WHERE id = ?
        `;

        await this.databaseService.execute(updateQuery, [amount, memberId]);
    }

    async decrementMemberTotalContribution(memberId: string, amount: number): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const updateQuery = `
            UPDATE tontine_members
            SET totalContribution = MAX(0, COALESCE(totalContribution, 0) - ?)
            WHERE id = ?
        `;

        await this.databaseService.execute(updateQuery, [amount, memberId]);
    }

    /**
     * Supprime une collecte locale non synchronisée et décrémente totalContribution.
     */
    async deleteLocalUnsyncedCollection(collectionId: string): Promise<void> {
        const collection = await this.findById(collectionId);
        if (!collection) {
            throw new Error('Cotisation introuvable.');
        }

        const isSynced = collection.isSync === true || (collection as any).isSync === 1;
        const isLocal = collection.isLocal === true || (collection as any).isLocal === 1;
        if (isSynced || !isLocal) {
            throw new Error('Seules les cotisations locales non synchronisées peuvent être supprimées.');
        }

        await this.decrementMemberTotalContribution(collection.tontineMemberId, collection.amount || 0);
        await this.delete(collectionId);
    }

    /**
     * Update the totalContribution for a member by summing all their collections
     * @deprecated Use incrementMemberTotalContribution instead to avoid issues with partial local history
     * @param memberId ID of the tontine member
     */
    async updateMemberTotalContribution(memberId: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const updateQuery = `
            UPDATE tontine_members
            SET totalContribution = (
                SELECT COALESCE(SUM(amount), 0)
                FROM tontine_collections
                WHERE tontineMemberId = ?
            )
            WHERE id = ?
        `;

        await this.databaseService.execute(updateQuery, [memberId, memberId]);
    }

    async getUnsyncedLocalIds(): Promise<Set<string>> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const result = await this.databaseService.query(
            'SELECT id FROM tontine_collections WHERE isLocal = 1 AND isSync = 0'
        );
        return new Set((result.values || []).map((row: any) => String(row.id)));
    }

    /**
     * Update the totalContribution for ALL members by summing their collections.
     * Useful after bulk sync operations to ensure consistency.
     */
    async updateAllMembersTotalContribution(): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const updateQuery = `
            UPDATE tontine_members
            SET totalContribution = (
                SELECT COALESCE(SUM(amount), 0)
                FROM tontine_collections
                WHERE tontine_collections.tontineMemberId = tontine_members.id
            )
        `;

        await this.databaseService.execute(updateQuery);
    }

    // ==================== SPECIFIC QUERY METHODS ====================

    /**
     * Get collections for a specific tontine member
     * @param memberId ID of the tontine member
     * @returns Array of collections for the member
     */
    async getByMemberId(memberId: string): Promise<TontineCollection[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const result = await this.databaseService.query(
            'SELECT * FROM tontine_collections WHERE tontineMemberId = ? ORDER BY collectionDate DESC',
            [memberId]
        );
        return (result.values || []).map((row: any) => mapCollectionRow(row));
    }

    /**
     * Get collections for a specific commercial
     * @param commercialUsername Username of the commercial
     * @returns Array of collections for the commercial or their members
     */
    async getByCommercial(commercialUsername: string): Promise<TontineCollection[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        // Utilise JOIN pour supporter les données existantes (sans commercialUsername) et nouvelles
        const query = `
          SELECT tc.*
          FROM tontine_collections tc
          INNER JOIN tontine_members tm ON tc.tontineMemberId = tm.id
          WHERE tm.commercialUsername = ? OR tc.commercialUsername = ?
        `;

        const result = await this.databaseService.query(query, [commercialUsername, commercialUsername]);
        return result.values || [];
    }

    /**
     * Get tontine collections created on a specific date for a commercial
     * @param commercialUsername Commercial username
     * @param date Date string (YYYY-MM-DD)
     * @returns Array of tontine collections with member names
     */
    async findByCommercialAndDate(commercialUsername: string, date: string): Promise<any[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const sql = `
            SELECT tc.*, c.fullName as clientName
            FROM tontine_collections tc
            LEFT JOIN tontine_members tm ON tc.tontineMemberId = tm.id
            LEFT JOIN clients c ON tm.clientId = c.id
            WHERE tc.commercialUsername = ? AND tc.collectionDate LIKE ?
        `;
        const result = await this.databaseService.query(sql, [commercialUsername, `${date}%`]);
        return (result.values || []).map((row: any) => ({
            ...mapCollectionRow(row),
            clientName: row.clientName
        }));
    }
}
