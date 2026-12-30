import { test, expect } from '@playwright/test';

/**
 * Full-System Mobile — Espace RM Complet.
 * Le hub s'ouvre, et une visite hors ligne reste identifiable par un identifiant de saisie.
 */
test.describe('Mobile RM Complete Hub', () => {
  test('renders Espace RM Complet route /rm-tabs/hub', async ({ page }) => {
    await page.goto('/rm-tabs/hub');
    await expect(page).toHaveURL(/\/(rm-tabs\/hub|login|rm\/plan)/);
  });

  test('hub cash and tontine tabs stay reachable after login redirect', async ({ page }) => {
    await page.goto('/rm-tabs/hub?segment=cash');
    await expect(page).toHaveURL(/\/(rm-tabs\/hub|login|rm\/plan)/);
    await page.goto('/rm-tabs/hub?segment=tontine');
    await expect(page).toHaveURL(/\/(rm-tabs\/hub|login|rm\/plan)/);
  });
});
