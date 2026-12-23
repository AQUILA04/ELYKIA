import { expect, Page } from '@playwright/test';
import { selectArticleInSelector } from '../../fixtures/ui-helpers';
import { rawApi, unwrapList } from '../helpers/api-helper';
import { BasePage } from './base.page';

export interface CommercialRequestRef {
  id: number;
  reference: string;
}

/** Demandes de sortie, préparation et remise. */
export class CommercialStockPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async createRequest(
    commercialUsername: string,
    articleLabel: string,
    quantity: number,
    articleId?: number,
  ): Promise<void> {
    await this.navigateTo('/stock/request/create');
    await expect(this.page.getByTestId('e2e-stock-request-form')).toBeVisible({ timeout: 20_000 });
    await this.selectNgOption('[data-testid="e2e-stock-request-collector"]', commercialUsername);
    await selectArticleInSelector(this.page, 0, articleLabel, quantity, articleId);
    await this.page.getByTestId('e2e-stock-request-submit').click();
    await expect(this.page).not.toHaveURL(/\/request\/create/, { timeout: 30_000 });
  }

  async latestRequest(token: string, commercialUsername: string): Promise<CommercialRequestRef> {
    const res = await rawApi(
      `/api/v2/commercial-stock-requests?commercialUsername=${encodeURIComponent(commercialUsername)}&page=0&size=10&sort=id,desc`,
      { token },
    );
    if (!res.ok) {
      throw new Error(`Liste des demandes impossible: ${res.status} ${res.text}`);
    }
    const rows = unwrapList<{ id: number; reference: string }>(res.data);
    const found = rows[0];
    if (!found?.id || !found.reference) {
      throw new Error(`Aucune demande pour ${commercialUsername}: ${res.text}`);
    }
    return { id: found.id, reference: found.reference };
  }

  async openStage(stageLabel: string, reference: string): Promise<void> {
    await this.navigateTo('/stock/demandes');
    await this.page.getByRole('tablist', { name: 'Étapes des demandes' }).getByRole('button', { name: new RegExp(stageLabel) }).click();
    await this.page.getByLabel('Rechercher une demande').fill(reference);
    await expect(this.page.locator('tr', { hasText: reference }).first()).toBeVisible({ timeout: 20_000 });
  }

  async validateReference(reference: string): Promise<void> {
    await this.openStage('À valider', reference);
    const row = this.page.locator('tr', { hasText: reference }).first();
    await row.getByRole('button', { name: 'Valider' }).click();
    await expect(row).toHaveCount(0, { timeout: 20_000 });
  }

  async prepareAndHandOver(reference: string, receivedBy: string, quantity: number): Promise<void> {
    await this.openStage('À préparer', reference);
    const row = this.page.locator('tr', { hasText: reference }).first();
    await row.getByRole('link', { name: 'Préparer' }).click();
    await expect(this.page.getByRole('button', { name: 'Bon de préparation' })).toBeVisible({ timeout: 20_000 });
    const picked = this.page.locator('input[aria-label^="Prélevé"]').first();
    await expect(picked).toBeVisible({ timeout: 15_000 });
    await picked.fill(String(quantity));
    await this.page.getByRole('button', { name: 'Marquer préparée' }).click();
    await expect(this.page.getByLabel('Reçu par')).toBeVisible({ timeout: 20_000 });
    await this.page.getByLabel('Reçu par').fill(receivedBy);
    await this.page.getByRole('button', { name: 'Remettre' }).click();
    await expect(this.page).toHaveURL(/\/stock\/demandes/, { timeout: 20_000 });
    await expect(this.page.getByRole('button', { name: /Remises/ })).toBeVisible({ timeout: 20_000 });
  }

  async downloadPickingList(): Promise<void> {
    const downloadPromise = this.page.waitForEvent('download', { timeout: 15_000 }).catch(() => null);
    await this.page.getByRole('button', { name: 'Bon de préparation' }).click();
    await downloadPromise;
  }
}
