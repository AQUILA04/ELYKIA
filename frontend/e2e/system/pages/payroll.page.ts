import { expect, Page } from '@playwright/test';
import { BasePage } from './base.page';

/** Barèmes de commissions et préparation de paie. */
export class PayrollPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async selectWorkingAgency(agencyId: number): Promise<void> {
    await this.navigateTo('/home');
    const selector = this.page.getByTestId('e2e-agency-selector');
    await expect(selector).toBeVisible({ timeout: 20_000 });
    await selector.selectOption(String(agencyId));
    await expect(selector).toHaveValue(String(agencyId), { timeout: 20_000 });
  }

  async createAndActivateScale(code: string, name: string, jobRoleCode: string, effectiveFrom: string): Promise<void> {
    await this.navigateTo('/equipe/remuneration/scales');
    await expect(this.page.getByRole('heading', { name: 'Barèmes de commissions' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByRole('button', { name: 'Nouveau barème' }).click();
    await this.page.locator('input[name="code"]').fill(code);
    await this.page.locator('input[name="name"]').fill(name);
    await this.page.locator('input[name="jobRoleCode"]').fill(jobRoleCode);
    await this.page.locator('input[name="effectiveFrom"]').fill(effectiveFrom);
    await this.page.locator('input[name="recoveryRate"]').fill('2.5');
    await this.page.getByRole('button', { name: 'Créer le barème' }).click();
    const row = this.page.locator('tr', { hasText: code }).first();
    await expect(row).toBeVisible({ timeout: 20_000 });
    await row.getByRole('button', { name: 'Activer' }).click();
    await expect(row).toContainText(/ACTIVE|Actif/i, { timeout: 20_000 });
  }

  async preparePayroll(month: string): Promise<void> {
    await this.navigateTo('/equipe/payroll');
    await expect(this.page.getByRole('heading', { name: 'Campagnes de paie' })).toBeVisible({ timeout: 20_000 });
    await this.page.locator('input[name="targetMonth"]').fill(month);
    await this.page.getByRole('button', { name: 'Préparer la paie' }).click();
    await expect(this.page.locator('tr', { hasText: month }).first()).toBeVisible({ timeout: 30_000 });
  }
}
