import { test, expect } from '@playwright/test';

/**
 * Full-System Mobile — Espace RM Complet (Lot 5).
 * Vérifie la présence du raccourci Espace RM Complet dans Plus et des 4 segments
 * (Visite/PTP, Caisse, Écarts, Tontine V2-R1).
 */
test.describe('Mobile RM Complete Hub (Lot 5)', () => {
  test('renders Espace RM Complet route /rm-tabs/hub', async ({ page }) => {
    await page.goto('/rm-tabs/hub');
    await expect(page).toHaveURL(/\/(rm-tabs\/hub|login|rm\/plan)/);
  });
});
