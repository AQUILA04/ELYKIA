import { expect, test } from '@playwright/test';
import { loginAsGestionnaire } from '../../fixtures/auth';

test.describe('Dérogations de barème', () => {
  test('la section des dérogations s\'affiche sur les barèmes', async ({ page }) => {
    await loginAsGestionnaire(page);
    await page.goto('/equipe/remuneration/scales');
    await expect(page.getByTestId('e2e-rate-overrides')).toContainText('Dérogations par personne');
  });
});
