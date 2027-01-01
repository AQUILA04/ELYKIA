import { SQLiteDBConnection } from '@capacitor-community/sqlite';

/**
 * Chaque écriture ouvre sa propre transaction : deux écritures lancées en même temps échouent
 * (« cannot start a transaction within a transaction »), surtout dans le navigateur.
 * Elles passent ici l'une après l'autre.
 */
export function serializeWrites(connection: SQLiteDBConnection): SQLiteDBConnection {
  let queue: Promise<unknown> = Promise.resolve();
  const target = connection as any;
  for (const name of ['run', 'execute', 'executeSet']) {
    const write = target[name]?.bind(connection);
    if (!write) {
      continue;
    }
    target[name] = (...args: unknown[]) => {
      const result = queue.then(() => write(...args));
      queue = result.catch(() => undefined);
      return result;
    };
  }
  return connection;
}
