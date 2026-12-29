import { expect, test } from '@playwright/test';
import { API_URL, gestionnaireToken, onboardCustomerWithPin } from './helpers/customer-e2e-helper';

test.describe('Layer 3 Customer-Space — Tontine Sessions, Packs & Client Isolation @layer-3', () => {
  test('consults tontine sessions, published packs, contributions, and payment collection options', async () => {
    const gesTok = await gestionnaireToken();
    const { token } = await onboardCustomerWithPin(gesTok, '1470');

    const sessionsRes = await fetch(`${API_URL}/api/customer/tontine/sessions`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(sessionsRes.ok, `customer tontine sessions failed: ${sessionsRes.status} ${await sessionsRes.text()}`).toBe(true);

    const packsRes = await fetch(`${API_URL}/api/customer/tontine/packs`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(packsRes.ok, `customer tontine packs failed: ${packsRes.status}`).toBe(true);

    const contribRes = await fetch(`${API_URL}/api/customer/tontine/contributions`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(contribRes.ok, `customer tontine contributions failed: ${contribRes.status}`).toBe(true);
    const contributions = await contribRes.json();
    const rows = Array.isArray(contributions?.data) ? contributions.data : contributions;
    for (const row of Array.isArray(rows) ? rows : []) {
      expect(row.societyShare, 'customer contribution must not expose societyShare').toBeUndefined();
      expect(row.societyShareAmount, 'customer contribution must not expose societyShareAmount').toBeUndefined();
      expect(row.estimatedCost, 'customer contribution must not expose estimatedCost').toBeUndefined();
      expect(row.estimatedMargin, 'customer contribution must not expose estimatedMargin').toBeUndefined();
      if (row.deliveryStatus === 'READY') {
        expect(row.deliveryStatusLabel).toBe('Prête');
      }
    }

    const payOptsRes = await fetch(`${API_URL}/api/customer/payments/collection-options?amount=5000`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(payOptsRes.ok, `collection-options failed: ${payOptsRes.status}`).toBe(true);
  });

  test('enforces strict isolation: customer JWT cannot access admin backoffice endpoints', async () => {
    const gesTok = await gestionnaireToken();
    const { token } = await onboardCustomerWithPin(gesTok, '1470');

    const adminStock = await fetch(`${API_URL}/api/v2/stock/purchase-orders`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminStock.status);

    const adminPayroll = await fetch(`${API_URL}/api/v2/payroll/runs`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminPayroll.status);

    const adminFinance = await fetch(`${API_URL}/api/v2/finance/fiscal-years`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(adminFinance.status);
  });
});
