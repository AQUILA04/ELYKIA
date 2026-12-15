import { test, expect } from '@playwright/test';
import { loginAsCustomer } from '../../fixtures/customer-auth';
import { jsonResponse, MOCK_DASHBOARD } from '../../fixtures/mock-customer-api';

test.describe('Dormant client renewal banner & order guard', () => {
  test('displays renewal banner on dashboard while keeping consultation and disables cart submission', async ({ page }) => {
    await loginAsCustomer(page);

    await page.route('**/api/customer/dashboard', async (route) => {
      await route.fulfill(jsonResponse({ ...MOCK_DASHBOARD, activationStatus: 'DORMANT' }));
    });

    await page.goto('/dashboard');
    await expect(page.getByTestId('e2e-dashboard-page')).toBeVisible({ timeout: 15_000 });
    await expect(page.getByTestId('e2e-dashboard-renewal')).toBeVisible();
    await expect(page.getByTestId('e2e-dashboard-credit-card')).toBeVisible();

    await page.goto('/catalog');
    await expect(page.getByTestId('e2e-catalog-page')).toBeVisible({ timeout: 15_000 });
    await page.locator('[data-testid^="e2e-catalog-add-"]').first().click();

    await page.goto('/cart');
    await expect(page.getByTestId('e2e-cart-page')).toBeVisible({ timeout: 15_000 });
    await expect(page.getByTestId('e2e-cart-renewal-banner')).toBeVisible();
    await expect(page.getByTestId('e2e-cart-submit')).toHaveAttribute('disabled', '');
  });

  test('shows the archived banner and disables a new order', async ({ page }) => {
    await loginAsCustomer(page);
    await page.route('**/api/customer/dashboard', async (route) => {
      await route.fulfill(jsonResponse({ ...MOCK_DASHBOARD, activationStatus: 'ARCHIVED' }));
    });
    await page.goto('/dashboard');
    await expect(page.getByTestId('e2e-dashboard-renewal')).toBeVisible({ timeout: 15_000 });
    await expect(page.getByTestId('e2e-dashboard-renewal')).toContainText('Dossier archivé');
    await page.goto('/catalog');
    await page.locator('[data-testid^="e2e-catalog-add-"]').first().click();
    await page.goto('/cart');
    await expect(page.getByTestId('e2e-cart-submit')).toHaveAttribute('disabled', '');
  });
});
