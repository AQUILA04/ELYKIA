import { afterEach, describe, expect, it, vi } from 'vitest';
import { SCHEMA_V46 } from './testing/schema-v46';
import { SERVER_SAMPLES, serverRecord, SYNCED_TYPES } from './testing/server-records';
import { initialise } from './testing/upgraded-database';

/**
 * Chaque type envoyé par le serveur est enregistré dans un SQLite réel, sur le schéma construit
 * par l'application : installation neuve, puis mise à jour du téléphone en production (v46).
 */
const schemas = [
  { name: 'installation neuve', open: () => initialise('web') },
  { name: 'mise à jour depuis la production (v46)', open: () => initialise('android', SCHEMA_V46) }
];

describe.each(schemas)('Delta serveur sur SQLite réel — $name', ({ open }) => {
  afterEach(() => vi.restoreAllMocks());

  describe.each([false, true])('champs facultatifs absents : %s', sparse => {
    it.each(SYNCED_TYPES)('enregistre %s, puis le remet à jour', async type => {
      const { db, applier } = await open();
      const sample = SERVER_SAMPLES[type];
      const record = serverRecord(type, 1, sparse);

      // Les parents arrivent avant, comme sur le téléphone (clés étrangères actives).
      const parents = SYNCED_TYPES.slice(0, SYNCED_TYPES.indexOf(type)).map(t => serverRecord(t, 1));
      await applier.applyPageAtomically(parents, [], null, 'comm1');
      await applier.applyPageAtomically([record], [], null, 'comm1');
      await applier.applyPageAtomically([serverRecord(type, 2, sparse)], [], null, 'comm1');

      expect(db.prepare(`SELECT COUNT(*) AS n FROM ${sample.table}`).get().n).toBe(1);
      if (sample.children) {
        const { table, parentColumn } = sample.children;
        expect(db.prepare(`SELECT COUNT(*) AS n FROM ${table} WHERE ${parentColumn} = ?`).get(record.uid).n).toBe(1);
      }
    });
  });

  it('enregistre tous les types dans le même lot, puis les supprime', async () => {
    const { db, applier } = await open();
    const records = SYNCED_TYPES.map(type => serverRecord(type, 1));

    await applier.applyPageAtomically(records, [], null, 'comm1');
    // Suppressions dans l'ordre d'envoi du serveur : parents d'abord.
    await applier.applyPageAtomically(
      [],
      records.map(r => ({ entityType: r.entityType, uid: r.uid, serverSeq: 2 }) as any),
      null,
      'comm1'
    );

    const remaining = SYNCED_TYPES.flatMap(type => [SERVER_SAMPLES[type].table, SERVER_SAMPLES[type].children?.table])
      .filter((table): table is string => !!table)
      .filter(table => db.prepare(`SELECT COUNT(*) AS n FROM ${table}`).get().n > 0);
    expect(remaining).toEqual([]);
  });
});

describe('Mise à jour du téléphone en production (v46)', () => {
  afterEach(() => vi.restoreAllMocks());

  it('aboutit au même schéma qu’une installation neuve, sans table ni colonne manquante', async () => {
    const columns = (db: any): string[] => db
      .prepare("SELECT m.name AS t, p.name AS c FROM sqlite_master m, pragma_table_info(m.name) p WHERE m.type = 'table'")
      .all()
      .map((row: any) => `${row.t}.${row.c}`);

    const fresh = await initialise('web');
    const upgraded = await initialise('android', SCHEMA_V46);
    const present = new Set(columns(upgraded.db));

    expect(columns(fresh.db).filter(column => !present.has(column)).sort()).toEqual([]);
  });
});

