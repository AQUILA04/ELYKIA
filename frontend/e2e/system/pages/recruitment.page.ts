import { expect, Page } from '@playwright/test';
import { BasePage } from './base.page';

/** Offres d'emploi : création, publication et retrait. */
export class RecruitmentPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async createOffer(title: string, description: string): Promise<void> {
    await this.page.addInitScript(() => {
      sessionStorage.setItem('elykia.skipRemoteConfig', '1');
      sessionStorage.setItem('elykia.featureFlagOverrides', JSON.stringify({ recruitment: true }));
    });
    await this.navigateTo('/recruitment/offers');
    await expect(this.page.getByRole('heading', { name: "Offres d'emploi" })).toBeVisible({ timeout: 20_000 });
    await this.page.getByRole('button', { name: 'Nouvelle offre' }).click();
    await expect(this.page.getByRole('heading', { name: 'Nouvelle offre' })).toBeVisible({ timeout: 20_000 });
    await this.page.locator('#offerTitle').fill(title);
    await this.page.locator('#offerDescription').fill(description);
    await this.page.locator('#offerDisplayOrder').fill('1');
    await this.page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(this.page).toHaveURL(/\/recruitment\/offers\/?$/, { timeout: 20_000 });
    await expect(this.page.locator('tr', { hasText: title }).first()).toBeVisible({ timeout: 20_000 });
  }

  async publish(title: string): Promise<void> {
    const row = this.page.locator('tr', { hasText: title }).first();
    await row.getByRole('button', { name: 'Publier' }).click();
    await expect(row.getByRole('button', { name: 'Retirer' })).toBeVisible({ timeout: 20_000 });
  }

  async withdraw(title: string): Promise<void> {
    const row = this.page.locator('tr', { hasText: title }).first();
    await row.getByRole('button', { name: 'Retirer' }).click();
    await expect(row.getByRole('button', { name: 'Publier' })).toBeVisible({ timeout: 20_000 });
  }
}
