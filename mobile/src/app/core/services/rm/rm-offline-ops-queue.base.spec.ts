import { RmOfflineOpBase, RmOfflineOpsQueueStore } from './rm-offline-ops-queue.base';
import { RmLocalStore } from './rm-local-store.service';

interface TestOp extends RmOfflineOpBase {
  reference: string;
}

function makeStore(initial: TestOp[], saveDelayMs = 0) {
  let saved: TestOp[] = initial;
  const store = {
    watchRestore: () => undefined,
    loadOps: vi.fn().mockImplementation(async () => saved),
    saveOps: vi.fn().mockImplementation(async (_key: string, ops: TestOp[]) => {
      if (saveDelayMs > 0) {
        await new Promise(resolve => setTimeout(resolve, saveDelayMs));
      }
      saved = ops;
    }),
  };
  return { store: store as unknown as RmLocalStore, spies: store, read: () => saved };
}

describe('RmOfflineOpsQueueStore.clearAll', () => {
  const op = (localId: string, isSync: boolean): TestOp => ({ localId, reference: localId, isSync });
  const build = (store: RmLocalStore) =>
    new RmOfflineOpsQueueStore<TestOp>(store, 'rm_test', (x, y) => x.reference === y.reference);

  it('never removes operations that are not synchronized yet', async () => {
    const { store, read } = makeStore([op('a', false), op('b', true), op('c', false)]);
    const queue = build(store);

    await queue.clearAll();

    expect(read().map(o => o.localId)).toEqual(['a', 'c']);
    expect(queue.pendingCount()).toBe(2);
  });

  it('removes only synchronized operations when everything is sent', async () => {
    const { store, read } = makeStore([op('a', true), op('b', true)]);

    await build(store).clearAll();

    expect(read()).toEqual([]);
  });

  it('does not rewrite SQLite when there is nothing to remove', async () => {
    const { store, spies } = makeStore([op('a', false)]);

    await build(store).clearAll();

    expect(spies.saveOps).not.toHaveBeenCalled();
  });
});

describe('RmOfflineOpsQueueStore écritures concurrentes', () => {
  const op = (localId: string, isSync: boolean): TestOp => ({ localId, reference: localId, isSync });
  const build = (store: RmLocalStore) =>
    new RmOfflineOpsQueueStore<TestOp>(store, 'rm_test', (x, y) => x.reference === y.reference);

  it('garde les deux saisies quand deux ajouts se croisent', async () => {
    const { store, read } = makeStore([], 15);
    const queue = build(store);

    await Promise.all([queue.upsert(op('a', false)), queue.upsert(op('b', false))]);

    expect(read().map(item => item.localId).sort()).toEqual(['a', 'b']);
  });

  it('garde les deux statuts quand deux envois se terminent ensemble', async () => {
    const { store } = makeStore([op('a', false), op('b', false)], 15);
    const queue = build(store);

    await Promise.all([queue.markSynced('a'), queue.markSynced('b')]);

    expect((await queue.listAll()).every(item => item.isSync)).toBe(true);
  });
});
