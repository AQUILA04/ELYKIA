import { expect, Page } from '@playwright/test';
import { selectByVisibleText } from '../helpers/ui-cash';
import { BasePage } from './base.page';

/** Réceptions v2 (`/stock/receptions`). */
export class ReceptionPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async open(): Promise<void> {
    await this.navigateTo('/stock/receptions');
    await expect(this.page.getByRole('button', { name: 'Nouvelle réception' })).toBeVisible({ timeout: 20_000 });
  }

  async createFromPurchaseOrder(poReference: string, deliveryNote: string, invoice: string): Promise<string> {
    await this.open();
    await this.page.getByRole('button', { name: 'Nouvelle réception' }).click();
    await this.page.getByRole('button', { name: 'Depuis un bon de commande' }).click();
    const select = this.page.locator('section[aria-label="Nouvelle réception"] select').first();
    await selectByVisibleText(select, poReference);
    await this.page.getByRole('button', { name: 'Créer la réception' }).click();
    await expect(this.page.getByRole('button', { name: 'Soumettre au responsable' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByLabel('N° bon de livraison').fill(deliveryNote);
    await this.page.getByLabel('N° facture').fill(invoice);
    const reference = (await this.page.locator('section[aria-label="Réception sélectionnée"] h3').first().innerText())
      .split('·')[0]!
      .trim();
    await this.page.getByRole('button', { name: 'Enregistrer le brouillon' }).click().catch(() => {});
    return reference;
  }

  async createFree(
    supplierName: string,
    articleQuery: string,
    quantity: number,
    unitPrice: number,
    deliveryNote: string,
  ): Promise<string> {
    await this.open();
    await this.page.getByRole('button', { name: 'Nouvelle réception' }).click();
    await this.page.getByRole('button', { name: 'Sans bon de commande' }).click();
    const supplier = this.page.locator('section[aria-label="Nouvelle réception"] select').first();
    await selectByVisibleText(supplier, supplierName);
    await this.page.getByPlaceholder('Nom, marque, modèle…').fill(articleQuery);
    const hit = this.page
      .locator('section[aria-label="Nouvelle réception"] button.ely-btn--sm')
      .filter({ hasText: articleQuery })
      .first();
    await expect(hit).toBeVisible({ timeout: 15_000 });
    await hit.click();
    await this.page.locator('section[aria-label="Nouvelle réception"] input.stock-v2-qty').nth(0).fill(String(quantity));
    await this.page.locator('section[aria-label="Nouvelle réception"] input.stock-v2-qty').nth(1).fill(String(unitPrice));
    await this.page.getByRole('button', { name: 'Créer la réception' }).click();
    await expect(this.page.getByRole('button', { name: 'Soumettre au responsable' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByLabel('N° bon de livraison').fill(deliveryNote);
    const reference = (await this.page.locator('section[aria-label="Réception sélectionnée"] h3').first().innerText())
      .split('·')[0]!
      .trim();
    return reference;
  }

  async submitSelected(): Promise<void> {
    await this.page.getByRole('button', { name: 'Soumettre au responsable' }).click();
    await expect(this.page.getByText(/soumise|Soumis|en attente/i).first()).toBeVisible({ timeout: 20_000 });
  }

  async openByReference(reference: string): Promise<void> {
    await this.open();
    await this.page.getByLabel('Rechercher une réception').fill(reference);
    const row = this.page.locator('tr', { hasText: reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: 'Ouvrir' }).click();
    await expect(this.page.locator('section[aria-label="Réception sélectionnée"]')).toContainText(reference);
  }

  async validateSelected(): Promise<void> {
    const selected = this.page.locator('section[aria-label="Réception sélectionnée"]');
    const validate = this.page.getByRole('button', { name: "Valider l'entrée en stock" });
    await validate.click();
    await expect(selected.getByText('Validée · en stock')).toBeVisible({ timeout: 20_000 });
    await expect(validate).toHaveCount(0);
  }

  async downloadPdf(reference: string): Promise<void> {
    await this.open();
    const row = this.page.locator('tr', { hasText: reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    const downloadPromise = this.page.waitForEvent('download', { timeout: 20_000 }).catch(() => null);
    await row.getByRole('button', { name: 'PDF' }).click();
    await downloadPromise;
  }
}
