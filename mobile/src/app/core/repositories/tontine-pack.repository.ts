import { Injectable } from '@angular/core';
import { DatabaseService } from '../services/database.service';

export interface LocalTontinePackItem {
  id: number;
  packId: number;
  articleId: number;
  articleName: string;
  quantity: number;
  tontineUnitPrice: number;
  retailLineAmount: number;
  allocatedLineAmount: number;
  serverId?: number | null;
  slotLabel?: string | null;
  defaultArticleId?: string | null;
  /** `PackVariant[]` sérialisé : articles au choix du poste. */
  variantsJson?: string | null;
}

export interface LocalTontinePack {
  id: number;
  tontineSessionId: number;
  code: string;
  name: string;
  description?: string | null;
  retailValue: number;
  packPrice: number;
  discountAmount: number;
  associatedDailyStake: number;
  quota?: number | null;
  enrolledCount: number;
  status: string;
  enrollmentStartDate?: string | null;
  enrollmentEndDate?: string | null;
  serverId?: number | null;
  syncedAt?: string | null;
  items: LocalTontinePackItem[];
}

/**
 * Référentiel local-first (SQLite v48) des Packs Tontine publiés pour l'agence du commercial (Lot 3.4).
 * Les lectures se font exclusivement en local ; le remplacement du catalogue est atomique (transaction SQLite).
 */
@Injectable({ providedIn: 'root' })
export class TontinePackRepository {
  constructor(private readonly dbService: DatabaseService) {}

  async listPublished(sessionId?: number | string | null): Promise<LocalTontinePack[]> {
    const db = this.dbService.getDb();
    if (!db) {
      return [];
    }
    const sql = sessionId
      ? `SELECT * FROM tontine_packs WHERE status = 'PUBLISHED' AND tontineSessionId = ? ORDER BY packPrice ASC`
      : `SELECT * FROM tontine_packs WHERE status = 'PUBLISHED' ORDER BY packPrice ASC`;
    const params = sessionId ? [sessionId] : [];
    const res = await db.query(sql, params);
    const packs: LocalTontinePack[] = [];
    for (const row of res.values ?? []) {
      const itemsRes = await db.query(`SELECT * FROM tontine_pack_items WHERE packId = ? ORDER BY id ASC`, [row.id]);
      packs.push({
        ...row,
        items: (itemsRes.values ?? []) as LocalTontinePackItem[],
      });
    }
    return packs;
  }

  async listItems(packId: string): Promise<LocalTontinePackItem[]> {
    const db = this.dbService.getDb();
    if (!db) {
      return [];
    }
    const res = await db.query(`SELECT * FROM tontine_pack_items WHERE packId = ? ORDER BY serverId ASC, id ASC`, [packId]);
    return (res.values ?? []) as LocalTontinePackItem[];
  }

  async replacePublishedCatalog(packs: LocalTontinePack[], syncedAt: string): Promise<void> {
    const db = this.dbService.getDb();
    if (!db) {
      throw new Error('Database not initialized.');
    }
    // Une seule transaction atomique gérée par le plugin (executeSet) : un échec laisse l'ancien catalogue intact.
    const set: Array<{ statement: string; values: unknown[] }> = [
      { statement: 'DELETE FROM tontine_pack_items', values: [] },
      { statement: 'DELETE FROM tontine_packs', values: [] },
    ];
    for (const pack of packs) {
      set.push({
        statement: `INSERT OR REPLACE INTO tontine_packs
         (id, tontineSessionId, code, name, description, retailValue, packPrice, discountAmount, associatedDailyStake, quota, enrolledCount, status, syncedAt)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        values: [
          pack.id,
          pack.tontineSessionId,
          pack.code,
          pack.name,
          pack.description ?? null,
          pack.retailValue,
          pack.packPrice,
          pack.discountAmount,
          pack.associatedDailyStake,
          pack.quota ?? null,
          pack.enrolledCount ?? 0,
          pack.status || 'PUBLISHED',
          syncedAt,
        ],
      });
      for (const item of pack.items ?? []) {
        set.push({
          statement: `INSERT OR REPLACE INTO tontine_pack_items
           (id, packId, articleId, articleName, quantity, tontineUnitPrice, retailLineAmount, allocatedLineAmount,
            serverId, slotLabel, defaultArticleId, variantsJson)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
          values: [
            item.id,
            pack.id,
            item.articleId,
            item.articleName,
            item.quantity,
            item.tontineUnitPrice,
            item.retailLineAmount,
            item.allocatedLineAmount,
            item.serverId ?? null,
            item.slotLabel ?? null,
            item.defaultArticleId ?? null,
            item.variantsJson ?? null,
          ],
        });
      }
    }
    await db.executeSet(set, true);
  }
}
