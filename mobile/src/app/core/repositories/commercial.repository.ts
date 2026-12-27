import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { Commercial } from '../../models/commercial.model';
import { DatabaseService } from '../services/database.service';

@Injectable({
    providedIn: 'root'
})
export class CommercialRepository extends BaseRepository<Commercial, string> {
    protected tableName = 'commercials';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    async saveAll(entities: Commercial[]): Promise<void> {
        if (!entities || entities.length === 0) {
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

        for (const commercial of entities) {
            await this.databaseService.execute(sql, [
                commercial.id,
                commercial.username,
                commercial.fullName,
                commercial.email,
                commercial.phone,
                commercial.profilePhoto,
                now
            ]);
        }
    }
}
