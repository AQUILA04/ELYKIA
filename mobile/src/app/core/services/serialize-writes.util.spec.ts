import { describe, expect, it } from 'vitest';
import { serializeWrites } from './serialize-writes.util';

describe('serializeWrites', () => {
  it('n’ouvre jamais deux écritures à la fois, et continue après un échec', async () => {
    let open = 0;
    const done: string[] = [];
    const write = async (label: string) => {
      expect(open).toBe(0);
      open++;
      await new Promise(resolve => setTimeout(resolve, 5));
      open--;
      if (label === 'refus') {
        throw new Error(label);
      }
      done.push(label);
    };
    const db = serializeWrites({ run: write, execute: write, executeSet: write } as any) as any;

    const results = await Promise.allSettled([db.run('a'), db.executeSet('refus'), db.execute('b')]);

    expect(results.map(r => r.status)).toEqual(['fulfilled', 'rejected', 'fulfilled']);
    expect(done).toEqual(['a', 'b']);
  });
});
