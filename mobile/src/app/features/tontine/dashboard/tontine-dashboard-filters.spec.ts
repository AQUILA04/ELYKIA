import { TONTINE_QUARTER_OTHER } from 'src/app/core/repositories/tontine-member.repository.extensions';
import { buildDashboardMemberFilters, coerceDashboardStatus, plannedDeliveryRange } from './tontine-dashboard-filters';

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

  it('livraison prévue : bornes de chaque choix, au passage d’un mois', () => {
    const now = new Date(2026, 11, 31);
    expect(plannedDeliveryRange({ mode: 'all', date: null }, now)).toBeUndefined();
    expect(plannedDeliveryRange({ mode: 'late', date: null }, now)).toEqual({ to: '2026-12-30' });
    expect(plannedDeliveryRange({ mode: 'today', date: null }, now)).toEqual({ from: '2026-12-31', to: '2026-12-31' });
    expect(plannedDeliveryRange({ mode: 'week', date: null }, now)).toEqual({ from: '2026-12-31', to: '2027-01-06' });
    expect(plannedDeliveryRange({ mode: 'date', date: '2026-11-02' }, now)).toEqual({ from: '2026-11-02', to: '2026-11-02' });
    expect(plannedDeliveryRange({ mode: 'date', date: null }, now)).toBeUndefined();
    expect(plannedDeliveryRange({ mode: 'none', date: null }, now)).toEqual({ missing: true });
  });

  it('livraison prévue : appliquée à « Commandés » seulement', () => {
    const planned = { mode: 'none' as const, date: null };
    expect(buildDashboardMemberFilters('', 'ordered', '', 'CLOSED', planned).plannedDelivery).toEqual({ missing: true });
    for (const status of ['all', 'delivered', 'unordered']) {
      expect(buildDashboardMemberFilters('', status, '', 'CLOSED', planned).plannedDelivery).toBeUndefined();
    }
    expect(buildDashboardMemberFilters('', 'all', '', 'ACTIVE', planned).plannedDelivery).toBeUndefined();
  });
});
