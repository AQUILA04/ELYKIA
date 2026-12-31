/**
 * Connexion SQLite réelle (module `node:sqlite`) au contrat de `SQLiteDBConnection`,
 * pour exécuter les schémas et les écritures de l'application hors téléphone.
 */
export function openNodeSqlite() {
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
  const connection = {
    open: async () => {},
    execute: async (sql: string) => {
      db.exec(sql);
      return { changes: { changes: 0 } };
    },
    query: async (sql: string, values: unknown[] = []) => ({ values: db.prepare(sql).all(...values) }),
    run: async (sql: string, values: unknown[] = []) => ({ changes: { changes: Number(run(sql, values).changes) } }),
    executeSet: async (set: Array<{ statement: string; values: unknown[] }>) => {
      db.exec('BEGIN');
      try {
        set.forEach(s => run(s.statement, s.values));
        db.exec('COMMIT');
      } catch (error) {
        db.exec('ROLLBACK');
        throw error;
      }
      return { changes: { changes: set.length } };
    },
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
