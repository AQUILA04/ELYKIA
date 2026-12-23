import { expect, Page } from '@playwright/test';
import { BasePage } from './base.page';

export class PosPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async sellWalkIn(
    articleQuery: string,
    quantity: number,
    customerName: string,
  ): Promise<{ reference: string; authenticityCode: string; total: number }> {
    await this.navigateTo('/sales/pos');
    await expect(this.page.getByRole('heading', { name: 'Point de vente' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByPlaceholder('Nom affiché sur le ticket').fill(customerName);
    await this.page.getByPlaceholder('Nom commercial').fill(articleQuery);
    const hit = this.page.locator('.sale-row').filter({ hasText: articleQuery }).first();
    await expect(hit).toBeVisible({ timeout: 20_000 });
    await hit.getByRole('button', { name: 'Ajouter' }).click();
    if (quantity > 1) {
      await this.page.locator('table input.sale-input').first().fill(String(quantity));
    }
    const payment = this.page.locator('label', { hasText: 'Montant (F)' }).locator('input');
    const current = Number((await payment.inputValue()) || '0');
    const totalText = await this.page.locator('body').innerText();
    const parsed = Number((totalText.match(/Total[^\d]*(\d[\d\s]*)/)?.[1] ?? String(current)).replace(/\s/g, ''));
    const total = current > 0 ? current : parsed;
    if (!(Number(await payment.inputValue()) > 0) && total > 0) {
      await payment.fill(String(total));
    }
    await this.page.getByRole('button', { name: 'Encaisser' }).click();
    const ticket = this.page.locator('section.sale-card').filter({ hasText: 'Ticket' });
    await expect(ticket).toBeVisible({ timeout: 20_000 });
    const text = await ticket.innerText();
    const reference = text.match(/Ticket\s+(\S+)/)?.[1] ?? '';
    const authenticityCode = text.match(/ELY-[A-Z0-9-]+/)?.[0] ?? '';
    return { reference, authenticityCode, total: total || current };
  }

  async deliver(reference: string): Promise<void> {
    await this.navigateTo('/sales/deliveries');
    const row = this.page.locator('tr', { hasText: reference }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: 'Remettre' }).click();
    await expect(this.page.getByText(`Vente ${reference} remise au client.`)).toBeVisible({ timeout: 20_000 });
    await expect(this.page.locator('tr', { hasText: reference })).toHaveCount(0, { timeout: 20_000 });
  }
}
