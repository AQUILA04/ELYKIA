import { TontineRouteSheetService } from './tontine-route-sheet.service';

describe('TontineRouteSheetService', () => {
    let members: jasmine.Spy;
    let orders: jasmine.Spy;
    let print: jasmine.Spy;
    let service: TontineRouteSheetService;

    beforeEach(() => {
        members = jasmine.createSpy('members').and.resolveTo({
            content: [{ id: 'm1', clientName: 'Ama', availableContribution: 0 }]
        });
        orders = jasmine.createSpy('orders').and.resolveTo([]);
        print = jasmine.createSpy('print').and.resolveTo();
        service = new TontineRouteSheetService(
            { findBySessionAndCommercialPaginated: members } as any,
            { findPendingWithItemsByMembers: orders } as any,
            { printTontineRouteSheet: print } as any
        );
    });

    const selection = { search: '', quarter: 'Bè', planned: { mode: 'none' as const, date: null } };

    it('imprime les commandes du filtre affiché', async () => {
        orders.and.resolveTo([{ id: 'd1', tontineMemberId: 'm1', totalAmount: 500, status: 'PENDING', items: [] }]);

        expect(await service.print('s1', 'COM1', selection)).toBeTrue();

        expect(members.calls.mostRecent().args[4]).toEqual({
            quarter: 'Bè', excludeDelivered: true, orderPresence: 'OPEN', plannedDelivery: { missing: true }
        });
        const sheet = print.calls.mostRecent().args[0];
        expect(sheet.criteria).toEqual(['Livraison: Sans date', 'Localite: Bè']);
        expect(sheet.stops.length).toBe(1);
    });

    it('n’ouvre pas l’impression sans commande', async () => {
        expect(await service.print('s1', 'COM1', selection)).toBeFalse();
        expect(print).not.toHaveBeenCalled();
    });
});
