import { SQLiteDBConnection } from '@capacitor-community/sqlite';
import { generateUuidV7, isUuid } from './uid.util';

/** Agrégats dont l'identifiant local n'était pas un UUID, avec les colonnes qui le reprennent. */
const AGGREGATES: Record<string, { table: string; children: Array<{ table: string; column: string }> }> = {
  DISTRIBUTION: {
    table: 'distributions',
    children: [
      { table: 'distribution_items', column: 'distributionId' },
      { table: 'recoveries', column: 'distributionId' }
    ]
  },
  ORDER: { table: 'orders', children: [{ table: 'order_items', column: 'orderId' }] },
  RECOVERY: { table: 'recoveries', children: [] }
};

/**
 * Les ventes, commandes et encaissements saisis avec un identifiant `local-…` ou `REC-…` ne pouvaient
 * pas partir : le serveur attend un UUID. On le remplace partout, dans la saisie et dans la file d'envoi,
 * puis la mutation repart. Sans effet si tout est déjà conforme.
 */
export async function repairPendingLocalUids(db: SQLiteDBConnection): Promise<number> {
  const rows = (await db.query(
    `SELECT aggregateType, aggregateUid FROM sync_outbox
      WHERE aggregateType IN ('DISTRIBUTION', 'ORDER', 'RECOVERY')`
  )).values ?? [];
  const stale = rows.filter(row => !isUuid(row.aggregateUid));
  // Les parents d'abord : un encaissement reprend l'identifiant de sa vente.
  stale.sort((a, b) => Number(a.aggregateType === 'RECOVERY') - Number(b.aggregateType === 'RECOVERY'));

  for (const row of stale) {
    const type = String(row.aggregateType);
    const previous = String(row.aggregateUid);
    const next = generateUuidV7();
    const { table, children } = AGGREGATES[type];

    if (type === 'RECOVERY') {
      await db.run(`UPDATE recoveries SET reference = COALESCE(reference, ?) WHERE id = ?`, [previous, previous]);
    }
    await db.run(`UPDATE ${table} SET id = ? WHERE id = ?`, [next, previous]);
    for (const child of children) {
      await db.run(`UPDATE ${child.table} SET ${child.column} = ? WHERE ${child.column} = ?`, [next, previous]);
    }
    await db.run(
      `UPDATE sync_outbox SET aggregateUid = ?, status = 'PENDING', retryCount = 0, nextRetryAt = NULL,
         lastErrorCode = NULL, lastErrorMessage = NULL WHERE aggregateType = ? AND aggregateUid = ?`,
      [next, type, previous]
    );
    // Les guillemets délimitent la valeur : la référence lisible d'un encaissement n'est pas touchée.
    await db.run(`UPDATE sync_outbox SET dependsOnUid = ? WHERE dependsOnUid = ?`, [next, previous]);
    await db.run(
      `UPDATE sync_outbox SET payloadJson = REPLACE(payloadJson, ?, ?)`,
      [`"distributionUid":"${previous}"`, `"distributionUid":"${next}"`]
    );
  }
  return stale.length;
}
