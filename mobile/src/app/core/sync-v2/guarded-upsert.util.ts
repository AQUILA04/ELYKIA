import { capSQLiteSet } from '@capacitor-community/sqlite';

export interface GuardedUpsertOptions {
  table: string;
  /** Colonne clé primaire (par défaut `id`, qui porte le `sync_uid` immuable). */
  pkColumn?: string;
  /** Colonnes à insérer/mettre à jour (incluant `pkColumn`, `serverSeq`, `syncState`). */
  columns: string[];
  values: any[];
  /** Colonnes à ne PAS écraser lors du DO UPDATE (ex. `createdAt` ou colonnes purement locales). */
  insertOnlyColumns?: string[];
  /** Si true, force la mise à jour même si la ligne était DIRTY (utilisé uniquement à l'ACK d'un push). */
  forceAcceptServerAck?: boolean;
}

/**
 * Construit un véritable SQLite UPSERT (`INSERT ... ON CONFLICT(pk) DO UPDATE ... WHERE ...`)
 * sans `syncHash` et sans `INSERT OR REPLACE` :
 *
 * - Ignore automatiquement toute réponse serveur obsolète (`excluded.serverSeq < table.serverSeq`).
 * - Protège de façon absolue les lignes modifiées localement (`syncState != 'SYNCED'`) sauf lors
 *   de l'ACK explicite du serveur (`forceAcceptServerAck = true`).
 * - Ne détruit jamais les colonnes purement locales absentes de `columns` (contrairement à `INSERT OR REPLACE`).
 */
export function buildGuardedUpsert(options: GuardedUpsertOptions): capSQLiteSet {
  const pk = options.pkColumn ?? 'id';
  const insertOnly = new Set([pk, ...(options.insertOnlyColumns ?? [])]);
  const updateCols = options.columns.filter(c => !insertOnly.has(c));

  const placeholders = options.columns.map(() => '?').join(', ');
  const setClauses = updateCols.map(c => `${c} = excluded.${c}`).join(', ');

  const whereGuard = options.forceAcceptServerAck
    ? `excluded.serverSeq >= COALESCE(${options.table}.serverSeq, 0)`
    : `COALESCE(${options.table}.syncState, 'SYNCED') = 'SYNCED' AND excluded.serverSeq >= COALESCE(${options.table}.serverSeq, 0)`;

  const statement =
    `INSERT INTO ${options.table} (${options.columns.join(', ')}) ` +
    `VALUES (${placeholders}) ` +
    `ON CONFLICT(${pk}) DO UPDATE SET ${setClauses} ` +
    `WHERE ${whereGuard}`;

  return { statement, values: options.values };
}

/**
 * Construit un UPDATE de merge au niveau champ pour une ligne locale en état `DIRTY_UPDATE` :
 * met à jour UNIQUEMENT les colonnes venues du serveur qui NE figurent PAS dans `dirtyFields`
 * afin de ne JAMAIS écraser les modifications locales encore en attente de push.
 */
export function buildFieldLevelMergeUpdate(
  table: string,
  pkValue: string,
  serverColumns: Record<string, any>,
  localDirtyFields: string[],
  serverSeq: number,
  pkColumn: string = 'id'
): capSQLiteSet | null {
  const dirtySet = new Set(localDirtyFields.map(f => f.trim()));
  const setParts: string[] = [];
  const values: any[] = [];

  for (const [col, val] of Object.entries(serverColumns)) {
    if (col === pkColumn || col === 'syncState' || col === 'dirtyFields' || col === 'isSync' || col === 'isLocal') {
      continue;
    }
    if (dirtySet.has(col)) {
      // Préservation stricte de la modification locale non encore poussée
      continue;
    }
    setParts.push(`${col} = ?`);
    values.push(val);
  }

  if (setParts.length === 0) {
    return null;
  }

  setParts.push('serverSeq = MAX(COALESCE(serverSeq, 0), ?)');
  values.push(serverSeq);
  values.push(pkValue);

  return {
    statement: `UPDATE ${table} SET ${setParts.join(', ')} WHERE ${pkColumn} = ? AND syncState = 'DIRTY_UPDATE'`,
    values
  };
}
