import { expect, test } from '@playwright/test';
import { gestionnaireToken, seedClientWithPhone } from '../helpers/customer-e2e-helper';
import { onboardCustomerViaUi } from '../helpers/customer-ui-auth';

test.describe('Layer 3 Customer-Space Desktop — OTP, PIN & shell @layer-3 @desktop', () => {
  test('completes OTP onboarding on the desktop split layout and opens the desktop home', async ({ page }) => {
    const gesTok = await gestionnaireToken();
    const { phone } = await seedClientWithPhone(gesTok, '96');

    await onboardCustomerViaUi(page, phone, '2580', 'desktop');
    await expect(page.getByTestId('e2e-desktop-sidebar')).toBeVisible({ timeout: 20_000 });
    await expect(page.getByTestId('e2e-home-desktop')).toBeVisible();
    await expect(page.getByTestId('e2e-customer-tabs')).toHaveCount(0);

    await page.getByTestId('e2e-nav-dashboard').click();
    await expect(page.getByTestId('e2e-dashboard-desktop')).toBeVisible({ timeout: 15_000 });
  });
});
