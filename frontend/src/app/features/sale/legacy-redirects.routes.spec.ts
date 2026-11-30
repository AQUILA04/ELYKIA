import { describe, expect, it } from 'vitest';
import { CREDIT_REDIRECT_ROUTES, ORDER_REDIRECT_ROUTES } from './legacy-redirects.routes';
import { toElyPage } from './sale-operations.service';

describe('legacy redirects', () => {
  const target = (routes: typeof CREDIT_REDIRECT_ROUTES, path: string) =>
    routes.find((route) => route.path === path)?.redirectTo;

  it('sends every former credit screen to its sales replacement', () => {
    expect(target(CREDIT_REDIRECT_ROUTES, 'list')).toBe('/sales/list');
    expect(target(CREDIT_REDIRECT_ROUTES, 'add')).toBe('/sales/new');
    expect(target(CREDIT_REDIRECT_ROUTES, 'details/:id')).toBe('/sales/:id');
    expect(target(CREDIT_REDIRECT_ROUTES, 'echeance')).toBe('/sales/closing');
    expect(target(CREDIT_REDIRECT_ROUTES, 'recouvrements')).toBe('/sales/recoveries');
    expect(target(CREDIT_REDIRECT_ROUTES, 'articles-vendus')).toBe('/sales/sold-articles');
    expect(target(CREDIT_REDIRECT_ROUTES, 'transferts-commerciaux')).toBe('/sales/transfers');
    expect(target(CREDIT_REDIRECT_ROUTES, 'ancien-portefeuille')).toBe('/sales/former-portfolio');
    expect(target(CREDIT_REDIRECT_ROUTES, 'annulation')).toBe('/sales/bulk-cancel');
    expect(target(CREDIT_REDIRECT_ROUTES, '**')).toBe('/sales/list');
  });

  it('sends former order screens to the sales orders page', () => {
    expect(target(ORDER_REDIRECT_ROUTES, 'dashboard')).toBe('/sales/orders');
    expect(target(ORDER_REDIRECT_ROUTES, 'online')).toBe('/sales/orders?source=CUSTOMER_SPACE');
  });

  it('converts a Spring page into the shared page model', () => {
    const page = toElyPage({ content: [1, 2], totalElements: 12, totalPages: 6, number: 1, size: 2 });
    expect(page.content).toEqual([1, 2]);
    expect(page.page).toEqual({ size: 2, number: 1, totalElements: 12, totalPages: 6 });
    expect(toElyPage(null, 10).page.size).toBe(10);
  });
});
