import { expect, test } from '@playwright/test';

test.describe('Customer Space System E2E Boot @layer-3', () => {
  test('boots customer-space shell and fetches live validation rules & branding', async ({ page, request }) => {
    const apiUrl = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
    const health = await request.get(`${apiUrl}/actuator/health`);
    expect(health.ok()).toBeTruthy();

    const rules = await request.get(`${apiUrl}/api/customer/auth/validation-rules`);
    expect(rules.ok()).toBeTruthy();

    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });
  });
});
