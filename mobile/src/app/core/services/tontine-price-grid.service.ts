import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from 'src/environments/environment';
import { DatabaseService } from './database.service';

export interface TontineArticlePriceRow {
  articleId: number;
  agencyId?: number | null;
  unitPrice: number;
  packMode?: string | null;
  packPrice?: number | null;
  unitsPerPack?: number | null;
}

export type TontinePriceGridRefresh = 'fresh' | 'cached';

/**
 * Prix d'un pack selon la grille tontine, même règle que le serveur (`TontinePriceGridService.reprice`) :
 * le prix de pack de la grille pour ce conditionnement, sinon le prix unitaire multiplié par la taille du pack.
 */
export function tontineGridPackPrice(row: TontineArticlePriceRow, mode: string, unitsPerPack: number): number | null {
  if (row.packMode === mode && Number(row.packPrice) > 0) {
    return Number(row.packPrice);
  }
  return Number(row.unitPrice) > 0 ? Number(row.unitPrice) * (unitsPerPack > 0 ? unitsPerPack : 1) : null;
}

/**
 * Grille tontine de l'agence, distincte du prix crédit.
 * En ligne : relit `/api/v2/tontine/pricing` et met à jour SQLite.
 * Hors ligne : lit la dernière grille copiée. Sans copie locale, l'appelant doit afficher l'échec.
 */
@Injectable({ providedIn: 'root' })
export class TontinePriceGridService {
  constructor(
    private readonly http: HttpClient,
    private readonly databaseService: DatabaseService
  ) {}

  async refreshFromServerIfOnline(): Promise<TontinePriceGridRefresh> {
    try {
      const rows = await firstValueFrom(
        this.http.get<unknown>(`${environment.apiUrl}/api/v2/tontine/pricing`)
      );
      const list = this.asPriceRows(rows);
      if (!list) {
        throw new Error('La grille de prix tontine est illisible.');
      }
      await this.replaceLocal(list);
      return 'fresh';
    } catch (error) {
      const count = await this.localPriceCount();
      if (count > 0) {
        return 'cached';
      }
      throw error;
    }
  }

  async hasLocalPrices(): Promise<boolean> {
    return (await this.localPriceCount()) > 0;
  }

  async unitPriceFor(articleId: string | number): Promise<number | null> {
    const row = await this.rowFor(articleId);
    if (row && Number(row.unitPrice) > 0) {
      return Number(row.unitPrice);
    }
    return null;
  }

  async rowFor(articleId: string | number): Promise<TontineArticlePriceRow | null> {
    const id = await this.serverArticleId(articleId);
    return id === null ? null : this.findLocal(id);
  }

  /** La grille est indexée par identifiant serveur ; le téléphone désigne l'article par son `sync_uid`. */
  private async serverArticleId(articleId: string | number): Promise<number | null> {
    const numeric = Number(articleId);
    if (Number.isFinite(numeric)) {
      return numeric;
    }
    const local = await this.databaseService.query('SELECT serverId FROM articles WHERE id = ? LIMIT 1', [String(articleId)]);
    const serverId = Number(local?.values?.[0]?.serverId);
    return serverId > 0 ? serverId : null;
  }

  private asPriceRows(payload: unknown): TontineArticlePriceRow[] | null {
    if (Array.isArray(payload)) {
      return payload as TontineArticlePriceRow[];
    }
    if (payload && typeof payload === 'object' && Array.isArray((payload as { data?: unknown }).data)) {
      return (payload as { data: TontineArticlePriceRow[] }).data;
    }
    return null;
  }

  private async localPriceCount(): Promise<number> {
    const local = await this.databaseService.query('SELECT COUNT(*) AS total FROM tontine_article_prices');
    return Number(local?.values?.[0]?.total ?? 0);
  }

  private async findLocal(articleId: number): Promise<TontineArticlePriceRow | null> {
    const result = await this.databaseService.query(
      `SELECT articleId, agencyId, unitPrice, packMode, packPrice, unitsPerPack
       FROM tontine_article_prices WHERE articleId = ? LIMIT 1`,
      [articleId]
    );
    const row = result?.values?.[0];
    return row ? (row as TontineArticlePriceRow) : null;
  }

  private async replaceLocal(rows: TontineArticlePriceRow[]): Promise<void> {
    const statements = [
      { statement: 'DELETE FROM tontine_article_prices', values: [] as unknown[] },
      ...rows
        .filter(row => row?.articleId != null)
        .map(row => ({
          statement: `INSERT INTO tontine_article_prices (articleId, agencyId, unitPrice, packMode, packPrice, unitsPerPack)
         VALUES (?, ?, ?, ?, ?, ?)`,
          values: [
            row.articleId,
            row.agencyId ?? null,
            row.unitPrice ?? 0,
            row.packMode ?? null,
            row.packPrice ?? null,
            row.unitsPerPack ?? null,
          ]
        }))
    ];
    await this.databaseService.executeSet(statements);
  }
}
