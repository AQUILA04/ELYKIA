import { RmLocalStore } from './rm-local-store.service';
import { resetRmDataRestoredListeners } from './rm-data-restored';

describe('RmLocalStore', () => {
  const storageData = new Map<string, unknown>();

  function row(payload: string): { payload: string } {
    return { payload };
  }

  function create(db: {
    query: jasmine.Spy;
    execute: jasmine.Spy;
    executeSet: jasmine.Spy;
  }): RmLocalStore {
    const storage = {
      create: () => Promise.resolve(),
      get: (key: string) => Promise.resolve(storageData.get(key) ?? null),
      remove: (key: string) => {
        storageData.delete(key);
        return Promise.resolve();
      }
    };
    return new RmLocalStore(
      {
        initializeDatabaseOnce: () => Promise.resolve(),
        query: db.query,
        execute: db.execute,
        executeSet: db.executeSet
      } as any,
      storage as any
    );
  }

  beforeEach(() => {
    storageData.clear();
    resetRmDataRestoredListeners();
  });

  afterEach(() => {
    resetRmDataRestoredListeners();
  });

  it('recopie une file Ionic Storage vide en base puis retire la clé', async () => {
    storageData.set('rm_close_ops', [{ localId: 'a', isSync: false, syncErrorId: 'err-1' }]);
    let saved: Array<{ localId: string }> = [];
    const execute = jasmine.createSpy('execute').and.resolveTo(undefined);
    const executeSet = jasmine.createSpy('executeSet').and.callFake((statements: Array<{ statement: string; values: unknown[] }>) => {
      saved = statements
        .filter(statement => statement.statement.includes('INSERT INTO rm_offline_ops'))
        .map(statement => JSON.parse(String(statement.values[2])));
      return Promise.resolve();
    });
    const query = jasmine.createSpy('query').and.callFake((sql: string) => {
      if (sql.includes('COUNT')) {
        return Promise.resolve({ values: [{ count: 0 }] });
      }
      return Promise.resolve({ values: saved.map(op => ({ payload: JSON.stringify(op) })) });
    });
    const store = create({ query, execute, executeSet });

    const ops = await store.loadOps<{ localId: string }>('rm_close_ops');

    expect(executeSet).toHaveBeenCalled();
    const statements = executeSet.calls.mostRecent().args[0] as Array<{ statement: string; values: unknown[] }>;
    expect(statements[0].statement).toContain('DELETE FROM rm_offline_ops');
    const inserted = statements.find(item => item.statement.includes('INSERT INTO rm_offline_ops'));
    expect(inserted).toBeTruthy();
    expect(inserted!.values[1]).toBe('a');
    expect(inserted!.values[4]).toBe('err-1');
    expect(execute).not.toHaveBeenCalled();
    expect(storageData.has('rm_close_ops')).toBeFalse();
    expect(ops[0].localId).toBe('a');
  });

  it('lit le pack SQLite sans repasser par Ionic Storage', async () => {
    storageData.set('rm_offline_pack', { stale: true });
    const query = jasmine.createSpy('query').and.resolveTo({
      values: [row(JSON.stringify({ planId: 4 }))]
    });
    const store = create({
      query,
      execute: jasmine.createSpy('execute').and.resolveTo(undefined),
      executeSet: jasmine.createSpy('executeSet').and.resolveTo(undefined)
    });

    const payload = await store.loadScope('rm_offline_pack');

    expect(payload).toContain('"planId":4');
    expect(storageData.has('rm_offline_pack')).toBeTrue();
  });

  it('réécrit une file dans un seul executeSet, DELETE puis INSERT', async () => {
    const execute = jasmine.createSpy('execute').and.resolveTo(undefined);
    const executeSet = jasmine.createSpy('executeSet').and.resolveTo(undefined);
    const store = create({
      query: jasmine.createSpy('query').and.resolveTo({ values: [] }),
      execute,
      executeSet
    });

    await store.saveOps('rm_tontine_field_controls', [
      { localId: 'tfc-1', isSync: false },
      { localId: 'tfc-2', isSync: true, syncErrorId: null }
    ]);

    expect(execute).not.toHaveBeenCalled();
    const statements = executeSet.calls.mostRecent().args[0] as Array<{ statement: string; values: unknown[] }>;
    expect(statements.length).toBe(3);
    expect(statements[0].statement).toContain('DELETE FROM rm_offline_ops');
    expect(statements[0].values).toEqual(['rm_tontine_field_controls']);
    expect(statements[1].values[1]).toBe('tfc-1');
    expect(statements[2].values[1]).toBe('tfc-2');
  });

  it('sérialise deux réécritures concurrentes de la même file', async () => {
    let inFlight = 0;
    let maxInFlight = 0;
    const executeSet = jasmine.createSpy('executeSet').and.callFake(async () => {
      inFlight += 1;
      maxInFlight = Math.max(maxInFlight, inFlight);
      await new Promise(resolve => setTimeout(resolve, 20));
      inFlight -= 1;
    });
    const store = create({
      query: jasmine.createSpy('query').and.resolveTo({ values: [] }),
      execute: jasmine.createSpy('execute').and.resolveTo(undefined),
      executeSet
    });

    await Promise.all([
      store.saveOps('rm_tontine_field_controls', [{ localId: 'a', isSync: false }]),
      store.saveOps('rm_tontine_field_controls', [{ localId: 'b', isSync: false }])
    ]);

    expect(maxInFlight).toBe(1);
    expect(executeSet).toHaveBeenCalledTimes(2);
  });
});
