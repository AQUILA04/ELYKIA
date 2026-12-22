import { expect, test } from '@playwright/test';

test.describe('Mobile System E2E Boot @layer-3', () => {
  test('boots mobile shell and reaches real backend health endpoint', async ({ page, request }) => {
    const apiUrl = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
    const health = await request.get(`${apiUrl}/actuator/health`);
    expect(health.ok()).toBeTruthy();

    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('ion-app')).toBeVisible({ timeout: 30_000 });
  });
});
