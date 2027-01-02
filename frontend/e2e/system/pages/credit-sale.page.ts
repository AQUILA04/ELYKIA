import { expect, Page } from '@playwright/test';
import { BasePage } from './base.page';

/** Vente à crédit web (`/sales/new`) et saisie des encaissements (`/sales/collect`). */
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

  /** Encaisse la mise du jour du client depuis `/sales/collect` et renvoie le montant. */
  async recoverViaCollectionEntry(clientLastName: string): Promise<number> {
    await this.navigateTo('/sales/collect');
    await expect(this.page.getByRole('heading', { name: 'Saisir des encaissements' })).toBeVisible({ timeout: 20_000 });
    const search = this.page.getByTestId('e2e-collect-search');
    await search.fill(clientLastName);
    await search.press('Tab');
    const creditRow = this.page.locator('tr', { hasText: clientLastName }).first();
    await expect(creditRow).toBeVisible({ timeout: 30_000 });
    await creditRow.getByRole('button', { name: 'Mise du jour' }).click();
    const amount = Number(await creditRow.locator('input[type="number"]').inputValue());
    if (!amount) {
      throw new Error('Mise journalière illisible');
    }
    const saved = this.page.waitForResponse(
      (response) => response.url().includes('/api/v1/credits/recoveries/batch') && response.request().method() === 'POST',
      { timeout: 30_000 },
    );
    await this.page.getByTestId('e2e-collect-send').click();
    const response = await saved;
    if (!response.ok()) {
      throw new Error(`Encaissement refusé (${response.status()}): ${await response.text()}`);
    }
    await expect(this.page.getByText('Encaissé', { exact: true }).or(this.page.getByText('encaissement(s) enregistré(s)'))).toBeVisible({ timeout: 20_000 });
    return amount;
  }
}
