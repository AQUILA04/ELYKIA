import { expect, Page } from '@playwright/test';
import { BasePage } from './base.page';

/** Annuaire personnel, fiche collaborateur et contrat. */
export class StaffPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async createCollaborator(firstName: string, lastName: string, phone: string): Promise<void> {
    await this.navigateTo('/equipe/personnel');
    await expect(this.page.getByRole('heading', { name: 'Personnel & Contrats' })).toBeVisible({ timeout: 20_000 });
    await this.page.getByRole('button', { name: 'Nouveau collaborateur' }).click();
    await this.page.locator('input[name="firstName"]').fill(firstName);
    await this.page.locator('input[name="lastName"]').fill(lastName);
    await this.page.locator('input[name="phoneNumber"]').fill(phone);
    const jobRole = this.page.locator('select[name="jobRoleCode"]');
    await expect(jobRole.locator('option')).not.toHaveCount(0, { timeout: 15_000 });
    const commercial = jobRole.locator('option[value="COMMERCIAL"]');
    if (await commercial.count()) {
      await jobRole.selectOption('COMMERCIAL');
    } else {
      await jobRole.selectOption({ index: 0 });
    }
    await this.page.getByRole('button', { name: 'Enregistrer la fiche' }).click();
    await expect(this.page.getByRole('button', { name: 'Enregistrer la fiche' })).toHaveCount(0, { timeout: 15_000 });
    await this.page.getByPlaceholder('Rechercher par nom, matricule ou téléphone...').fill(lastName);
    await expect(this.page.locator('tr', { hasText: lastName }).first()).toBeVisible({ timeout: 20_000 });
  }

  async createAndActivateContract(lastName: string, salary: number, startDate: string): Promise<void> {
    const row = this.page.locator('tr', { hasText: lastName }).first();
    const matricule = (await row.locator('code').innerText()).trim();
    await row.getByRole('button', { name: 'Contrat' }).click();
    await expect(this.page.getByRole('heading', { name: new RegExp(`Nouveau contrat`) })).toBeVisible({ timeout: 15_000 });
    await this.page.locator('select[name="remunerationMode"]').selectOption('FIXED_ONLY');
    await this.page.locator('input[name="baseSalary"]').fill(String(salary));
    await this.page.locator('input[name="startDate"]').fill(startDate);
    await this.page.getByRole('button', { name: 'Créer brouillon' }).click();
    const contractRow = this.page.locator('tr', { hasText: matricule }).filter({ hasText: 'DRAFT' }).first();
    await expect(contractRow.getByRole('button', { name: 'Valider & Activer' })).toBeVisible({ timeout: 20_000 });
    await contractRow.getByRole('button', { name: 'Valider & Activer' }).click();
    await expect(this.page.locator('tr', { hasText: matricule }).filter({ hasText: 'ACTIVE' }).first()).toBeVisible({
      timeout: 20_000,
    });
  }
}
