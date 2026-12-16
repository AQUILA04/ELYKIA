import { of } from 'rxjs';
import { TontineStockGapComponent } from './tontine-stock-gap.component';
import { ShortMemberPage, TontineStockGapService } from '../../services/tontine-stock-gap.service';

describe('TontineStockGapComponent', () => {
  let gap: jasmine.SpyObj<TontineStockGapService>;
  let component: TontineStockGapComponent;

  const members: ShortMemberPage = {
    date: '2026-12-14',
    unplanned: false,
    page: 0,
    size: 20,
    total: 1,
    truncated: false,
    orders: [{
      deliveryId: 10,
      reference: 'LIV-A',
      memberId: 7,
      memberName: 'Awa',
      commercial: 'COM1',
      status: 'Validée',
      plannedDate: '2026-12-14',
      missingArticleCount: 1,
      articles: [{ articleId: 1, name: 'YADAH', orderedQuantity: 3, missingQuantity: 1 }]
    }],
    available: [{ articleId: 2, articleName: 'Sel', availableQuantity: 10 }]
  };

  beforeEach(() => {
    gap = jasmine.createSpyObj<TontineStockGapService>('TontineStockGapService',
      ['gap', 'warehouse', 'shortMembers', 'downloadMembers', 'downloadGap', 'downloadWarehouse', 'create']);
    gap.gap.and.returnValue(of({
      date: '2026-12-14', unplanned: false, commercial: null, statuses: ['PENDING', 'VALIDATED'],
      year: 2026, truncated: false, totalGap: 0, totalRequestable: 0, lines: [],
      openRequests: [], openRequestMessage: ''
    }));
    gap.shortMembers.and.returnValue(of(members));
    component = new TontineStockGapComponent(
      gap,
      { toastError: jasmine.createSpy('toastError'), toastSuccess: jasmine.createSpy('toastSuccess') } as any,
      { getUser: () => null } as any,
      { snapshot: { data: {} } } as any
    );
  });

  it('charge la liste des membres en manque avec la date du jour', () => {
    component.ngOnInit();

    expect(gap.shortMembers).toHaveBeenCalled();
    expect(component.members?.orders[0].reference).toBe('LIV-A');
    expect(component.membersPageCount).toBe(1);
    expect(component.availableLabel).toContain('Sel');
  });

  it('déplie le détail d’une commande', () => {
    component.ngOnInit();
    component.toggleMember(10);
    expect(component.openMemberId).toBe(10);
    component.toggleMember(10);
    expect(component.openMemberId).toBeNull();
  });
});
