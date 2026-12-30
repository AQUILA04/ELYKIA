/// <reference path="./sqljs.d.ts" />
// SQLite réel en mémoire (build asm de sql.js, sans wasm ni système de fichiers) pour les tests
// qui doivent exécuter les requêtes du téléphone, pas seulement vérifier leur texte.
import initSqlJs from 'sql.js/dist/sql-asm.js';

export interface SqlJsDatabase {
  execute(sql: string, values?: unknown[]): Promise<void>;
  query(sql: string, values?: unknown[]): Promise<{ values: any[] }>;
  executeSet(set: Array<{ statement: string; values?: unknown[] }>): Promise<void>;
  script(sql: string): void;
}

export async function createSqlJsDatabase(): Promise<SqlJsDatabase> {
  const SQL = await (initSqlJs as any)();
  const db = new SQL.Database();
  const run = (sql: string, values: unknown[] = []) => {
    db.run(sql, values.map(value => (value === undefined ? null : value)));
  };
  return {
    execute: async (sql, values) => run(sql, values),
    executeSet: async set => set.forEach(item => run(item.statement, item.values)),
    query: async (sql, values = []) => {
      const statement = db.prepare(sql);
      statement.bind(values);
      const rows: any[] = [];
      while (statement.step()) {
        rows.push(statement.getAsObject());
      }
      statement.free();
      return { values: rows };
    },
    script: sql => db.exec(sql),
  };
}
