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
    const id = Number(articleId);
    if (!Number.isFinite(id)) {
      return null;
    }
    const row = await this.findLocal(id);
    if (row && Number(row.unitPrice) > 0) {
      return Number(row.unitPrice);
    }
    return null;
  }

  async packPriceFor(articleId: string | number, packMode: string | undefined): Promise<number | null> {
    const row = await this.findLocal(Number(articleId));
    if (!row) {
      return null;
    }
    if (packMode && row.packMode === packMode && Number(row.packPrice) > 0) {
      return Number(row.packPrice);
    }
    if (Number(row.unitPrice) > 0 && row.unitsPerPack && row.unitsPerPack > 0 && packMode && packMode !== 'UNIT') {
      return Number(row.unitPrice) * row.unitsPerPack;
    }
    return null;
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
