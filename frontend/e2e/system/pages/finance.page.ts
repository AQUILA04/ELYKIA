import { expect, Page } from '@playwright/test';
import { fillFinanceCash } from '../helpers/ui-cash';
import { BasePage } from './base.page';

/** Dépenses et versement de caisse. */
export class FinancePage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async payExpense(amount: number, beneficiary: string, description: string, receipt: string): Promise<void> {
    await this.navigateTo('/finance/expenses');
    await expect(this.page.getByRole('button', { name: 'Enregistrer la dépense' })).toBeVisible({ timeout: 20_000 });
    const type = this.page.locator('select.finance-input').first();
    await expect(type.locator('option').first()).toBeAttached({ timeout: 15_000 });
    await type.selectOption({ index: 0 });
    await this.page.locator('label.finance-field', { hasText: 'Montant' }).locator('input').fill(String(amount));
    await this.page.locator('label.finance-field', { hasText: 'Bénéficiaire' }).locator('input').fill(beneficiary);
    await this.page.locator('label.finance-field', { hasText: 'Motif' }).locator('input').fill(description);
    await this.page.locator('label.finance-field', { hasText: 'Référence du reçu' }).locator('input').fill(receipt);
    await this.page.getByRole('button', { name: 'Enregistrer la dépense' }).click();
    await expect(this.page.getByText(beneficiary)).toBeVisible({ timeout: 20_000 });
  }

  async receiveDeposit(commercialUsername: string, amount: number): Promise<void> {
    await this.navigateTo('/finance/counter');
    await expect(this.page.getByRole('heading', { name: 'Recevoir un versement' })).toBeVisible({ timeout: 20_000 });
    const select = this.page.locator('select.finance-input').first();
    await expect(select.locator('option', { hasText: commercialUsername })).toBeAttached({ timeout: 20_000 });
    await select.selectOption(commercialUsername);
    await fillFinanceCash(this.page, amount);
    await this.page.getByRole('button', { name: 'Calculer la ventilation' }).click();
    await expect(this.page.getByRole('button', { name: 'Enregistrer le versement' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByRole('button', { name: 'Enregistrer le versement' }).click();
    await expect(this.page.getByText(/enregistr/i).first()).toBeVisible({ timeout: 20_000 });
  }
}
