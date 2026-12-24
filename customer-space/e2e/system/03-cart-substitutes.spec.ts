import { expect, test } from '@playwright/test';
import { API_URL, gestionnaireToken, seedClientWithPhone } from './helpers/customer-e2e-helper';
import { onboardCustomerViaUi, rewriteCustomerApi } from './helpers/customer-ui-auth';

test.describe('Customer-Space — cart substitutes for unavailable articles @layer-3', () => {
  test('customer can list substitutes for a catalog article and cart page stays reachable', async ({ page }) => {
    await rewriteCustomerApi(page);
    const gesTok = await gestionnaireToken();
    const { phone } = await seedClientWithPhone(gesTok, '93');
    await onboardCustomerViaUi(page, phone, '2580', 'mobile');

    const loginRes = await fetch(`${API_URL}/api/customer/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone, pin: '2580' }),
    });
    expect(loginRes.ok).toBe(true);
    const loginBody = (await loginRes.json()) as { accessToken?: string; token?: string; data?: { accessToken?: string } };
    const token = loginBody.accessToken ?? loginBody.token ?? loginBody.data?.accessToken ?? '';

    const catalog = await fetch(`${API_URL}/api/customer/articles`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(catalog.ok, `catalog failed: ${catalog.status}`).toBe(true);
    const articles = (await catalog.json()) as Array<{ id: string }>;
    if (articles.length > 0) {
      const substitutes = await fetch(`${API_URL}/api/customer/articles/${articles[0]!.id}/substitutes?quantity=1`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      expect(substitutes.ok, `customer substitutes failed: ${substitutes.status}`).toBe(true);
    }

    await page.goto('/cart');
    await expect(page.getByTestId('e2e-cart-page').or(page.getByTestId('e2e-cart-desktop'))).toBeVisible({ timeout: 20_000 });
  });

  test('unauthenticated customer cannot read substitutes', async () => {
    const unauth = await fetch(`${API_URL}/api/customer/articles/1/substitutes`);
    expect([401, 403]).toContain(unauth.status);
  });
});
