import {
  deliveredFilters,
  deliveriesOfDay,
  openOrderFilters,
  openOrdersOfDay
} from './tontine-report-filters.util';

describe('tontine-report-filters.util', () => {
  const rows = [
    // Commande passée aujourd'hui, pas encore remise.
    { id: 'o1', status: 'PENDING', requestDate: '2026-12-02T08:00:00.000Z', deliveryDate: '2026-12-02T08:00:00.000Z' },
    { id: 'o2', status: 'VALIDATED', requestDate: '2026-12-02T09:00:00.000Z', deliveryDate: '2026-12-02T09:00:00.000Z' },
    // Commande de lundi remise aujourd'hui : livraison d'aujourd'hui, pas commande d'aujourd'hui.
    { id: 'd1', status: 'DELIVERED', requestDate: '2026-11-30T08:00:00.000Z', deliveryDate: '2026-12-02T10:00:00.000Z' },
    // Livraison directe d'aujourd'hui.
    { id: 'd2', status: 'DELIVERED', requestDate: '2026-12-02T11:00:00.000Z', deliveryDate: '2026-12-02T11:00:00.000Z' },
    // Commande d'aujourd'hui remise demain : hors du rapport d'aujourd'hui côté livraisons.
    { id: 'd3', status: 'DELIVERED', requestDate: '2026-12-02T12:00:00.000Z', deliveryDate: '2026-12-03T09:00:00.000Z' },
    { id: 'c1', status: 'CANCELLED', requestDate: '2026-12-02T12:00:00.000Z', deliveryDate: '2026-12-02T12:00:00.000Z' }
  ];

  it('counts an order as an order only while it is not delivered', () => {
    expect(openOrdersOfDay(rows, '2026-12-02').map(r => r.id)).toEqual(['o1', 'o2']);
  });

  it('counts a delivery on the day of the handover, not the day of the order', () => {
    expect(deliveriesOfDay(rows, '2026-12-02').map(r => r.id)).toEqual(['d1', 'd2']);
    expect(deliveriesOfDay(rows, '2026-12-03').map(r => r.id)).toEqual(['d3']);
    expect(deliveriesOfDay(rows, '2026-11-30')).toEqual([]);
  });

  it('never counts a cancelled order', () => {
    expect(openOrdersOfDay(rows, '2026-12-02').some(r => r.id === 'c1')).toBeFalse();
    expect(deliveriesOfDay(rows, '2026-12-02').some(r => r.id === 'c1')).toBeFalse();
  });

  it('builds SQL filters on the handover date for deliveries and on the order date for orders', () => {
    const day = { startDate: '2026-12-02', endDate: '2026-12-02' };

    const delivered = deliveredFilters(day);
    expect(delivered.status).toBe('DELIVERED');
    expect(delivered.dateFilter).toEqual({ ...day, dateColumn: 'td.deliveryDate' });

    const orders = openOrderFilters(day);
    expect(orders.statuses).toEqual(['PENDING', 'VALIDATED']);
    expect(orders.dateFilter).toEqual(day);
    expect(deliveredFilters().dateFilter).toBeUndefined();
  });
});
