import { Injectable, Optional } from '@angular/core';
import { capSQLiteSet } from '@capacitor-community/sqlite';
import { DatabaseService } from './database.service';
import { Article } from '../../models/article.model';
import { generateUuidV7 } from '../sync-v2/uid.util';
import { OutboxSendGuard } from '../sync-v2/outbox-send-guard';
import { MobileActivityJournalService } from '../telemetry/mobile-activity-journal.service';

/** États dans lesquels le serveur n'a pas la pièce : elle peut encore changer sur le téléphone. */
const UNSENT_STATUSES = ['PENDING', 'FAILED_PERMANENT', 'BLOCKED_BY_PARENT'];
const UNSENT_SQL = UNSENT_STATUSES.map(status => `'${status}'`).join(', ');

export interface PendingDistributionChange {
  clientId: string;
  articles: Array<{ articleId: string; quantity: number }>;
  advance: number;
  dailyPayment: number;
  startDate: string;
  endDate: string;
}

interface PendingLine {
  articleId: string;
  quantity: number;
  unitPrice: number;
  substitutedFromArticleId: number | null;
}

/**
 * Modification et suppression d'une distribution saisie sur le téléphone et pas encore envoyée.
 * La pièce, ses lignes, le stock du commercial et la mutation à envoyer changent ensemble :
 * le serveur reçoit exactement ce que le téléphone affiche, ou rien.
 */
@Injectable({ providedIn: 'root' })
export class PendingDistributionService {
  constructor(
    private readonly db: DatabaseService,
    private readonly sendGuard: OutboxSendGuard = new OutboxSendGuard(),
    @Optional() private readonly activityJournal?: MobileActivityJournalService
  ) {}

  /**
   * Articles proposés à la modification : le disponible compte ce que la distribution détient déjà,
   * et un article déjà vendu garde son prix enregistré.
   */
  async editableArticles(distributionId: string, commercialUsername: string): Promise<Article[]> {
    this.assertNotOrderSale((await this.assertEditable(distributionId, commercialUsername)).payload);
    const lines = new Map((await this.lines(distributionId)).map(line => [line.articleId, line]));
    const rows = (await this.db.query(
      `SELECT a.*, COALESCE(SUM(s.quantityRemaining), 0) AS positionQuantity, MAX(s.unitPrice) AS positionUnitPrice
         FROM articles a
         LEFT JOIN commercial_stock_items s ON s.articleId = a.id AND s.commercialUsername = ?
          AND COALESCE(s.activityType, 'CREDIT') = 'CREDIT'
        WHERE s.articleId IS NOT NULL
           OR a.id IN (SELECT articleId FROM distribution_items WHERE distributionId = ?)
        GROUP BY a.id
        ORDER BY a.name`,
      [commercialUsername, distributionId]
    )).values ?? [];

    return rows
      .map((row: any) => {
        const { positionQuantity, positionUnitPrice, ...article } = row;
        const line = lines.get(String(article.id));
        return {
          ...article,
          id: String(article.id),
          stockQuantity: (Number(positionQuantity) || 0) + (line?.quantity ?? 0),
          creditSalePrice: line ? line.unitPrice : Number(positionUnitPrice) || 0
        } as Article;
      })
      .filter((article: Article) => article.stockQuantity > 0);
  }

  async update(distributionId: string, commercialUsername: string, change: PendingDistributionChange): Promise<void> {
    await this.sendGuard.run(() => this.applyUpdate(distributionId, commercialUsername, change));
    this.activityJournal?.track('DISTRIBUTION_UPDATED', 'BUSINESS', {
      entityType: 'DISTRIBUTION',
      entityUid: distributionId,
      offline: true,
      advance: change.advance,
      lineCount: change.articles.filter(a => a.quantity > 0).length,
    });
  }

  async remove(distributionId: string, commercialUsername: string): Promise<void> {
    await this.sendGuard.run(() => this.applyRemove(distributionId, commercialUsername));
    this.activityJournal?.track('DISTRIBUTION_CANCELLED', 'BUSINESS', {
      entityType: 'DISTRIBUTION',
      entityUid: distributionId,
      offline: true,
    });
  }

