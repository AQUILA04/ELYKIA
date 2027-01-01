import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { initialise } from '../sync-v2/testing/upgraded-database';
import { DatabaseService } from './database.service';
import { RestoreValidator } from './restore-validator.service';

/** Restauration d'une sauvegarde, sur un SQLite réel et avec les transactions du plugin. */
describe('Restauration d’une sauvegarde', () => {
  /** Valeurs que l'analyseur de la sauvegarde ne doit ni couper ni avaler. */
  const NAMES = ['Apostrophe d\'Ama', 'chemin C:\\', 'note /* à revoir', 'a;\n-- pas un commentaire', 'b'];

  let db: any;
  let database: DatabaseService;
  let backup: string;

  const rows = () => ({
    articles: db.prepare('SELECT id, name FROM articles ORDER BY id').all(),
    stock: db.prepare('SELECT id, articleId FROM commercial_stock_items ORDER BY id').all()
  });
  const expectConnectionClean = () => {
    expect(db.isTransaction).toBe(false);
    expect(db.prepare('PRAGMA foreign_keys').get().foreign_keys).toBe(1);
  };

  beforeEach(async () => {
    ({ db, database } = await initialise('android', undefined, { executeOpensTransaction: true }));
    Object.assign(database as any, {
      restoreValidator: new RestoreValidator(),
      snapshotBeforeRestore: async () => {}
    });
    const insert = db.prepare('INSERT INTO articles (id, name) VALUES (?, ?)');
    NAMES.forEach((name, i) => insert.run(`a${i}`, name));
    // Référence `articles` : la restauration doit bien couper les clés étrangères pour vider le parent.
    db.exec(`INSERT INTO commercial_stock_items (id, articleId, commercialUsername, quantityRemaining) VALUES ('1', 'a0', 'comm1', 2)`);
    backup = await database.exportDatabase();
  });

  afterEach(() => vi.restoreAllMocks());

  /** La base a changé depuis la sauvegarde. */
  const changeSinceBackup = () => db.exec(`UPDATE articles SET name = 'modifié';
    INSERT INTO articles (id, name) VALUES ('z', 'ajouté');
    DELETE FROM commercial_stock_items`);

  it('rétablit le contenu de la sauvegarde', async () => {
    const saved = rows();
    changeSinceBackup();

    const result = await database.restoreFromSql(backup);

    expect(result.errors).toEqual([]);
    expect(result.success).toBe(true);
    expect(rows()).toEqual(saved);
    expectConnectionClean();
  });

  it.each([
    ['une instruction invalide', `INSERT INTO table_absente (id) VALUES (1);`],
    ['une ligne rejetée, donc un compte inférieur à l’attendu', `INSERT INTO articles (id, name) VALUES ('a1', 'doublon');`]
  ])('ne change rien après %s', async (_, statement) => {
    changeSinceBackup();
    const current = rows();

    const result = await database.restoreFromSql(`${backup}\n${statement}\n`);

    expect(result.success).toBe(false);
    expect(rows()).toEqual(current);
    expectConnectionClean();
  });

  it('fait attendre les écritures venues d’ailleurs, sans qu’elles annulent la restauration', async () => {
    const saved = rows();
    changeSinceBackup();

    const restore = database.restoreFromSql(backup);
    let other: Promise<unknown> | undefined;
    const connection = (database as any).db;
    const begin = connection.beginTransaction;
    connection.beginTransaction = async () => {
      await begin();
      other = connection.run(`INSERT INTO articles (id, name) VALUES ('pendant', 'saisie')`);
    };

    expect((await restore).success).toBe(true);
    await other;
    expect(rows().stock).toEqual(saved.stock);
    expect(rows().articles).toEqual([...saved.articles, { id: 'pendant', name: 'saisie' }]);
  });

  const pendingOp = () => db.exec(`INSERT INTO rm_offline_ops (queue_key, local_id, payload, is_sync, position)
    VALUES ('q', 'l1', '{}', 0, 0)`);

  it('garde les saisies RM non envoyées, absentes de la sauvegarde', async () => {
    pendingOp();

    const result = await database.restoreFromSql(`${backup}\nDELETE FROM rm_offline_ops;\n`);

    expect(result.success).toBe(true);
    expect(db.prepare('SELECT local_id FROM rm_offline_ops').all().map((r: any) => r.local_id)).toEqual(['l1']);
  });

  it('ne change rien si les saisies RM non envoyées ne peuvent pas être replacées', async () => {
    pendingOp();
    changeSinceBackup();
    const current = rows();
    db.exec(`CREATE TRIGGER refuse_rm BEFORE INSERT ON rm_offline_ops BEGIN SELECT RAISE(ABORT, 'disque plein'); END`);

    const result = await database.restoreFromSql(`${backup}\nDELETE FROM rm_offline_ops;\n`);

    expect(result.success).toBe(false);
    expect(rows()).toEqual(current);
    expect(db.prepare('SELECT COUNT(*) AS n FROM rm_offline_ops').get().n).toBe(1);
    expectConnectionClean();
  });
});
