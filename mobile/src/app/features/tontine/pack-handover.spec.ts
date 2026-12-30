import { describe, expect, it } from 'vitest';
import { packHandover, packReceiptLines } from './pack-handover';

const prices = [{ id: 7, packPrice: 30000, discountAmount: 2000 }];
const pack = (dailyStake: number) => [{ packUid: '7', packServerId: 7, name: 'Fête', dailyStake }];

describe('packHandover', () => {
  it('returns no cash under a stake of 200: everything goes to the client account', () => {
    const result = packHandover(35000, 30000, pack(100), prices);

    expect(result).toEqual({ cash: 0, toAccount: 5000, savings: 2000 });
    expect(packReceiptLines(result).join()).not.toContain('Especes');
  });

  it('returns in cash only what exceeds the pack price from a stake of 200', () => {
    expect(packHandover(35000, 28000, pack(200), prices)).toEqual({ cash: 5000, toAccount: 2000, savings: 2000 });
  });

  it('gives nothing in free formula or without the pack price', () => {
    expect(packHandover(35000, 30000, [], prices)).toBeNull();
    expect(packHandover(35000, 30000, pack(200), [])).toBeNull();
  });
});
