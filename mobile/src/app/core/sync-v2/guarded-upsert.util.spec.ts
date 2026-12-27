import { describe, expect, it } from 'vitest';
import { buildFieldLevelMergeUpdate, buildGuardedUpsert } from './guarded-upsert.util';

describe('guarded-upsert.util (Sync Engine v2)', () => {
  it('builds ON CONFLICT DO UPDATE with strict syncState=SYNCED and monotonic serverSeq guard', () => {
    const stmt = buildGuardedUpsert({
      table: 'clients',
      pkColumn: 'id',
      columns: ['id', 'firstname', 'phone', 'serverSeq', 'syncState', 'deletedAt'],
      values: ['uid-1', 'Kofi', '90001122', 42, 'SYNCED', null]
    });

    expect(stmt.statement).toContain('INSERT INTO clients (id, firstname, phone, serverSeq, syncState, deletedAt)');
    expect(stmt.statement).toContain('ON CONFLICT(id) DO UPDATE SET');
    expect(stmt.statement).not.toContain('INSERT OR REPLACE');
    expect(stmt.statement).toContain(`WHERE COALESCE(clients.syncState, 'SYNCED') = 'SYNCED'`);
    expect(stmt.statement).toContain('excluded.serverSeq >= COALESCE(clients.serverSeq, 0)');
    expect(stmt.values).toEqual(['uid-1', 'Kofi', '90001122', 42, 'SYNCED', null]);
  });

  it('field-level merge NEVER overwrites locally modified dirtyFields while applying non-dirty server fields', () => {
    const stmt = buildFieldLevelMergeUpdate(
      'clients',
      'uid-client-1',
      {
        phone: '90999999',
        address: 'Adresse Serveur',
        quarter: 'Tokoin'
      },
      ['address'],
      55,
      'id'
    );

    expect(stmt).not.toBeNull();
    expect(stmt!.statement).toContain('UPDATE clients SET');
    expect(stmt!.statement).toContain('phone = ?');
    expect(stmt!.statement).toContain('quarter = ?');
    // Le champ local 'address' présent dans dirtyFields NE DOIT JAMAIS être écrasé !
    expect(stmt!.statement).not.toContain('address = ?');
    expect(stmt!.statement).toContain('serverSeq = MAX(COALESCE(serverSeq, 0), ?)');
    expect(stmt!.values).toEqual(['90999999', 'Tokoin', 55, 'uid-client-1']);
  });

  it('returns null when every incoming field is locally dirty', () => {
    const stmt = buildFieldLevelMergeUpdate(
      'clients',
      'uid-client-1',
      { address: 'Adresse Serveur' },
      ['address'],
      55,
      'id'
    );
    expect(stmt).toBeNull();
  });
});
