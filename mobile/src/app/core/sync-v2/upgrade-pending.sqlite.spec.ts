import { TontineSessionRepository } from '../repositories/tontine-session.repository';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { COMMERCIAL, PHOTO, pendingPhone } from './testing/pending-v46';
import { SCHEMA_V46 } from './testing/schema-v46';
import { initialise } from './testing/upgraded-database';
import { SyncOutboxRepository } from './sync-outbox.repository';

/** Les saisies non envoyées d'un téléphone en production doivent toutes partir après la mise à jour. */
describe('Saisies en attente lors de la mise à jour depuis la production (v46)', () => {
  let mutations: any[];
  let media: any[];

  beforeEach(async () => {
    const phone = pendingPhone({ client: 7, distribution: 9, article: 3, session: 1, member: 4 });
    const { db, database } = await initialise('android', SCHEMA_V46 + phone);
    const outbox = new SyncOutboxRepository(database);
    mutations = (await outbox.fetchReadyBatch(COMMERCIAL, 50)).map(m => ({ ...m }));
    media = db.prepare('SELECT * FROM media_outbox').all();
  });

  afterEach(() => vi.restoreAllMocks());

  const of = (type: string, operation = 'CREATE') =>
    mutations.filter(m => m.aggregateType === type && m.operation === operation);

  it.each(['LOCALITY', 'CLIENT', 'ACCOUNT', 'ORDER', 'DISTRIBUTION', 'RECOVERY', 'TONTINE_MEMBER', 'TONTINE_COLLECTION'])(
    'met en file la saisie %s', type => expect(of(type)).toHaveLength(1));

  it('n’envoie pas le reliquat à part : le recouvrement le porte déjà', () => {
    expect(mutations.filter(m => m.aggregateType === 'RELIQUAT')).toEqual([]);
    expect(of('RECOVERY')[0].payload).toMatchObject({ amount: 50, reliquatGeneratedAmount: 100 });
  });

  it('garde la date réelle de l’encaissement', () => {
    expect(of('RECOVERY')[0].payload.operationDate).toBe('2026-12-30T09:00:00.000Z');
  });

  it('envoie les photos à part, sans mettre un chemin de fichier à la place de l’image', () => {
    const client = of('CLIENT')[0].payload;
    expect([client.cardPhoto, client.profilPhoto]).toEqual([undefined, undefined]);
    expect(media.map(m => m.localFilePath).sort()).toEqual([PHOTO.updated, PHOTO.card, PHOTO.profil].sort());
  });

  it('ne laisse aucune référence cassée, clés étrangères rétablies', async () => {
    const phone = pendingPhone({ client: 7, distribution: 9, article: 3, session: 1, member: 4 });
    // Le jeu d'essai ne crée pas la session à laquelle le membre est inscrit.
    const session = `INSERT INTO tontine_sessions (id, year) VALUES ('1', 2026);`;
    const { db } = await initialise('android', SCHEMA_V46 + phone + session);

    expect(db.prepare('PRAGMA foreign_key_check').all()).toEqual([]);
    expect(db.prepare('PRAGMA foreign_keys').get().foreign_keys).toBe(1);
  });

  it('retire de la file un encaissement supprimé avant d’être envoyé', async () => {
    const phone = pendingPhone({ client: 7, distribution: 9, article: 3, session: 1, member: 4 });
    const { database } = await initialise('android', SCHEMA_V46 + phone);
    const outbox = new SyncOutboxRepository(database);
    const uid = (await outbox.fetchReadyBatch(COMMERCIAL, 50)).find(m => m.aggregateType === 'RECOVERY')!.aggregateUid;

    await outbox.deleteUnsentCreate(uid);

    const types = (await outbox.fetchReadyBatch(COMMERCIAL, 50)).map(m => m.aggregateType);
    expect(types).not.toContain('RECOVERY');
    expect(types).toContain('DISTRIBUTION');
  });

  it('affiche la session annuelle même quand une session supplémentaire existe', async () => {
    const { database } = await initialise('android', SCHEMA_V46);
    await database.execute(`INSERT INTO tontine_sessions (id, year, name, kind) VALUES
      ('a-annuelle', 2099, 'Annuelle', 'ANNUAL'), ('z-extra', 2099, 'Supplémentaire', 'EXTRA')`);

    const session = await new TontineSessionRepository(database).getLatestSession();

    expect(session?.id).toBe('a-annuelle');
  });

  it('ne garde qu’une session quand la synchro et le chargement direct l’ont chacun enregistrée', async () => {
    const { database } = await initialise('android', SCHEMA_V46);
    await database.execute(`INSERT INTO tontine_sessions (id, serverId, year, name, kind, status) VALUES
      ('uid-7', 7, 2099, 'Rentrée', 'EXTRA', 'ACTIVE'), ('7', NULL, 2099, 'Rentrée', 'EXTRA', 'ACTIVE')`);
    await database.execute(`INSERT INTO tontine_members (id, tontineSessionId) VALUES ('m-ancien', '7')`);

    const sessions = await database.listTontineSessions();

    expect(sessions.filter(s => s.year === 2099).map(s => s.id)).toEqual(['uid-7']);
    const member = await database.query(`SELECT tontineSessionId FROM tontine_members WHERE id = 'm-ancien'`);
    expect(member.values?.[0].tontineSessionId).toBe('uid-7');

    await database.saveTontineSession({ id: 7, year: 2099, name: 'Rentrée', kind: 'EXTRA', status: 'CLOSED' });

    const after = await database.listTontineSessions();
    expect(after.filter(s => s.year === 2099).map(s => [s.id, s.status])).toEqual([['uid-7', 'CLOSED']]);
  });
});
