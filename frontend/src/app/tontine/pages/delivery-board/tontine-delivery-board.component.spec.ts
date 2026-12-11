import { of, Subject, throwError } from 'rxjs';
import { TontineDeliveryBoardComponent } from './tontine-delivery-board.component';
import { TontineDeliveryBoardService } from '../../services/tontine-delivery-board.service';
import {
  BoardFilters,
  BoardMemberFilter,
  BoardPage,
  TontineDeliveryBoardMember,
  TontineDeliveryBoardSummary
} from '../../models/tontine-delivery-board.model';

function member(id: number, stage: TontineDeliveryBoardMember['stage'] = 'ORDERED'): TontineDeliveryBoardMember {
  return {
    memberId: id, clientId: id, clientCode: `C${id}`, clientName: `Membre ${id}`, phone: null, quarter: 'Bè',
    commercial: 'COM1', stage, direct: false, amount: 1000, availableContribution: 1000, societyShare: 0,
    plannedDeliveryDate: null, deliveryDate: null, deliveryReference: null, requestReference: null,
    requestStatus: null, daysWithCommercial: null
  };
}

function summary(): TontineDeliveryBoardSummary {
  return {
    year: 2026, sessionStatus: 'CLOSED', commercial: null, localities: ['Bè'],
    totals: {
      members: 10, orders: 8, ordersInRequest: 4, ordersSortedOut: 2, requestsServed: 1, sortedOutAmount: 0,
      inHandAmount: 0, membersDelivered: 3, membersDeliveredDirect: 1, deliveredAmount: 0, deliveredDirectAmount: 0,
      sessionTotal: 0, societyShareTotal: 0, societyShareAcquired: 0
    },
    stages: [
      { stage: 'NO_ORDER', count: 2, amount: 0, societyShare: 0, direct: false },
      { stage: 'ORDERED', count: 2, amount: 0, societyShare: 0, direct: false },
      { stage: 'DELIVERED', count: 2, amount: 0, societyShare: 0, direct: false },
      { stage: 'DELIVERED', count: 1, amount: 0, societyShare: 0, direct: true }
    ],
    alerts: { staleWithCommercial: 0, requestsToValidate: 0, ordersWithoutRequest: 0, plannedToday: 0 },
    commercials: [], requests: [], requestCount: 0, articles: [],
    rhythm: { days: [], averagePerDay: 0, remaining: 0, estimatedEnd: null }
  };
}

describe('TontineDeliveryBoardComponent', () => {
  let service: jasmine.SpyObj<TontineDeliveryBoardService>;
  let alerts: { toastError: jasmine.Spy };
  let component: TontineDeliveryBoardComponent;

  function pageOf(content: TontineDeliveryBoardMember[], total: number, number = 0): BoardPage<TontineDeliveryBoardMember> {
    return { content, totalElements: total, totalPages: Math.ceil(total / 20), number };
  }

  beforeEach(() => {
    sessionStorage.clear();
    service = jasmine.createSpyObj<TontineDeliveryBoardService>('TontineDeliveryBoardService',
      ['getSummary', 'getMembers', 'downloadPdf']);
    alerts = { toastError: jasmine.createSpy('toastError') };
    service.getSummary.and.returnValue(of(summary()));
    service.getMembers.and.callFake((_stage: BoardMemberFilter, _f: BoardFilters, page: number) =>
      of(pageOf(page === 0 ? [member(1), member(2)] : [member(3)], 3, page)));
    component = new TontineDeliveryBoardComponent(service, alerts as any);
  });

  afterEach(() => component.ngOnDestroy());

  it('charge la synthèse et la première page des restants', () => {
    component.ngOnInit();

    expect(component.summary?.totals.members).toBe(10);
    expect(service.getMembers).toHaveBeenCalledWith('REMAINING', component.filters, 0, 20);
    expect(component.remaining.items.length).toBe(2);
    expect(component.hasMore(component.remaining)).toBeTrue();
  });

  it('filtre les listes par date de livraison prévue sans recharger la synthèse', () => {
    component.ngOnInit();
    service.getSummary.calls.reset();
    service.getMembers.calls.reset();

    component.onPlannedFromChange('2026-12-12');
    component.onPlannedToChange('2026-12-14');

    expect(component.filters.plannedFrom).toBe('2026-12-12');
    expect(component.filters.plannedTo).toBe('2026-12-14');
    expect(component.hasPlannedFilter).toBeTrue();
    expect(service.getSummary).not.toHaveBeenCalled();
    expect(service.getMembers).toHaveBeenCalledWith('REMAINING', component.filters, 0, 20);

    component.clearPlanned();
    expect(component.hasPlannedFilter).toBeFalse();
  });

  it('le raccourci « Aujourd\'hui » règle le même jour aux deux bornes', () => {
    component.ngOnInit();

    component.setPlannedPreset('today');

    expect(component.filters.plannedFrom).toBeTruthy();
    expect(component.filters.plannedFrom).toBe(component.filters.plannedTo);
  });

  it('charge la page suivante au défilement puis s\'arrête', () => {
    component.ngOnInit();
    component.loadMore(component.remaining, 'REMAINING');

    expect(component.remaining.items.map(m => m.memberId)).toEqual([1, 2, 3]);
    expect(component.hasMore(component.remaining)).toBeFalse();

    service.getMembers.calls.reset();
    component.loadMore(component.remaining, 'REMAINING');
    expect(service.getMembers).not.toHaveBeenCalled();
  });

  it('ignore la réponse d\'une génération périmée après un changement de filtre', () => {
    const slow = new Subject<BoardPage<TontineDeliveryBoardMember>>();
    service.getMembers.and.returnValues(slow, of(pageOf([member(9)], 1)));
    component.ngOnInit();

    component.onLocalityChange('Bè');
    slow.next(pageOf([member(1)], 1));

    expect(component.remaining.items.map(m => m.memberId)).toEqual([9]);
  });

  it('charge les cinq colonnes en vue Kanban et mémorise la vue', () => {
    component.ngOnInit();
    service.getMembers.calls.reset();

    component.setView('kanban');

    const stages = service.getMembers.calls.allArgs().map(args => args[0]);
    expect(stages).toEqual(['NO_ORDER', 'ORDERED', 'REQUESTED', 'WITH_COMMERCIAL', 'DELIVERED']);
    expect(sessionStorage.getItem('tontineDeliveryBoardView')).toBe('kanban');
  });

  it('compte les pastilles à partir du résumé', () => {
    component.ngOnInit();

    expect(component.chipCount('REMAINING')).toBe(7);
    expect(component.chipCount('DELIVERED')).toBe(3);
    expect(component.chipCount('DIRECT')).toBe(1);
    expect(component.chipCount('ORDERED')).toBe(2);
    expect(component.percent(3, 10)).toBe(30);
    expect(component.percent(1, 0)).toBe(0);
  });

  it('signale un échec de chargement et permet de réessayer', () => {
    service.getMembers.and.returnValues(
      throwError(() => new Error('boom')),
      of(pageOf([member(1)], 1)));
    component.ngOnInit();
    expect(component.remaining.failed).toBeTrue();

    component.retry(component.remaining, 'REMAINING');
    expect(component.remaining.items.length).toBe(1);
  });
});
