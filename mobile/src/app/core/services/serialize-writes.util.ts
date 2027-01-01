import { SQLiteDBConnection } from '@capacitor-community/sqlite';

/**
 * Chaque écriture ouvre sa propre transaction : deux écritures lancées en même temps échouent
 * (« cannot start a transaction within a transaction »), surtout dans le navigateur.
 * Elles passent ici l'une après l'autre.
 */
type Exclusive = <T>(work: (writes: SQLiteDBConnection) => Promise<T>) => Promise<T>;

const exclusives = new WeakMap<SQLiteDBConnection, Exclusive>();

export function serializeWrites(connection: SQLiteDBConnection): SQLiteDBConnection {
  let queue: Promise<unknown> = Promise.resolve();
  const enqueue = <T>(job: () => Promise<T>): Promise<T> => {
    const result = queue.then(job);
    queue = result.catch(() => undefined);
    return result;
  };
  const target = connection as any;
  const direct: any = {};
  for (const name of ['run', 'execute', 'executeSet']) {
    const write = target[name]?.bind(connection);
    if (!write) {
      continue;
    }
    direct[name] = write;
    target[name] = (...args: unknown[]) => enqueue(() => write(...args));
  }
  exclusives.set(connection, work => enqueue(() => work(direct)));
  return connection;
}

/**
 * Réserve la file d'écriture pendant toute une transaction : une écriture venue d'ailleurs échouerait
 * (« déjà en transaction ») et son échec annulerait la transaction en cours.
 * Dans `work`, écrire avec `writes` (jamais avec la connexion, qui attendrait la fin de `work`).
 */
export function writeExclusively<T>(
  connection: SQLiteDBConnection,
  work: (writes: SQLiteDBConnection) => Promise<T>
): Promise<T> {
  const exclusive = exclusives.get(connection);
  return exclusive ? exclusive(work) : work(connection);
}
