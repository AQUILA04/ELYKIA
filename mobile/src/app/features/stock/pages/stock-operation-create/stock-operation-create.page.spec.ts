import { of, throwError } from 'rxjs';
import { StockOperationCreatePage } from './stock-operation-create.page';

describe('StockOperationCreatePage — demande de stock tontine', () => {
  const api = { createTontineRequest: vi.fn() };
  const toast = { create: vi.fn().mockResolvedValue({ present: vi.fn() }) };

  function page(): StockOperationCreatePage {
    const component = new StockOperationCreatePage(
      {} as any, { navigate: vi.fn() } as any, api as any, {} as any, {} as any, toast as any
    );
    component.context = 'TONTINE';
    component.lineItems = [{ article: { id: '7' } as any, quantity: 2 }];
    return component;
  }

  const sentKey = (call: number): string => api.createTontineRequest.mock.calls[call][0].clientRequestId;

  beforeEach(() => api.createTontineRequest.mockReset());

  it('renvoie la même clé après une erreur réseau', () => {
    api.createTontineRequest.mockReturnValue(throwError(() => new Error('réseau')));
    const component = page();

    component.onSubmit();
    component.onSubmit();

    expect(sentKey(0)).toBeTruthy();
    expect(sentKey(1)).toBe(sentKey(0));
  });

  it('change de clé quand la saisie change ou après un succès', async () => {
    api.createTontineRequest.mockReturnValueOnce(throwError(() => new Error('réseau')));
    api.createTontineRequest.mockReturnValue(of({}));
    const component = page();

    component.onSubmit();
    await Promise.resolve();
    component.lineItems[0].quantity = 3;
    component.onSubmit();
    await Promise.resolve();
    component.isSubmitting = false;
    component.onSubmit();

    expect(sentKey(1)).not.toBe(sentKey(0));
    expect(sentKey(2)).not.toBe(sentKey(1));
  });
});
