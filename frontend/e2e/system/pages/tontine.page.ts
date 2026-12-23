import { expect, Page } from '@playwright/test';
import { selectByVisibleText } from '../helpers/ui-cash';
import { BasePage } from './base.page';

export class TontinePage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async enroll(clientLastName: string, sessionName: string, amount: number): Promise<void> {
    await this.navigateTo('/tontine/enroll');
    await expect(this.page.getByRole('heading', { name: 'Nouvelle adhésion' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByTestId('e2e-tontine-enroll-client-search').fill(clientLastName);
    const row = this.page.locator('.tontine-client-row').filter({ hasText: clientLastName }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: 'Choisir' }).click();
    const session = this.page.locator('label.tontine-field', { hasText: 'Session' }).locator('select');
    await selectByVisibleText(session, sessionName);
    await this.page.locator('label.tontine-field', { hasText: 'Mise' }).locator('input').fill(String(amount));
    await this.page.getByRole('button', { name: 'Inscrire le membre' }).click();
    await expect(this.page).toHaveURL(/\/tontine\/members/, { timeout: 20_000 });
  }

  async collect(memberId: number, amount: number): Promise<void> {
    await this.navigateTo(`/tontine/collections/new?memberId=${memberId}`);
    await expect(this.page.getByRole('button', { name: 'Enregistrer la collecte' })).toBeVisible({ timeout: 20_000 });
    await this.page.locator('label.tontine-field', { hasText: 'Identifiant membre' }).locator('input').fill(String(memberId));
    await this.page.locator('label.tontine-field', { hasText: 'Montant' }).locator('input').fill(String(amount));
    await this.page.getByRole('button', { name: 'Enregistrer la collecte' }).click();
    await expect(this.page.getByText(/Collecte #\d+ créée/)).toBeVisible({ timeout: 20_000 });
  }

  async downloadReceipt(): Promise<void> {
    await this.navigateTo('/tontine/collections');
    const downloadPromise = this.page.waitForEvent('download', { timeout: 15_000 }).catch(() => null);
    await this.page.getByRole('button', { name: 'Reçu PDF' }).first().click();
    await downloadPromise;
  }
}
