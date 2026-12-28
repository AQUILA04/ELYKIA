import { buildRouteSheetStops } from './tontine-route-sheet.util';

describe('feuille de tournée', () => {
  it('ordonne les commandes par date prévue, sans date à la fin', () => {
    const members = [
      { id: '1', clientName: 'Afi', clientQuarter: 'Bè', availableContribution: 10000 },
      { id: '2', clientName: 'Kossi', clientQuarter: 'Agoe', availableContribution: 8000 }
    ] as any;
    const orders = [
      { tontineMemberId: '2', reference: 'B', status: 'PENDING', totalAmount: 1000, plannedDeliveryDate: null, items: [] },
      { tontineMemberId: '1', reference: 'A', status: 'PENDING', totalAmount: 2000, plannedDeliveryDate: '2026-12-20', items: [] }
    ] as any;
    const stops = buildRouteSheetStops(members, orders);
    expect(stops.map(stop => stop.reference)).toEqual(['A', 'B']);
  });

  it('Sans date ne garde que les commandes sans jour prévu', () => {
    const members = [{ id: '1', clientName: 'Afi', availableContribution: 1 }] as any;
    const orders = [
      { tontineMemberId: '1', reference: 'A', status: 'PENDING', totalAmount: 1, plannedDeliveryDate: '2026-12-20', items: [] }
    ] as any;
    expect(buildRouteSheetStops(members, orders, { missing: true })).toEqual([]);
  });
});
