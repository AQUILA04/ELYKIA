import { convertToParamMap } from '@angular/router';
import { describe, expect, it, vi } from 'vitest';
import { readIntParam, writeListState } from './stock-url-state';

function routeWith(params: Record<string, string>): any {
  return { snapshot: { queryParamMap: convertToParamMap(params) } };
}

describe('stock-url-state', () => {
  it('lit la page et la taille depuis l’URL, avec repli sur les valeurs invalides', () => {
    const route = routeWith({ page: '3', size: 'abc', status: 'DRAFT' });
    expect(readIntParam(route, 'page', 0)).toBe(3);
    expect(readIntParam(route, 'size', 20)).toBe(20);
    expect(readIntParam(route, 'missing', 7)).toBe(7);
    expect(readIntParam(routeWith({ page: '-2' }), 'page', 0)).toBe(0);
  });

  it('retire les filtres vides de l’URL sans empiler l’historique', () => {
    const router = { navigate: vi.fn() } as any;
    const route = routeWith({});
    writeListState(router, route, { status: '', page: 2, size: null, q: undefined });
    expect(router.navigate).toHaveBeenCalledWith([], {
      relativeTo: route,
      queryParams: { status: null, page: 2, size: null, q: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  });
});
