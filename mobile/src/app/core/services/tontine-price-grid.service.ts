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

/**
 * Grille tontine de l'agence, distincte du prix crédit.
 * En ligne : relit `/api/v2/tontine/pricing` et met à jour SQLite.
 * Hors ligne : lit la dernière grille copiée.
 */
@Injectable({ providedIn: 'root' })
export class TontinePriceGridService {
  constructor(
    private readonly http: HttpClient,
    private readonly databaseService: DatabaseService
  ) {}

  async refreshFromServerIfOnline(): Promise<void> {
    try {
      const rows = await firstValueFrom(
        this.http.get<TontineArticlePriceRow[] | { data: TontineArticlePriceRow[] }>(
          `${environment.apiUrl}/api/v2/tontine/pricing`
        )
      );
      const list = Array.isArray(rows) ? rows : (rows?.data ?? []);
      await this.replaceLocal(list);
    } catch (error) {
      const local = await this.databaseService.query('SELECT COUNT(*) AS total FROM tontine_article_prices');
      const count = Number(local?.values?.[0]?.total ?? 0);
      if (count === 0) {
        throw error;
      }
    }
  }

  async unitPriceFor(articleId: string | number, fallback: number): Promise<number> {
    const id = Number(articleId);
    if (!Number.isFinite(id)) {
      return fallback;
    }
    const row = await this.findLocal(id);
    if (row && Number(row.unitPrice) > 0) {
      return Number(row.unitPrice);
    }
    return fallback;
  }

  async packPriceFor(articleId: string | number, packMode: string | undefined, fallback: number): Promise<number> {
    const row = await this.findLocal(Number(articleId));
    if (!row) {
      return fallback;
    }
    if (packMode && row.packMode === packMode && Number(row.packPrice) > 0) {
      return Number(row.packPrice);
    }
    if (Number(row.unitPrice) > 0 && row.unitsPerPack && row.unitsPerPack > 0 && packMode && packMode !== 'UNIT') {
      return Number(row.unitPrice) * row.unitsPerPack;
    }
    return fallback;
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
    await this.databaseService.execute('DELETE FROM tontine_article_prices');
    for (const row of rows) {
      if (row?.articleId == null) {
        continue;
      }
      await this.databaseService.execute(
        `INSERT INTO tontine_article_prices (articleId, agencyId, unitPrice, packMode, packPrice, unitsPerPack)
         VALUES (?, ?, ?, ?, ?, ?)`,
        [
          row.articleId,
          row.agencyId ?? null,
          row.unitPrice ?? 0,
          row.packMode ?? null,
          row.packPrice ?? null,
          row.unitsPerPack ?? null,
        ]
      );
    }
  }
}