  private async applyUpdate(distributionId: string, commercialUsername: string, change: PendingDistributionChange): Promise<void> {
    const mutation = await this.assertEditable(distributionId, commercialUsername);
    this.assertNotOrderSale(mutation.payload);
    const previous = new Map((await this.lines(distributionId)).map(line => [line.articleId, line]));
    const wanted = change.articles.filter(item => item.quantity > 0);
    if (wanted.length === 0) {
      throw new Error('Une distribution doit garder au moins un article.');
    }

    const next: PendingLine[] = [];
    for (const item of wanted) {
      if (!Number.isInteger(item.quantity)) {
        throw new Error('La quantité doit être un nombre entier.');
      }
      const kept = previous.get(item.articleId);
      const position = await this.position(item.articleId, commercialUsername);
      const available = position.quantity + (kept?.quantity ?? 0);
      if (item.quantity > available) {
        throw new Error(`Stock insuffisant : ${available} unité(s) disponible(s) pour cet article.`);
      }
      const unitPrice = kept ? kept.unitPrice : position.unitPrice;
      if (unitPrice <= 0) {
        throw new Error('Cet article n\'a pas de prix dans votre stock.');
      }
      next.push({
        articleId: item.articleId,
        quantity: item.quantity,
        unitPrice,
        substitutedFromArticleId: kept?.substitutedFromArticleId ?? null
      });
    }

    const total = next.reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
    const advance = change.advance || 0;
    if (advance < 0 || advance > total) {
      throw new Error('L\'avance doit rester entre zéro et le montant de la distribution.');
    }
    const previousTotal = [...previous.values()].reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
    const now = new Date().toISOString();
    const payload = {
      ...mutation.payload,
      clientUid: change.clientId,
      advance,
      dailyPayment: change.dailyPayment,
      startDate: change.startDate,
      endDate: change.endDate,
      totalAmount: total,
      paidAmount: advance,
      remainingAmount: total - advance,
      confirmedAmount: total,
      items: next.map(line => ({
        articleUid: line.articleId,
        quantity: line.quantity,
        unitPrice: line.unitPrice,
        substitutedFromArticleId: line.substitutedFromArticleId
      }))
    };

    const statements: capSQLiteSet[] = [
      {
        statement: `UPDATE distributions SET clientId = ?, totalAmount = ?, advance = ?, paidAmount = ?,
          remainingAmount = ?, dailyPayment = ?, startDate = ?, endDate = ?, articleCount = ?, syncDate = ?
          WHERE id = ?`,
        values: [change.clientId, total, advance, advance, total - advance, change.dailyPayment,
          change.startDate, change.endDate, next.length, now, distributionId]
      },
      { statement: 'DELETE FROM distribution_items WHERE distributionId = ?', values: [distributionId] },
      ...next.map(line => ({
        statement: `INSERT INTO distribution_items
          (id, distributionId, articleId, quantity, unitPrice, totalPrice, substitutedFromArticleId)
          VALUES (?, ?, ?, ?, ?, ?, ?)`,
        values: [generateUuidV7(), distributionId, line.articleId, line.quantity, line.unitPrice,
          line.unitPrice * line.quantity, line.substitutedFromArticleId]
      })),
      ...this.stockStatements(commercialUsername, previous, next),
      {
        statement: 'UPDATE transactions SET clientId = ?, amount = ? WHERE id = ?',
        values: [change.clientId, total, `trans-${distributionId}`]
      },
      this.snapshotStatement(commercialUsername, total - previousTotal, now),
      {
        // Nouvel identifiant de mutation : un refus déjà reçu pour l'ancienne version ne s'applique pas.
        statement: `UPDATE sync_outbox SET mutationId = ?, payloadJson = ?, dependsOnUid = ?, status = 'PENDING',
          retryCount = 0, nextRetryAt = NULL, lastErrorCode = NULL, lastErrorMessage = NULL, updatedAt = ?
          WHERE mutationId = ? AND status IN (${UNSENT_SQL})`,
        values: [generateUuidV7(), JSON.stringify(payload), change.clientId, now, mutation.mutationId]
      }
    ];
    await this.db.executeSet(statements);
  }

  private async applyRemove(distributionId: string, commercialUsername: string): Promise<void> {
    const mutation = await this.assertEditable(distributionId, commercialUsername);
    const previous = new Map((await this.lines(distributionId)).map(line => [line.articleId, line]));
    const previousTotal = [...previous.values()].reduce((sum, line) => sum + line.unitPrice * line.quantity, 0);
    await this.db.executeSet([
      ...this.stockStatements(commercialUsername, previous, []),
      { statement: 'DELETE FROM distribution_items WHERE distributionId = ?', values: [distributionId] },
      { statement: 'DELETE FROM distributions WHERE id = ?', values: [distributionId] },
      { statement: 'DELETE FROM transactions WHERE id = ?', values: [`trans-${distributionId}`] },
      // La commande redevient à vendre.
      ...(mutation.payload['orderUid']
        ? [{ statement: `UPDATE orders SET status = 'ACCEPTED' WHERE id = ?`, values: [mutation.payload['orderUid']] }]
        : []),
      this.snapshotStatement(commercialUsername, -previousTotal, new Date().toISOString()),
      {
        statement: `DELETE FROM sync_outbox WHERE mutationId = ? AND status IN (${UNSENT_SQL})`,
        values: [mutation.mutationId]
      }
    ]);
  }

