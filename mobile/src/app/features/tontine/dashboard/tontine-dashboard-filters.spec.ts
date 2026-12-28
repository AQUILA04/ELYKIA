import { buildDashboardMemberFilters, coerceDashboardStatus, plannedDeliveryRange } from './tontine-dashboard-filters';

describe('filtres du tableau de bord tontine', () => {
  it('après clôture, Actifs revient sur les membres sans commande', () => {
    expect(coerceDashboardStatus('CLOSED', 'active')).toBe('unordered');
    const filters = buildDashboardMemberFilters('', 'active', '  Bè  ', 'CLOSED');
    expect(filters.orderPresence).toBe('NONE');
    expect(filters.quarter).toBe('Bè');
    expect(filters.status).toBeUndefined();
  });

  it('la pastille Commandés filtre les commandes ouvertes et la date prévue', () => {
    const filters = buildDashboardMemberFilters('afi', 'ordered', '', 'CLOSED', { mode: 'none', date: null });
    expect(filters.orderPresence).toBe('OPEN');
    expect(filters.plannedDelivery).toEqual({ missing: true });
    expect(filters.searchQuery).toBe('afi');
  });

  it('session ouverte : À faire garde le filtre de cotisation du jour', () => {
    const filters = buildDashboardMemberFilters('', 'todo', '', 'ACTIVE');
    expect(filters.status).toBe('todo');
    expect(filters.excludeDelivered).toBe(true);
  });

  it('Sans date ne pose pas de borne de jour', () => {
    expect(plannedDeliveryRange({ mode: 'none', date: null })).toEqual({ missing: true });
  });
});
