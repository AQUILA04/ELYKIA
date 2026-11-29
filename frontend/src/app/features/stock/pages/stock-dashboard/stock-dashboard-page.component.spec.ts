import { describe, expect, it } from 'vitest';
import { attentionItems, compactMoney, flowBars } from './stock-dashboard-page.component';
import { StockDashboard } from '../../services/stock-dashboard.service';

const dashboard = (over: Partial<StockDashboard['attention']> = {}): StockDashboard => ({
  agencyId: 1,
  agencyName: 'Lomé Centre',
  today: '2026-11-29',
  attention: {
    outOfStock: 0, reorder: 0, dormant: 0, quarantineUnits: 0, receptionsToValidate: 0, awaitedOrders: 0, nextOrders: [],
    pendingOrderedValue: 0, transfersInTransit: 0, transferUnitsInTransit: 0, openCounts: 0, adjustmentsToApprove: 0,
    adjustmentsValue: 0, previousMonthClosed: true, previousMonth: '2026-10', ...over,
  },
  location: { available: 0, reserved: 0, inTransit: 0, quarantine: 0, warehouseValue: 0, inTransitValue: 0 },
  periodFlow: { period: 'MONTH', from: '2026-11-01', to: '2026-11-29', entriesQty: 0, releasesQty: 0, entriesValue: 0, releasesValue: 0, movements: 0 },
  months: [],
  agencies: [],
});

describe('tableau de bord du stock', () => {
  it('ne signale rien quand tout est à jour', () => {
    expect(attentionItems(dashboard(), {}, {})).toEqual([]);
  });

  it('classe les ruptures avant les retours et la clôture', () => {
    const items = attentionItems(dashboard({ outOfStock: 4, reorder: 18, previousMonthClosed: false }), { BACKORDER: 2 }, { TO_INSPECT: 3 });
    expect(items.map((i) => i.title)).toEqual([
      '4 article(s) en rupture',
      '2 demande(s) en reliquat',
      '3 retour(s) à contrôler',
      'Clôture de octobre 2026 à faire',
    ]);
    expect(items[3].link).toBe('/stock/clotures');
  });

  it('rapporte les barres au plus grand mois', () => {
    expect(flowBars([{ month: '2026-10', entries: 50, releases: 100 }, { month: '2026-11', entries: 0, releases: 25 }])).toEqual([
      { month: '2026-10', entries: 50, releases: 100 },
      { month: '2026-11', entries: 0, releases: 25 },
    ]);
  });

  it('abrège les montants', () => {
    expect(compactMoney(73_200_000)).toMatch(/^73,2\sM F$/);
    expect(compactMoney(950)).toBe('950 F');
  });
});
