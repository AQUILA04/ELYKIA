import { expect, Page } from '@playwright/test';
import { API_URL } from './customer-e2e-helper';

async function fillIonTestId(page: Page, testId: string, value: string): Promise<void> {
  const input = page.getByTestId(testId).locator('input.native-input:not(.cloned-input)');
  await input.fill(value);
  await input.blur();
}

/** Réécrit l'API customer-space (environment.e2e pointe encore vers :8080). */
export async function rewriteCustomerApi(page: Page): Promise<void> {
  await page.route('http://localhost:8080/**', async (route) => {
    const targetUrl = route.request().url().replace('http://localhost:8080', API_URL);
    try {
      const response = await route.fetch({ url: targetUrl });
      await route.fulfill({ response });
    } catch {
      // La navigation peut annuler la requête pendant que la réponse est encore en cours.
      await route.abort().catch(() => undefined);
    }
  });
}

/** Onboarding OTP + PIN dans l'UI, code lu sur `/api/e2e-control/otp/last`. */
export async function onboardCustomerViaUi(
  page: Page,
  phone: string,
  pin: string,
  layout: 'mobile' | 'desktop',
): Promise<void> {
  await rewriteCustomerApi(page);
  await page.goto('/auth');
  if (layout === 'desktop') {
    await expect(page.getByTestId('e2e-auth-desktop')).toBeVisible({ timeout: 30_000 });
  } else {
    await expect(page.getByTestId('e2e-auth-page')).toBeVisible({ timeout: 30_000 });
  }

  await fillIonTestId(page, 'e2e-auth-phone-input', phone);
  await page.getByTestId('e2e-auth-phone-submit').click();
  await expect(page.getByTestId('e2e-auth-otp-input')).toBeVisible({ timeout: 20_000 });

  const otpRes = await fetch(`${API_URL}/api/e2e-control/otp/last?phone=${encodeURIComponent(`+228${phone}`)}`);
  expect(otpRes.ok, `e2e-control otp/last failed: ${otpRes.status}`).toBe(true);
  const otp = (await otpRes.json()) as { code: string };
  expect(otp.code).toMatch(/^\d{4,8}$/);

  await fillIonTestId(page, 'e2e-auth-otp-input', otp.code);
  await page.getByTestId('e2e-auth-otp-submit').click();
  await expect(page.getByTestId('e2e-auth-setup-pin-input')).toBeVisible({ timeout: 20_000 });
  await fillIonTestId(page, 'e2e-auth-setup-pin-input', pin);
  await fillIonTestId(page, 'e2e-auth-setup-pin-confirm', pin);
  await page.getByTestId('e2e-auth-setup-pin-submit').click();

  if (layout === 'desktop') {
    await expect(page.getByTestId('e2e-home-desktop')).toBeVisible({ timeout: 20_000 });
  } else {
    await expect(page.getByTestId('e2e-home-page')).toBeVisible({ timeout: 20_000 });
  }
}
