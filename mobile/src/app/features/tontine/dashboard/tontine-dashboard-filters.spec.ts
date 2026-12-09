import { TONTINE_QUARTER_OTHER } from 'src/app/core/repositories/tontine-member.repository.extensions';
import { buildDashboardMemberFilters, coerceDashboardStatus } from './tontine-dashboard-filters';

describe('filtres du tableau de bord tontine', () => {
  it('revient sur À faire quand la session se clôture sur une pastille de tournée', () => {
    expect(coerceDashboardStatus('CLOSED', 'todo')).toBe('unordered');
    expect(coerceDashboardStatus('CLOSED', 'active')).toBe('unordered');
    expect(coerceDashboardStatus('CLOSED', 'ordered')).toBe('ordered');
    expect(coerceDashboardStatus('ACTIVE', 'todo')).toBe('todo');
  });

  it('session clôturée : Tous, Commandés, Livrés et À faire', () => {
    expect(buildDashboardMemberFilters('', 'all', '', 'CLOSED')).toEqual({ excludeDelivered: true });
    expect(buildDashboardMemberFilters('', 'ordered', '', 'CLOSED')).toEqual({
      excludeDelivered: true,
      orderPresence: 'OPEN'
    });
    expect(buildDashboardMemberFilters('', 'unordered', '', 'CLOSED')).toEqual({
      excludeDelivered: true,
      orderPresence: 'NONE'
    });
    expect(buildDashboardMemberFilters('', 'delivered', '', 'CLOSED')).toEqual({
      deliveryStatus: 'DELIVERED'
    });
  });

  it('la localité s’ajoute à chaque pastille, session ouverte comprise', () => {
    expect(buildDashboardMemberFilters('', 'todo', 'Agoè', 'ACTIVE')).toEqual({
      excludeDelivered: true,
      status: 'todo',
      quarter: 'Agoè'
    });
    expect(buildDashboardMemberFilters('ama', 'ordered', TONTINE_QUARTER_OTHER, 'CLOSED')).toEqual({
      searchQuery: 'ama',
      excludeDelivered: true,
      orderPresence: 'OPEN',
      quarter: TONTINE_QUARTER_OTHER
    });
  });
});
