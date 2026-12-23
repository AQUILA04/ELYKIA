import { expect, Page } from '@playwright/test';
import { API_URL } from '../../fixtures/test-data';
import { unwrapList } from '../helpers/api-helper';
import { selectByVisibleText } from '../helpers/ui-cash';
import { BasePage } from './base.page';

export class TransferPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async showAllDirections(): Promise<void> {
    await this.navigateTo('/stock/transfers');
    await this.page.getByRole('tablist', { name: 'Sens des transferts' }).getByRole('button', { name: 'Tous' }).click();
  }

  async create(sourceName: string, targetName: string, articleQuery: string, quantity: number, note: string): Promise<string> {
    await this.navigateTo('/stock/transfers');
    await this.page.getByRole('button', { name: 'Nouveau transfert' }).click();
    const form = this.page.locator('section[aria-label="Nouveau transfert"]');
    await selectByVisibleText(form.locator('select').nth(0), sourceName);
    await selectByVisibleText(form.locator('select').nth(1), targetName);
    await form.getByPlaceholder('Nom, marque, modèle…').fill(articleQuery);
    const hit = form.locator('button.ely-btn--sm').filter({ hasText: articleQuery }).first();
    await expect(hit).toBeVisible({ timeout: 15_000 });
    await hit.click();
    await form.locator('input.stock-v2-qty').fill(String(quantity));
    await form.getByPlaceholder('Ex. rééquilibrage avant la saison').fill(note);
    await form.getByRole('button', { name: 'Enregistrer le transfert' }).click();
    await expect(form).toBeHidden({ timeout: 20_000 });
    const token = await this.page.evaluate(() => localStorage.getItem('auth-token'));
    const listed = await fetch(`${API_URL}/api/v2/warehouse-stocks/transfers?size=20&direction=ALL`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    const body = await listed.json();
    const created = unwrapList<{ reference?: string; note?: string }>(body).find((row) => row.note === note);
    if (!created?.reference) {
      throw new Error(`Transfert introuvable pour la note ${note}: ${JSON.stringify(body).slice(0, 400)}`);
    }
    await this.showAllDirections();
    const row = this.page.locator('tr', { hasText: created.reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    return created.reference;
  }

  async advance(reference: string, action: 'Valider' | 'Expédier'): Promise<void> {
    await this.showAllDirections();
    const row = this.page.locator('tr', { hasText: reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: action }).click();
    const nextAction = action === 'Valider' ? 'Expédier' : "Compter l'arrivée";
    await expect(
      this.page.locator('tr', { hasText: reference }).first().getByRole('button', { name: nextAction }),
    ).toBeVisible({ timeout: 20_000 });
  }

  async receive(reference: string): Promise<void> {
    await this.showAllDirections();
    const row = this.page.locator('tr', { hasText: reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: "Compter l'arrivée" }).click();
    await expect(this.page.getByRole('button', { name: 'Valider la réception' })).toBeVisible({ timeout: 15_000 });
    await this.page.getByRole('button', { name: 'Valider la réception' }).click();
    await expect(this.page.getByRole('button', { name: 'Valider la réception' })).toHaveCount(0, { timeout: 20_000 });
    await expect(
      this.page.locator('tr', { hasText: reference }).first().getByRole('button', { name: "Compter l'arrivée" }),
    ).toHaveCount(0, { timeout: 20_000 });
  }

  async downloadPdf(reference: string): Promise<void> {
    await this.showAllDirections();
    const row = this.page.locator('tr', { hasText: reference }).first();
    const downloadPromise = this.page.waitForEvent('download', { timeout: 20_000 }).catch(() => null);
    await row.getByRole('button', { name: 'Bon PDF' }).click();
    await downloadPromise;
  }
}