  /** Les lignes d'une commande vendue sont celles de la commande : on l'annule, on ne la modifie pas. */
  private assertNotOrderSale(payload: Record<string, unknown>): void {
    if (payload['orderUid']) {
      throw new Error('Cette vente vient d\'une commande : supprimez-la pour la refaire, elle ne se modifie pas.');
    }
  }

  private async assertEditable(
    distributionId: string,
    commercialUsername: string
  ): Promise<{ mutationId: string; payload: Record<string, unknown> }> {
    const distribution = (await this.db.query(
      'SELECT id FROM distributions WHERE id = ? AND commercialId = ?',
      [distributionId, commercialUsername]
    )).values?.[0];
    if (!distribution) {
      throw new Error('Distribution introuvable sur ce téléphone.');
    }
    const mutations = (await this.db.query(
      `SELECT mutationId, status, payloadJson FROM sync_outbox
        WHERE commercialUsername = ? AND aggregateType = 'DISTRIBUTION' AND aggregateUid = ? AND operation = 'CREATE'`,
      [commercialUsername, distributionId]
    )).values ?? [];
    const mutation = mutations[0];
    if (!mutation || !UNSENT_STATUSES.includes(String(mutation.status))
      || this.sendGuard.isSending(String(mutation.mutationId))) {
      throw new Error('Cette distribution est déjà envoyée ou en cours d\'envoi : elle ne change plus sur le téléphone.');
    }
    const recovery = (await this.db.query(
      'SELECT COUNT(*) AS total FROM recoveries WHERE distributionId = ?',
      [distributionId]
    )).values?.[0];
    if (Number(recovery?.total) > 0) {
      throw new Error('Un recouvrement est enregistré sur cette distribution : elle ne peut plus changer.');
    }
    return { mutationId: String(mutation.mutationId), payload: JSON.parse(String(mutation.payloadJson)) };
  }

  private async lines(distributionId: string): Promise<PendingLine[]> {
    const rows = (await this.db.query(
      `SELECT articleId, quantity, unitPrice, substitutedFromArticleId FROM distribution_items WHERE distributionId = ?`,
      [distributionId]
    )).values ?? [];
    return rows.map((row: any) => ({
      articleId: String(row.articleId),
      quantity: Number(row.quantity) || 0,
      unitPrice: Number(row.unitPrice) || 0,
      substitutedFromArticleId: row.substitutedFromArticleId ?? null
    }));
  }

  private async position(articleId: string, commercialUsername: string): Promise<{ quantity: number; unitPrice: number }> {
    const row = (await this.db.query(
      `SELECT COALESCE(SUM(quantityRemaining), 0) AS quantity, COALESCE(MAX(unitPrice), 0) AS unitPrice
         FROM commercial_stock_items
        WHERE articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = 'CREDIT'`,
      [articleId, commercialUsername]
    )).values?.[0];
    return { quantity: Number(row?.quantity) || 0, unitPrice: Number(row?.unitPrice) || 0 };
  }

  /** Rend au stock ce qui sort de la distribution et en retire ce qui y entre. */
  private stockStatements(
    commercialUsername: string,
    previous: Map<string, PendingLine>,
    next: PendingLine[]
  ): capSQLiteSet[] {
    const deltas = new Map<string, number>();
    previous.forEach(line => deltas.set(line.articleId, line.quantity));
    next.forEach(line => deltas.set(line.articleId, (deltas.get(line.articleId) ?? 0) - line.quantity));
    return [...deltas]
      .filter(([, delta]) => delta !== 0)
      .map(([articleId, delta]) => ({
        statement: `UPDATE commercial_stock_items
          SET quantityRemaining = quantityRemaining + ?, quantitySold = MAX(0, COALESCE(quantitySold, 0) - ?)
          WHERE rowid = (SELECT rowid FROM commercial_stock_items
            WHERE articleId = ? AND commercialUsername = ? AND COALESCE(activityType, 'CREDIT') = 'CREDIT'
            ORDER BY quantityRemaining DESC LIMIT 1)`,
        values: [delta, delta, articleId, commercialUsername]
      }));
  }

  private snapshotStatement(commercialUsername: string, delta: number, now: string): capSQLiteSet {
    return {
      statement: `UPDATE commercial_stock_snapshot SET localSalesTotal = localSalesTotal + ?, updatedAt = ?
        WHERE commercialUsername = ?`,
      values: [delta, now, commercialUsername]
    };
  }
}
