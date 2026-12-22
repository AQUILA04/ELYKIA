import { test, expect } from '@playwright/test';
import { loginAsCustomer } from '../../fixtures/customer-auth';

test.describe('Aide & Support', () => {
  test('shows contact cards, FAQ and send action', async ({ page }) => {
    await loginAsCustomer(page);
    await page.goto('/support');

    await expect(page.getByTestId('e2e-support-page')).toBeVisible({ timeout: 15_000 });
    await expect(page.getByTestId('e2e-support-phone-mobile')).toContainText('Service Client Direct');
    await expect(page.getByTestId('e2e-support-agency-mobile')).toBeVisible();
    await expect(page.getByTestId('e2e-support-faq-mobile')).toContainText('Questions fréquentes');
    await expect(page.getByTestId('e2e-support-send-mobile')).toContainText('Envoyer la demande');
  });
});
