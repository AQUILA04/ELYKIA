import { Injectable } from '@angular/core';
import { BaseRepository } from './base.repository';
import { DatabaseService } from '../services/database.service';
import { TontineDelivery, TontineDeliveryItem, TontineDeliveryStatus } from '../../models/tontine.model';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { DateFilter } from '../models/date-filter.model';

@Injectable({
    providedIn: 'root'
})
export class TontineDeliveryRepository extends BaseRepository<TontineDelivery, string> {
    protected tableName = 'tontine_deliveries';

    constructor(databaseService: DatabaseService) {
        super(databaseService);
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
             INNER JOIN id_mappings m
               ON m.localId = td.id AND m.entityType = 'tontine-delivery'
             WHERE td.isLocal = 1 AND td.isSync = 0
               AND EXISTS (
                 SELECT 1 FROM tontine_deliveries d2 WHERE d2.id = m.serverId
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

        const queryDelivery = `
      INSERT OR REPLACE INTO tontine_deliveries(
          id, reference, tontineMemberId, commercialUsername, requestDate, deliveryDate, totalAmount, status, isLocal, isSync, syncDate, syncHash, operationConsentCode, needsDeliverSync, authenticityCode, plannedDeliveryDate,
          declaredSocietyShare, societyShareReference, societyShareComment, needsItemsSync
        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          `;

        const queryItems = `
      INSERT OR REPLACE INTO tontine_delivery_items(
            id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel
          ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            `;

        const set: capSQLiteSet[] = [];

        for (const d of entities) {
            const delivery = d as any;
            set.push({
                statement: queryDelivery,
                values: [
                    delivery.id, delivery.reference || null, delivery.tontineMemberId, delivery.commercialUsername, delivery.requestDate, delivery.deliveryDate, delivery.totalAmount, delivery.status,
                    delivery.isLocal ? 1 : 0, delivery.isSync ? 1 : 0, delivery.syncDate || new Date().toISOString(), delivery.syncHash,
                    delivery.operationConsentCode || null,
                    delivery.needsDeliverSync ? 1 : 0,
                    delivery.authenticityCode || null,
                    delivery.plannedDeliveryDate || null,
                    delivery.declaredSocietyShare ?? null,
                    delivery.societyShareReference || null,
                    delivery.societyShareComment || null,
                    delivery.needsItemsSync ? 1 : 0
                ]
            });

            if (delivery.items && delivery.items.length) {
                // La liste fournie remplace les articles de la commande (pas d'anciennes lignes résiduelles).
                set.push({
                    statement: 'DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?',
                    values: [delivery.id]
                });
                for (const item of delivery.items) {
                    set.push({
                        statement: queryItems,
                        values: [
                            item.id, delivery.id, item.articleId, item.quantity, item.unitPrice, item.totalPrice,
                            item.salePackMode || null, item.packCount || null, item.unitsPerPack || null, item.packLabel || null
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

    /** Commandes pas encore remises (PENDING, VALIDATED) de ces membres, avec leurs articles. */
    async findPendingWithItemsByMembers(memberIds: string[], commercialUsername: string): Promise<TontineDelivery[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const deliveries: TontineDelivery[] = [];
        // SQLite limite le nombre de paramètres d'une requête : lecture par paquets.
        for (let start = 0; start < memberIds.length; start += 500) {
            const ids = memberIds.slice(start, start + 500);
            const condition = `d.commercialUsername = ?
                AND d.tontineMemberId IN (${ids.map(() => '?').join(', ')})
                AND d.id IS NOT NULL AND TRIM(d.id) NOT IN ('', 'null', 'undefined')
                AND UPPER(TRIM(COALESCE(d.status, ''))) IN ('PENDING', 'VALIDATED')`;
            const params = [commercialUsername, ...ids];
            const orders = await this.databaseService.query(
                `SELECT d.* FROM tontine_deliveries d WHERE ${condition}`,
                params
            );
            const items = await this.databaseService.query(
                `SELECT tdi.*, a.name AS articleName, a.commercialName AS articleCommercialName
                 FROM tontine_delivery_items tdi
                 INNER JOIN tontine_deliveries d ON d.id = tdi.tontineDeliveryId
                 LEFT JOIN articles a ON tdi.articleId = a.id
                 WHERE ${condition}`,
                params
            );
            for (const row of orders.values || []) {
                const delivery = this.mapRow(row);
                delivery.items = (items.values || [])
                    .filter((item: any) => item.tontineDeliveryId === delivery.id)
                    .map((item: any) => ({
                        ...item,
                        articleName: item.articleCommercialName || item.articleName || 'Article inconnu'
                    }));
                deliveries.push(delivery);
            }
        }
        return deliveries;
    }

    async setPlannedDeliveryDate(deliveryId: string, plannedDeliveryDate: string): Promise<void> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        await this.databaseService.execute(
            'UPDATE tontine_deliveries SET plannedDeliveryDate = ? WHERE id = ?',
            [plannedDeliveryDate, deliveryId]
        );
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
                    (id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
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
                    item.packLabel ?? null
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

    /**
     * Enregistre les articles reçus du serveur pour une commande qui n'en a pas en local.
     * N'écrase rien si une modification d'articles est en attente d'envoi (needsItemsSync = 1).
     * Un seul lot atomique : tout ou rien. Renvoie `true` si les lignes ont été écrites.
     */
    async saveServerItems(deliveryId: string, items: TontineDeliveryItem[]): Promise<boolean> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        if (!items.length) return false;
        const row = await this.databaseService.query(
            'SELECT needsItemsSync FROM tontine_deliveries WHERE id = ?',
            [deliveryId]
        );
        const pending = row.values?.[0]?.needsItemsSync;
        if (pending === 1 || pending === true) {
            return false;
        }
        const insert = `INSERT OR REPLACE INTO tontine_delivery_items
            (id, tontineDeliveryId, articleId, quantity, unitPrice, totalPrice, salePackMode, packCount, unitsPerPack, packLabel)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`;
        const set: capSQLiteSet[] = [
            { statement: 'DELETE FROM tontine_delivery_items WHERE tontineDeliveryId = ?', values: [deliveryId] },
            ...items.map(item => ({
                statement: insert,
                values: [
                    item.id, deliveryId, item.articleId, item.quantity, item.unitPrice, item.totalPrice,
                    item.salePackMode ?? null, item.packCount ?? null, item.unitsPerPack ?? null, item.packLabel ?? null
                ]
            }))
        ];
        await this.databaseService.executeSet(set);
        return true;
    }

    /** Articles d'une commande avec le nom de l'article (même lecture que `getByMemberAndCommercial`). */
    async getItemsWithArticles(deliveryId: string): Promise<any[]> {
        if (!this.databaseService['db']) throw new Error('Database not initialized.');
        const result = await this.databaseService.query(
            `SELECT tdi.*, a.name AS articleName, a.commercialName AS articleCommercialName
             FROM tontine_delivery_items tdi
             LEFT JOIN articles a ON tdi.articleId = a.id
             WHERE tdi.tontineDeliveryId = ?`,
            [deliveryId]
        );
        return (result.values || []).map((item: any) => ({
            ...item,
            articleName: item.articleCommercialName || item.articleName || 'Article inconnu'
        }));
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
