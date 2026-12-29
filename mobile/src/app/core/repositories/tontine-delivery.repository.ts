import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { DatabaseService } from '../services/database.service';
import { TontineDelivery, TontineDeliveryItem, TontineDeliveryStatus } from '../../models/tontine.model';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { DateFilter } from '../models/date-filter.model';
import { buildGuardedUpsert } from '../sync-v2/guarded-upsert.util';

@Injectable({
    providedIn: 'root'
})
export class TontineDeliveryRepository extends BaseRepository<TontineDelivery, string> {
    protected tableName = 'tontine_deliveries';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
    }

    override async getServerId(localId: string, entityType: string): Promise<string | null> {
        const mapped = await super.getServerId(localId, entityType);
        if (mapped || entityType !== 'tontine-delivery' || !localId) {
            return mapped;
        }
        const result = await this.databaseService.query(
            'SELECT serverId FROM tontine_deliveries WHERE id = ?',
            [localId]
        );
        const serverId = result?.values?.[0]?.serverId;
        return serverId === null || serverId === undefined ? null : String(serverId);
    }

    private mapRow(row: any): TontineDelivery {
        return {
            ...row,
            isLocal: row.isLocal === 1 || row.isLocal === true,
            isSync: row.isSync === 1 || row.isSync === true,
            needsDeliverSync: row.needsDeliverSync === 1 || row.needsDeliverSync === true,
            needsItemsSync: row.needsItemsSync === 1 || row.needsItemsSync === true
        };
    }

    override async findUnsynced(
        commercialUsername: string,
        limit: number,
        offset: number,
        dateFilter?: DateFilter
    ): Promise<TontineDelivery[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const params: any[] = [commercialUsername];
        let dateClause = '';

        if (dateFilter && (dateFilter.startDate || dateFilter.endDate)) {
            const dateExpr = `substr(COALESCE(NULLIF(deliveryDate, ''), requestDate), 1, 10)`;
            const rangeParts: string[] = [];
            if (dateFilter.startDate) {
                rangeParts.push(`${dateExpr} >= ?`);
                params.push(dateFilter.startDate);
            }
            if (dateFilter.endDate) {
                rangeParts.push(`${dateExpr} <= ?`);
                params.push(dateFilter.endDate);
            }
            dateClause = `
              AND (
                COALESCE(NULLIF(deliveryDate, ''), NULLIF(requestDate, '')) IS NULL
                OR (${rangeParts.join(' AND ')})
              )`;
        }

        const sql = `
            SELECT * FROM tontine_deliveries
            WHERE commercialUsername = ?
              AND (
                (isSync = 0 AND isLocal = 1)
                OR needsDeliverSync = 1
                OR needsItemsSync = 1
              )${dateClause}
            LIMIT ? OFFSET ?
        `;
        params.push(limit, offset);
        const result = await this.databaseService.query(sql, params);
        return (result.values || []).map((row: any) => this.mapRow(row));
    }

    async markAsSynced(localId: string, serverId: string): Promise<void> {
        if (!this.databaseService['db'] || localId === serverId) {
            if (this.databaseService['db'] && localId === serverId) {
                await this.databaseService.execute(
                    `UPDATE tontine_deliveries SET isSync = 1, isLocal = 0, needsDeliverSync = 0, needsItemsSync = 0, syncDate = datetime('now', 'localtime') WHERE id = ?`,
                    [localId]
                );
            }
            return;
        }
        const updateSet = [
            { statement: `UPDATE tontine_delivery_items SET tontineDeliveryId = ? WHERE tontineDeliveryId = ?`, values: [serverId, localId] },
            {
                statement: `UPDATE tontine_deliveries SET isSync = 1, isLocal = 0, needsDeliverSync = 0, id = ?, syncDate = datetime('now', 'localtime') WHERE id = ?`,
                values: [serverId, localId]
            }
        ];
        await this.databaseService.executeSet(updateSet);
    }

    /**
     * Deletes pending Local UUID rows that already have a synced server-id twin
     * (via id_mappings). Heals devices after hybrid sync that inserted a server
     * row without rewriting the local UUID.
     */
    async purgeSyncedOrphans(): Promise<number> {
        if (!this.databaseService['db']) {
            return 0;
        }

        const result = await this.databaseService.query(
            `SELECT td.id AS localId
             FROM tontine_deliveries td
             WHERE td.isLocal = 1 AND td.isSync = 0
               AND td.serverId IS NOT NULL
               AND EXISTS (
                 SELECT 1 FROM tontine_deliveries d2
                 WHERE d2.id = CAST(td.serverId AS TEXT) OR CAST(d2.serverId AS TEXT) = CAST(td.serverId AS TEXT)
               )`
        );

        const orphanIds: string[] = (result.values || []).map((row: any) => String(row.localId));
        if (orphanIds.length === 0) {
            return 0;
        }

        for (const localId of orphanIds) {
            await this.databaseService.execute(
                `DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?`,
                [localId]
            );
            await this.databaseService.execute(
                `DELETE FROM tontine_deliveries WHERE id = ? AND isLocal = 1 AND isSync = 0`,
                [localId]
            );
        }

        console.log(`[TontineDeliveryRepository] Purged ${orphanIds.length} synced orphan delivery(ies).`);
        return orphanIds.length;
    }

    /**
     * Supprime les livraisons sans identifiant enregistrées à partir de `delivery: { id: null }`
     * (réponse `/tontines/members` pour un membre sans commande). Après clôture, tous les membres
     * passent en PENDING et ces lignes s'affichaient comme des commandes vides.
     */
    async purgePhantomDeliveries(): Promise<number> {
        if (!this.databaseService['db']) {
            return 0;
        }
        const isPhantomId = (column: string) => `(${column} IS NULL OR TRIM(${column}) IN ('', 'null', 'undefined'))`;
        const result = await this.databaseService.query(
            `SELECT COUNT(*) AS total FROM tontine_deliveries WHERE ${isPhantomId('id')}`
        );
        const total = Number(result.values?.[0]?.total || 0);
        if (total === 0) {
            return 0;
        }
        await this.databaseService.execute(
            `DELETE FROM tontine_delivery_items WHERE ${isPhantomId('tontineDeliveryId')}`
        );
        await this.databaseService.execute(
            `DELETE FROM tontine_deliveries WHERE ${isPhantomId('id')}`
        );
        console.log(`[TontineDeliveryRepository] Purged ${total} phantom delivery(ies) without id.`);
        return total;
    }

    /**
     * Supprime la ligne locale (UUID) et ses articles une fois sa jumelle serveur enregistrée.
     * Sans cela, la ligne locale restait en PENDING à côté de la ligne livrée.
     */
    async deleteLocalTwin(localId: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?`,
            [localId]
        );
        await this.databaseService.execute(
            `DELETE FROM tontine_deliveries WHERE id = ?`,
            [localId]
        );
    }

    /** Statut renvoyé par le serveur (par ex. VALIDATED quand la validation automatique est activée). */
    async setStatus(deliveryId: string, status: TontineDeliveryStatus): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE tontine_deliveries SET status = ? WHERE id = ?`,
            [status, deliveryId]
        );
    }

    /**
     * Réservation indicative du stock tontine : quantités des commandes non livrées du commercial,
     * article par article (rien n'est bloqué ni sorti du stock).
     */
    async reservedQuantitiesByArticle(commercialUsername: string): Promise<Map<string, number>> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const result = await this.databaseService.query(
            `SELECT i.articleId AS articleId, SUM(i.quantity) AS quantity
             FROM tontine_delivery_items i
             INNER JOIN tontine_deliveries d ON d.id = i.tontineDeliveryId
             WHERE d.commercialUsername = ?
               AND UPPER(TRIM(d.status)) IN ('PENDING', 'VALIDATED')
             GROUP BY i.articleId`,
            [commercialUsername]
        );
        const reserved = new Map<string, number>();
        for (const row of result.values || []) {
            if (row.articleId != null) {
                reserved.set(String(row.articleId), Number(row.quantity) || 0);
            }
        }
        return reserved;
    }

    async markDeliverSynced(deliveryId: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE tontine_deliveries SET needsDeliverSync = 0, isSync = 1, syncDate = datetime('now', 'localtime') WHERE id = ?`,
            [deliveryId]
        );
    }

    /** Les nouveaux articles de la commande sont partis au serveur (PUT /items). */
    async markItemsSynced(deliveryId: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE tontine_deliveries SET needsItemsSync = 0, isSync = 1, syncDate = datetime('now', 'localtime') WHERE id = ?`,
            [deliveryId]
        );
    }

    /** Articles modifiés hors ligne sur une commande déjà synchronisée : à envoyer à la prochaine synchro. */
    async markItemsPending(deliveryId: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE tontine_deliveries SET needsItemsSync = 1 WHERE id = ?`,
            [deliveryId]
        );
    }

    async updateDeliveryStatusFields(
        deliveryId: string,
        fields: {
            status: TontineDeliveryStatus;
            deliveryDate?: string | null;
            needsDeliverSync?: boolean;
            isSync?: boolean;
            isLocal?: boolean;
            syncDate?: string | null;
        }
    ): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            `UPDATE tontine_deliveries
             SET status = ?,
                 deliveryDate = ?,
                 needsDeliverSync = ?,
                 isSync = COALESCE(?, isSync),
                 isLocal = COALESCE(?, isLocal),
                 syncDate = COALESCE(?, syncDate)
             WHERE id = ?`,
            [
                fields.status,
                fields.deliveryDate ?? null,
                fields.needsDeliverSync ? 1 : 0,
                fields.isSync === undefined ? null : (fields.isSync ? 1 : 0),
                fields.isLocal === undefined ? null : (fields.isLocal ? 1 : 0),
                fields.syncDate === undefined ? null : fields.syncDate,
                deliveryId
            ]
        );
    }

    async saveAll(entities: TontineDelivery[]): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        if (!entities.length) return;

        const queryItems = `
      INSERT INTO tontine_delivery_items(
            id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel, substitutedFromArticleId
          ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          ON CONFLICT(id) DO UPDATE SET
            tontineDeliveryId = excluded.tontineDeliveryId,
            articleId = excluded.articleId,
            quantity = excluded.quantity,
            unitPrice = excluded.unitPrice,
            totalPrice = excluded.totalPrice,
            salePackMode = excluded.salePackMode,
            packCount = excluded.packCount,
            unitsPerPack = excluded.unitsPerPack,
            packLabel = excluded.packLabel,
            substitutedFromArticleId = excluded.substitutedFromArticleId
            `;

        const set: capSQLiteSet[] = [];
        const now = new Date().toISOString();

        for (const d of entities) {
            const delivery = d as any;
            set.push(buildGuardedUpsert({
                table: 'tontine_deliveries',
                pkColumn: 'id',
                columns: [
                    'id', 'reference', 'tontineMemberId', 'commercialUsername', 'requestDate', 'deliveryDate',
                    'totalAmount', 'status', 'isLocal', 'isSync', 'syncDate', 'operationConsentCode',
                    'needsDeliverSync', 'authenticityCode', 'plannedDeliveryDate',
                    'declaredSocietyShare', 'societyShareReference', 'societyShareComment', 'needsItemsSync',
                    'serverSeq', 'syncState', 'deletedAt'
                ],
                values: [
                    delivery.id, delivery.reference || null, delivery.tontineMemberId, delivery.commercialUsername,
                    delivery.requestDate, delivery.deliveryDate, delivery.totalAmount, delivery.status,
                    delivery.isLocal ? 1 : 0, delivery.isSync ? 1 : 0, delivery.syncDate || now,
                    delivery.operationConsentCode || null,
                    delivery.needsDeliverSync ? 1 : 0,
                    delivery.authenticityCode || null,
                    delivery.plannedDeliveryDate || null,
                    delivery.declaredSocietyShare ?? null,
                    delivery.societyShareReference || null,
                    delivery.societyShareComment || null,
                    delivery.needsItemsSync ? 1 : 0,
                    delivery.serverSeq ?? 0,
                    delivery.isSync === false ? 'DIRTY_CREATE' : 'SYNCED',
                    null
                ]
            }));

            if (delivery.items && delivery.items.length) {
                set.push({
                    statement: 'DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?',
                    values: [delivery.id]
                });
                for (const item of delivery.items) {
                    set.push({
                        statement: queryItems,
                        values: [
                            item.id, delivery.id, item.articleId, item.quantity, item.unitPrice, item.totalPrice,
                            item.salePackMode || null, item.packCount || null, item.unitsPerPack || null, item.packLabel || null,
                            item.substitutedFromArticleId ?? null
                        ]
                    });
                }
            }
        }

        await this.databaseService.executeSet(set);
    }

    async getByMemberAndCommercial(memberId: string, commercialUsername: string): Promise<TontineDelivery[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');

        const deliveriesResult = await this.databaseService.query('SELECT * FROM tontine_deliveries WHERE tontineMemberId = ? AND commercialUsername = ?', [memberId, commercialUsername]);
        const deliveries = (deliveriesResult.values || []).map((row: any) => this.mapRow(row));

        for (const d of deliveries) {
            const itemsQuery = `
                SELECT
                    tdi.*,
                    a.name as articleName,
                    a.commercialName as articleCommercialName
                FROM tontine_delivery_items tdi
                LEFT JOIN articles a ON tdi.articleId = a.id
                WHERE tdi.tontineDeliveryId = ?
            `;
            const itemsResult = await this.databaseService.query(itemsQuery, [d.id]);

            d.items = (itemsResult.values || []).map((item: any) => ({
                ...item,
                articleName: item.articleCommercialName || item.articleName || 'Article inconnu'
            }));
        }

        return deliveries;
    }

    async setAuthenticityCode(deliveryId: string, code: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            'UPDATE tontine_deliveries SET authenticityCode = ? WHERE id = ?',
            [code, deliveryId]
        );
    }

    async replaceItems(
        deliveryId: string,
        items: TontineDeliveryItem[],
        totalAmount: number,
        planned?: { plannedDeliveryDate: string | null }
    ): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute('DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?', [deliveryId]);
        for (const item of items) {
            await this.databaseService.execute(
                `INSERT INTO tontine_delivery_items
                    (id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel, substitutedFromArticleId)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                [
                    item.id,
                    deliveryId,
                    item.articleId,
                    item.quantity,
                    item.unitPrice,
                    item.totalPrice,
                    item.salePackMode ?? null,
                    item.packCount ?? null,
                    item.unitsPerPack ?? null,
                    item.packLabel ?? null,
                    item.substitutedFromArticleId ?? null
                ]
            );
        }
        await this.databaseService.execute(
            'UPDATE tontine_deliveries SET totalAmount = ? WHERE id = ?',
            [totalAmount, deliveryId]
        );
        if (planned) {
            await this.databaseService.execute(
                'UPDATE tontine_deliveries SET plannedDeliveryDate = ? WHERE id = ?',
                [planned.plannedDeliveryDate, deliveryId]
            );
        }
    }

    async getItems(deliveryId: string): Promise<any[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const sql = `SELECT * FROM tontine_delivery_items WHERE tontineDeliveryId = ?`;
        const result = await this.databaseService.query(sql, [deliveryId]);
        return result.values || [];
    }

    async findByCommercialAndDate(commercialUsername: string, date: string): Promise<any[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const sql = `
            SELECT td.*, c.fullName as clientName
            FROM tontine_deliveries td
            LEFT JOIN tontine_members tm ON td.tontineMemberId = tm.id
            LEFT JOIN clients c ON tm.clientId = c.id
            WHERE td.commercialUsername = ? AND td.requestDate LIKE ?
        `;
        const result = await this.databaseService.query(sql, [commercialUsername, `${date}%`]);
        return (result.values || []).map((row: any) => ({
            ...this.mapRow(row),
            clientName: row.clientName
        }));
    }
}
