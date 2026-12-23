import { expect, Page } from '@playwright/test';
import { fillBilletageAmount } from '../helpers/ui-cash';
import { BasePage } from './base.page';

/** Vente à crédit web (`/sales/new`) et recouvrement TFJ (`/cash-desk/tfj`). */
export class CreditSalePage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async createCreditSale(clientQuery: string, articleName: string, quantity: number): Promise<{ id: number; reference: string }> {
    await this.navigateTo('/sales/new');
    await expect(this.page.getByRole('heading', { name: 'Nouvelle vente à crédit' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByPlaceholder('Nom, code ou téléphone').fill(clientQuery);
    const row = this.page.locator('.sale-row').filter({ hasText: clientQuery }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: 'Choisir' }).click();
    await expect(this.page.getByRole('heading', { name: 'Stock du commercial' })).toBeVisible({ timeout: 20_000 });
    const articleRow = this.page.locator('tr', { hasText: articleName }).first();
    await expect(articleRow).toBeVisible({ timeout: 20_000 });
    for (let i = 0; i < quantity; i++) {
      await articleRow.getByRole('button', { name: 'Ajouter' }).click();
    }
    const saved = this.page.waitForResponse(
      (response) => response.url().includes('/api/v2/sales/distributions') && response.request().method() === 'POST',
      { timeout: 30_000 },
    );
    await this.page.getByRole('button', { name: 'Enregistrer la vente' }).click();
    const saleResponse = await saved;
    const saleBody = await saleResponse.json().catch(() => null) as { statusCode?: number; message?: string; id?: number; data?: { id?: number } } | null;
    if (!saleResponse.ok() || (saleBody?.statusCode && saleBody.statusCode !== 200)) {
      throw new Error(`Vente à crédit refusée (${saleResponse.status()}): ${saleBody?.message ?? saleResponse.statusText()}`);
    }
    await expect(this.page).toHaveURL(/\/sales\/\d+/, { timeout: 30_000 });
    const id = Number(this.page.url().split('/').pop());
    const reference = (await this.page.locator('ely-page-header').innerText()).split('\n')[0] ?? String(id);
    return { id, reference };
  }

  async recoverViaDailyClose(clientLastName: string): Promise<number> {
    const grouped = this.page.waitForResponse(
      (response) => response.url().includes('/api/v1/credits/by-collector/all-grouped') && response.request().method() === 'GET',
      { timeout: 30_000 },
    );
    await this.navigateTo('/cash-desk/tfj');
    const groupedResponse = await grouped;
    if (!groupedResponse.ok()) {
      throw new Error(`TFJ all-grouped a échoué (${groupedResponse.status()}): ${await groupedResponse.text()}`);
    }
    await expect(this.page.getByText('Étape 1: Collecte des mises')).toBeVisible({ timeout: 20_000 });
    await this.page.getByPlaceholder('Saisissez votre recherche...').fill(clientLastName);
    const creditRow = this.page.locator('tr', { hasText: clientLastName }).first();
    await expect(creditRow).toBeVisible({ timeout: 30_000 });
    await creditRow.getByRole('button', { name: '1x' }).click();
    const amountText = await creditRow.locator('.amount-value').innerText();
    const amount = Number(amountText.replace(/[^\d]/g, ''));
    if (!amount) {
      throw new Error(`Mise journalière illisible: ${amountText}`);
    }
    await this.page.getByRole('button', { name: 'Suivant' }).click();
    await fillBilletageAmount(this.page, amount);
    await this.page.getByTestId('e2e-billetage-submit').click();
    await expect(this.page.getByRole('button', { name: 'Terminer' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByRole('button', { name: 'Terminer' }).click();
    return amount;
  }
}
