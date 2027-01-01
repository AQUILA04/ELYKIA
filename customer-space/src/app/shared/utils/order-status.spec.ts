import { orderStatusText } from './order-status';

describe('orderStatusText', () => {
  it('dit au client où en est sa commande', () => {
    expect(orderStatusText('PENDING').label).toBe('En attente');
    expect(orderStatusText('DENIED').label).toBe('Refusée');
    expect(orderStatusText('SOLD').next).toContain('Mes achats');
  });

  it('ne casse pas sur un statut inconnu', () => {
    expect(orderStatusText('AUTRE' as never).label).toBe('AUTRE');
  });
});
