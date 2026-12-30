import { of, throwError } from 'rxjs';
import { TontinePriceGridService } from './tontine-price-grid.service';

describe('TontinePriceGridService', () => {
  function create(options?: { payload?: unknown; fail?: boolean; localCount?: number }) {
    const http = {
      get: vi.fn().mockReturnValue(
        options?.fail ? throwError(() => new Error('offline')) : of(options?.payload ?? [])
      )
    };
    const databaseService = {
      query: vi.fn().mockImplementation(async (sql: string) => {
        if (sql.includes('COUNT(*)')) {
          return { values: [{ total: options?.localCount ?? 0 }] };
        }
        return { values: [] };
      }),
      execute: vi.fn().mockResolvedValue(undefined),
      executeSet: vi.fn().mockResolvedValue(undefined)
    };
    const service = new TontinePriceGridService(http as any, databaseService as any);
    return { service, databaseService };
  }

  it('stores a raw pricing array from the agency grid', async () => {
    const { service, databaseService } = create({
      payload: [{ articleId: 7, unitPrice: 1500 }]
    });

    await expect(service.refreshFromServerIfOnline()).resolves.toBe('fresh');
    expect(databaseService.executeSet).toHaveBeenCalledWith([
      { statement: 'DELETE FROM tontine_article_prices', values: [] },
      {
        statement: expect.stringContaining('INSERT INTO tontine_article_prices'),
        values: [7, null, 1500, null, null, null]
      }
    ]);
  });

  it('keeps the last local grid when the network fails', async () => {
    const { service, databaseService } = create({ fail: true, localCount: 2 });

    await expect(service.refreshFromServerIfOnline()).resolves.toBe('cached');
    expect(databaseService.executeSet).not.toHaveBeenCalled();
  });

  it('throws when the grid is unreadable and no local copy exists', async () => {
    const { service, databaseService } = create({
      payload: { status: 'OK', data: { content: [] } },
      localCount: 0
    });

    await expect(service.refreshFromServerIfOnline()).rejects.toThrow('illisible');
    expect(databaseService.executeSet).not.toHaveBeenCalled();
  });

  it('finds the grid price of an article known locally by its sync_uid', async () => {
    const { service, databaseService } = create();
    databaseService.query.mockImplementation(async (sql: string) =>
      sql.includes('FROM articles')
        ? { values: [{ serverId: 7 }] }
        : { values: [{ articleId: 7, unitPrice: 1500 }] });

    await expect(service.unitPriceFor('0f8b2c1e-aaaa-bbbb-cccc-1234567890ab')).resolves.toBe(1500);
    expect(databaseService.query).toHaveBeenLastCalledWith(expect.stringContaining('tontine_article_prices'), [7]);
  });
});
