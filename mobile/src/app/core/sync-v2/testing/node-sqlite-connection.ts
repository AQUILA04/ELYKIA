/**
 * Connexion SQLite réelle (module `node:sqlite`) au contrat de `SQLiteDBConnection`,
 * pour exécuter les schémas et les écritures de l'application hors téléphone.
 */
export function openNodeSqlite({ executeOpensTransaction = false } = {}) {
  const { DatabaseSync } = (globalThis as any).process.getBuiltinModule('node:sqlite');
  const db = new DatabaseSync(':memory:');
  const run = (statement: string, values: unknown[] = []) => {
    const bound = values.map(v => (v === undefined ? null : typeof v === 'boolean' ? Number(v) : v));
    try {
      return db.prepare(statement).run(...bound);
    } catch (error: any) {
      throw new Error(`${error.message} — ${statement.trim().slice(0, 120)}`);
    }
  };
  // Comme le plugin : `execute`, `run` et `executeSet` ouvrent leur propre transaction sauf `transaction = false`,
  // et leur échec annule la transaction en cours, même ouverte par l'appelant.
  // Pour `execute`, c'est encore à la demande : la mise à jour v53 pose `PRAGMA foreign_keys` avec le défaut.
  const withTransaction = <T>(transaction: boolean, work: () => T): T => {
    try {
      if (transaction) db.exec('BEGIN');
      const result = work();
      if (transaction) db.exec('COMMIT');
      return result;
    } finally {
      if (transaction && db.isTransaction) db.exec('ROLLBACK');
    }
  };
  const connection = {
    open: async () => {},
    execute: async (sql: string, transaction = executeOpensTransaction) => {
      withTransaction(transaction, () => db.exec(sql));
      return { changes: { changes: 0 } };
    },
    query: async (sql: string, values: unknown[] = []) => ({ values: db.prepare(sql).all(...values) }),
    run: async (sql: string, values: unknown[] = [], transaction = true) =>
      withTransaction(transaction, () => ({ changes: { changes: Number(run(sql, values).changes) } })),
    executeSet: async (set: Array<{ statement: string; values: unknown[] }>, transaction = true) =>
      withTransaction(transaction, () => {
        set.forEach(s => run(s.statement, s.values));
        return { changes: { changes: set.length } };
      }),
    getVersion: async () => ({ version: db.prepare('PRAGMA user_version').get().user_version as number }),
    beginTransaction: async () => db.exec('BEGIN'),
    commitTransaction: async () => db.exec('COMMIT'),
    rollbackTransaction: async () => db.exec('ROLLBACK'),
    isTransactionActive: async () => ({ result: db.isTransaction }),
    isTable: async (table: string) => ({
      result: !!db.prepare("SELECT 1 FROM sqlite_master WHERE type='table' AND name = ?").get(table)
    })
  };
  return { db, connection };
}
