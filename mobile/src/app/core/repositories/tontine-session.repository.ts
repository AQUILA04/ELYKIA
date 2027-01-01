import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { DatabaseService } from '../services/database.service';

// Assuming TontineSession model exists or using any for now as in DatabaseService it uses 'any' in signature but likely has a model.
// I'll use 'any' for TontineSession as I didn't see a specific model import in the initial file view, but I saw tontine.model.ts in the list.
// Let's check tontine.model.ts content if needed, but 'any' is safe for now to match DatabaseService signature.
// Actually, I should try to import the model if possible.
// list_dir showed tontine.model.ts.
// I'll import it.

import { TontineSession } from '../../models/tontine.model';
import { buildGuardedUpsert } from '../sync-v2/guarded-upsert.util';

@Injectable({
    providedIn: 'root'
})
export class TontineSessionRepository extends BaseRepository<TontineSession, string> {
    protected tableName = 'tontine_sessions';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    async saveAll(entities: TontineSession[]): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        if (!entities || entities.length === 0) return;

        const now = new Date().toISOString();
        const sqlSet = entities.map((session) => {
            const s = session as any;
            return buildGuardedUpsert({
                table: 'tontine_sessions',
                pkColumn: 'id',
                columns: [
                    'id', 'year', 'name', 'code', 'kind', 'startDate', 'endDate', 'status',
                    'memberCount', 'totalCollected', 'societyShareAdjustmentMode',
                    'membershipFeeStaff', 'membershipFeeCustomerSpace',
                    'isSync', 'syncDate', 'serverSeq', 'syncState', 'deletedAt'
                ],
                values: [
                    String(s.id),
                    s.year,
                    s.name ?? null,
                    s.code ?? null,
                    s.kind ?? null,
                    s.startDate,
                    s.endDate,
                    s.status,
                    s.memberCount ?? 0,
                    s.totalCollected ?? 0,
                    s.societyShareAdjustmentMode || 'DISABLED',
                    s.membershipFeeStaff ?? 0,
                    s.membershipFeeCustomerSpace ?? 0,
                    1,
                    now,
                    s.serverSeq ?? 0,
                    'SYNCED',
                    null
                ]
            });
        });

        await this.databaseService.executeSet(sqlSet);
    }

    // ==================== SPECIFIC QUERY METHODS ====================

    /**
     * Session affichée sur le téléphone : l'annuelle de la dernière année, comme le serveur.
     * Les identifiants étant aléatoires, ils ne disent pas laquelle est la plus récente.
     * @returns The annual session of the latest year, else any session, or null
     */
    async getLatestSession(): Promise<TontineSession | null> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const result = await this.databaseService.query(
            "SELECT * FROM tontine_sessions ORDER BY year DESC, COALESCE(kind, 'ANNUAL') = 'ANNUAL' DESC, id DESC LIMIT 1");
        return result.values?.[0] || null;
    }

}
