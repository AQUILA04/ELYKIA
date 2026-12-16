import { buildRouteSheetStops, generateRouteSheetHtml, tontineOrderLine } from './tontine-route-sheet.util';

const member = (id: string, clientName: string, clientQuarter: string, availableContribution = 0): any =>
  ({ id, clientName, clientQuarter, clientPhone: '90000000', availableContribution });

const order = (tontineMemberId: string, plannedDeliveryDate: string | null, totalAmount = 1000, items: any[] = []): any =>
  ({ id: `d-${tontineMemberId}-${plannedDeliveryDate}`, tontineMemberId, plannedDeliveryDate, totalAmount, status: 'PENDING', items });

describe('feuille de tournée tontine', () => {
  it('trie par date prévue, quartier puis nom, les commandes sans date à la fin', () => {
    const stops = buildRouteSheetStops(
      [member('1', 'Zo', 'Agoè'), member('2', 'Ama', 'Bè'), member('3', 'Kofi', 'Agoè')],
      [order('1', '2026-12-14'), order('2', null), order('3', '2026-12-14'), order('2', '2026-12-13')]
    );

    expect(stops.map(s => [s.clientName, s.plannedDeliveryDate])).toEqual([
      ['Ama', '2026-12-13'], ['Kofi', '2026-12-14'], ['Zo', '2026-12-14'], ['Ama', null]
    ]);
  });

  it('ne garde que les commandes dans les bornes et celles des membres affichés', () => {
    const orders = [order('1', '2026-12-13'), order('1', '2026-12-20'), order('1', null), order('9', '2026-12-13')];
    const members = [member('1', 'Ama', 'Bè')];

    expect(buildRouteSheetStops(members, orders, { from: '2026-12-13', to: '2026-12-19' }).length).toBe(1);
    expect(buildRouteSheetStops(members, orders, { to: '2026-12-12' }).length).toBe(0);
    expect(buildRouteSheetStops(members, orders, { missing: true })[0].plannedDeliveryDate).toBeNull();
  });

  it('garde le solde net du membre pour le même calcul que le reçu', () => {
    const [due] = buildRouteSheetStops([member('1', 'Ama', 'Bè', 600)], [order('1', null, 1000)]);
    const [refund] = buildRouteSheetStops([member('1', 'Ama', 'Bè', 1500)], [order('1', null, 1000)]);

    expect(due.netContribution).toBe(600);
    expect(due.totalAmount).toBe(1000);
    expect(refund.netContribution).toBe(1500);
  });

  it('imprime le bloc du reçu : reste à payer ou reliquat', () => {
    const due = generateRouteSheetHtml({
      commercialName: 'COM005',
      criteria: [],
      printedAt: new Date('2026-12-15T05:36:00'),
      stops: buildRouteSheetStops([member('1', 'Monique', 'Agoe', 24000)], [order('1', '2026-12-15', 24100)])
    });
    const refund = generateRouteSheetHtml({
      commercialName: 'COM005',
      criteria: [],
      printedAt: new Date('2026-12-15T05:36:00'),
      stops: buildRouteSheetStops([member('1', 'Awa', 'Agoe', 42000)], [order('1', '2026-12-15', 42000)])
    });

    expect(due).toContain('Solde net cotise');
    expect(due).toContain('24 000 F');
    expect(due).toContain('Montant de la commande');
    expect(due).toContain('24 100 F');
    expect(due).toContain('RESTE A PAYER');
    expect(due).toContain('100 F');
    expect(due).not.toContain('RELIQUAT A RESTITUER');

    expect(refund).toContain('RELIQUAT A RESTITUER');
    expect(refund).toContain('0 F');
    expect(refund).not.toContain('RESTE A PAYER');
  });

  it('imprime le pack commandé avec son nombre de packs', () => {
    expect(tontineOrderLine({ articleName: 'Riz', salePackMode: 'WHOLESALE', packLabel: 'Carton', packCount: 2, quantity: 50 } as any))
      .toEqual({ articleName: 'Riz — Carton', quantity: 2 });
    expect(tontineOrderLine({ articleName: 'Savon', salePackMode: 'UNIT', quantity: 3 } as any))
      .toEqual({ articleName: 'Savon', quantity: 3 });
  });

  it('met chaque commande sur sa page, avec son en-tête, et les totaux à part', () => {
    const stops = buildRouteSheetStops(
      [member('1', 'Ama', 'Bè'), member('2', 'Kofi', 'Bè')],
      [order('1', '2026-12-13'), order('2', '2026-12-14')]
    );
    const html = generateRouteSheetHtml({ commercialName: 'COM1', criteria: [], printedAt: new Date(), stops });

    expect(html.match(/<div class="page">/g)?.length).toBe(3);
    expect(html.match(/COMMANDE TONTINE/g)?.length).toBe(2);
    expect(html.match(/RECAPITULATIF DE TOURNEE/g)?.length).toBe(1);
    expect(html).toContain('break-after: page');
  });

  it('échappe les textes et prévoit la case « Remis »', () => {
    const stops = buildRouteSheetStops([member('1', 'A<b>', 'Bè')], [order('1', '2026-12-13')]);
    const html = generateRouteSheetHtml({ commercialName: 'COM1', criteria: [], printedAt: new Date(), stops });

    expect(html).toContain('A&lt;b&gt;');
    expect(html).toContain('] Remis');
    expect(html).toContain('Articles non disponibles sur ce telephone');
  });
});
