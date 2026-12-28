import { DatabaseService } from '../services/database.service';
import { Repository, Page } from './repository.interface';
import { DateFilter } from '../models/date-filter.model';
import { generateUuidV7 } from '../sync-v2/uid.util';

export abstract class BaseRepository<T, ID> implements Repository<T, ID> {
    protected abstract tableName: string;

    constructor(protected databaseService: DatabaseService) { }

    async save(entity: T): Promise<void> {
        return this.saveAll([entity]);
    }

    abstract saveAll(entities: T[]): Promise<void>;

    async findById(id: ID): Promise<T | null> {
        const sql = `SELECT * FROM ${this.tableName} WHERE id = ?`;
        const result = await this.databaseService.query(sql, [id]);
        if (result?.values && result.values.length > 0) {
            return result.values[0] as T;
        }
        return null;
    }

    async findAll(): Promise<T[]> {
        const sql = `SELECT * FROM ${this.tableName}`;
        const result = await this.databaseService.query(sql);
        return (result.values || []) as T[];
    }

    async findAllPaginated(page: number, size: number): Promise<Page<T>> {
        const offset = page * size;
        const countSql = `SELECT COUNT(*) as total FROM ${this.tableName}`;
        const dataSql = `SELECT * FROM ${this.tableName} LIMIT ${size} OFFSET ${offset}`;

        const countResult = await this.databaseService.query(countSql);
        const totalElements = countResult.values?.[0]?.total || 0;
        const totalPages = Math.ceil(totalElements / size);

        const dataResult = await this.databaseService.query(dataSql);
        const content = (dataResult.values || []) as T[];

        return {
            content,
            totalElements,
            totalPages,
            page,
            size
        };
    }

    async delete(id: ID): Promise<void> {
        const sql = `DELETE FROM ${this.tableName} WHERE id = ?`;
        await this.databaseService.execute(sql, [id]);
    }

    protected generateUuid(): string {
        return generateUuidV7();
    }

    /**
     * Get the database service instance
     * This method is provided for repository extensions that need direct database access
     * for complex queries (e.g., aggregations, KPI calculations)
     *
     * @returns DatabaseService instance
     */
    protected getDatabaseService(): DatabaseService {
        return this.databaseService;
    }

    // ==================== SYNC HELPER METHODS ====================

    /**
     * Identifiant serveur d'une ligne locale. Plus de table id_mappings :
     * l'identité v2 est le sync_uid, et serverId est une colonne secondaire.
     * @deprecated Conservé pour les anciens services v1, qui ne sont plus le chemin d'écriture.
     */
    async getServerId(localId: string, _entityType: string): Promise<string | null> {
        if (!localId) return null;
        if (/^\d+$/.test(localId)) {
            return localId;
        }
        try {
            const result = await this.databaseService.query(
                `SELECT serverId FROM ${this.tableName} WHERE id = ? LIMIT 1`,
                [localId]
            );
            const serverId = result?.values?.[0]?.serverId;
            return serverId != null && String(serverId).length > 0 ? String(serverId) : null;
        } catch {
            return null;
        }
    }

    /**
     * @deprecated Plus d'écriture dans id_mappings. L'ACK v2 pose serverId sur la ligne.
     */
    async saveIdMapping(_localId: string, _serverId: string, _entityType: string): Promise<void> {
        throw new Error('id_mappings n’existe plus. L’identité v2 est le sync_uid ; l’ACK pose serverId sur la ligne.');
    }

    /**
     * Update sync status of an entity
     */
    async updateSyncStatus(id: ID, isSync: boolean): Promise<void> {
        const syncDate = isSync ? new Date().toISOString() : null;
        await this.databaseService.execute(
            `UPDATE ${this.tableName} SET isSync = ?, syncDate = ? WHERE id = ?`,
            [isSync ? 1 : 0, syncDate, id]
        );
    }
    /**
     * Find unsynced entities (isSync = 0 AND isLocal = 1)
     * Subclasses should override this if they need to filter by commercialUsername
     */
    async findUnsynced(commercialUsername: string, limit: number, offset: number, dateFilter?: DateFilter): Promise<T[]> {
        let sql = `SELECT * FROM ${this.tableName} WHERE isSync = 0 AND isLocal = 1`;
        const params: any[] = [limit, offset];

        if (dateFilter) {
            sql = `SELECT * FROM ${this.tableName} WHERE isSync = 0 AND isLocal = 1 AND created_at >= ? AND created_at <= ?`;
            params.unshift(dateFilter.startDate, dateFilter.endDate);
        }

        sql += ` LIMIT ? OFFSET ?`;
        const result = await this.databaseService.query(sql, params);
        return (result.values || []) as T[];
    }

    /**
     * Count unsynced entities (isSync = 0 AND isLocal = 1)
     */
    async countUnsynced(): Promise<number> {
        const sql = `SELECT COUNT(*) as total FROM ${this.tableName} WHERE isSync = 0 AND isLocal = 1`;
        const result = await this.databaseService.query(sql);
        return result.values?.[0]?.total || 0;
    }

    /**
     * Count updated entities (isSync = 0 AND isLocal = 0)
     */
    async countUpdated(): Promise<number> {
        const sql = `SELECT COUNT(*) as total FROM ${this.tableName} WHERE isSync = 0 AND isLocal = 0`;
        const result = await this.databaseService.query(sql);
        return result.values?.[0]?.total || 0;
    }
}
