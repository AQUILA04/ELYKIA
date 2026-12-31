import { expect, Page } from '@playwright/test';

/**
 * Page Object de base pour l'admin web ELYKIA (Angular 21).
 * Centralise la gestion des toasts `ngx-sonner`, modales `AlertDialogComponent` (`@angular/cdk/dialog`),
 * panneaux `ng-select` et navigation dans le shell 3 colonnes.
 */
export class BasePage {
  constructor(protected readonly page: Page) {}

  async expectAppShellVisible(): Promise<void> {
    await expect(this.page.getByTestId('e2e-app-shell')).toBeVisible({ timeout: 20_000 });
  }

  async expectSuccessToast(pattern?: RegExp): Promise<void> {
    const toast = this.page.locator('[data-sonner-toast][data-type="success"], .toast-success').first();
    await expect(toast).toBeVisible({ timeout: 15_000 });
    if (pattern) {
      await expect(toast).toContainText(pattern);
    }
  }

  async expectErrorToast(pattern?: RegExp): Promise<void> {
    const toast = this.page.locator('[data-sonner-toast][data-type="error"], .toast-error').first();
    await expect(toast).toBeVisible({ timeout: 15_000 });
    if (pattern) {
      await expect(toast).toContainText(pattern);
    }
  }

  async confirmAlertDialog(): Promise<void> {
    const btn = this.page.getByTestId('elykia-alert-confirm').first();
    await expect(btn).toBeVisible({ timeout: 10_000 });
    await btn.click();
    await this.page.getByTestId('elykia-alert-dialog').waitFor({ state: 'hidden', timeout: 10_000 }).catch(() => {});
  }

  async cancelAlertDialog(): Promise<void> {
    const btn = this.page.getByTestId('elykia-alert-cancel').first();
    await expect(btn).toBeVisible({ timeout: 10_000 });
    await btn.click();
    await this.page.getByTestId('elykia-alert-dialog').waitFor({ state: 'hidden', timeout: 10_000 }).catch(() => {});
  }

  async selectNgOption(selector: string, optionText: string): Promise<void> {
    const host = this.page.locator(selector).first();
    await host.click();
    const input = host.locator('input');
    if (await input.isVisible().catch(() => false)) {
      await input.fill(optionText);
    }
    const option = this.page.locator('.ng-dropdown-panel .ng-option').filter({ hasText: optionText }).first();
    await expect(option).toBeVisible({ timeout: 10_000 });
    await option.click();
  }

  async navigateTo(route: string): Promise<void> {
    await this.page.addInitScript(() => {
      sessionStorage.setItem('elykia.skipRemoteConfig', '1');
      // Le rappel « opérations en attente » reste 5 minutes et recouvre les boutons d'enregistrement.
      sessionStorage.setItem('pending-ops-toast-shown', '1');
    });
    await this.page.goto(route);
    await this.page.waitForLoadState('domcontentloaded');
  }
}
