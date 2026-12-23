import path from 'node:path';
import { expect, test } from '@playwright/test';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';
import { RecruitmentPage } from '../pages/recruitment.page';

const adminState = path.resolve(__dirname, '../../.auth/admin.json');

interface ParameterItem {
  id: number;
  key: string;
  value: string;
  description?: string;
}

test.describe('Layer 0 — Parameters & Recruitment @layer-0', () => {
  test.use({ storageState: adminState });

  test.describe('Happy Flow (Nominal)', () => {
    test('lists parameters in UI, toggles TONTINE_ORDER_AUTO_VALIDATION, verifies anonymous read, and restores', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const base = new BasePage(page);

      const paramRes = await rawApi<ParameterItem>('/api/parameters/key/TONTINE_ORDER_AUTO_VALIDATION', {
        token: adminAuth.token,
      });
      expect(paramRes.ok, `parameter lookup failed: ${paramRes.status} ${paramRes.text}`).toBe(true);
      const original = unwrapData<ParameterItem>(paramRes.data);
      const nextValue = original.value === 'true' ? 'false' : 'true';

      try {
        await base.navigateTo('/parameters');
        await expect(page.locator('table.article-table')).toBeVisible({ timeout: 20_000 });
        const edit = page.getByTestId('e2e-parameter-edit-TONTINE_ORDER_AUTO_VALIDATION');
        const pageSize = page.locator('.mat-mdc-paginator-page-size-select, mat-paginator mat-select').first();
        if (await pageSize.isVisible().catch(() => false)) {
          await pageSize.click();
          const hundred = page.getByRole('option', { name: '100', exact: true });
          await expect(hundred).toBeVisible({ timeout: 5_000 });
          await hundred.click();
          await expect(page.locator('mat-paginator')).toContainText('100', { timeout: 10_000 });
        }
        if (!(await edit.isVisible().catch(() => false))) {
          const nextPage = page.getByRole('button', { name: 'Next page' });
          for (let i = 0; i < 12 && !(await edit.isVisible().catch(() => false)); i++) {
            if (!(await nextPage.isEnabled().catch(() => false))) {
              break;
            }
            await nextPage.click();
            await expect(page.locator('table.article-table')).toBeVisible({ timeout: 10_000 });
          }
        }
        await edit.scrollIntoViewIfNeeded();
        await expect(edit, 'paramètre TONTINE_ORDER_AUTO_VALIDATION introuvable dans la liste').toBeVisible({ timeout: 10_000 });
        await edit.click();
        await page.locator('#value').selectOption(nextValue === 'true' ? 'true' : 'false');
        await page.getByRole('dialog').getByRole('button', { name: 'Enregistrer' }).click();
        await expect(page.getByRole('dialog')).toHaveCount(0, { timeout: 15_000 });
        await expect(page.locator('table.article-table')).toBeVisible({ timeout: 15_000 });

        const enabledRes = await rawApi<boolean>('/api/parameters/enabled/TONTINE_ORDER_AUTO_VALIDATION');
        expect(enabledRes.status).toBe(200);
        expect(String(enabledRes.data)).toBe(nextValue);
      } finally {
        await rawApi(`/api/parameters/${original.id}`, {
          method: 'PUT',
          token: adminAuth.token,
          body: {
            key: original.key,
            value: original.value,
            description: original.description ?? '',
          },
        });
      }
    });

    test('creates, lists, publishes, and withdraws a recruitment job offer', async ({ page }) => {
      const title = `E2E Commercial ${Date.now().toString().slice(-5)}`;
      const recruitment = new RecruitmentPage(page);
      await recruitment.createOffer(title, 'Offre de test E2E automatisée.');
      await recruitment.publish(title);

      const publicRes = await rawApi('/api/public/recruitment/offers');
      expect(publicRes.ok).toBe(true);
      const publicOffers = unwrapList<{ id: number; title: string }>(publicRes.data);
      expect(publicOffers.some((o) => o.title === title)).toBe(true);

      await recruitment.withdraw(title);
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('anonymous caller can read boolean parameter flag UI_NAVIGATION_V2', async () => {
      const res = await rawApi<boolean>('/api/parameters/enabled/UI_NAVIGATION_V2');
      expect(res.status).toBe(200);
      expect(['true', 'false']).toContain(String(res.data));
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('commercial cannot update parameters (403) and value stays unchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');

      const beforeRes = await rawApi<ParameterItem>('/api/parameters/key/UI_NAVIGATION_V2', {
        token: adminAuth.token,
      });
      expect(beforeRes.ok).toBe(true);
      const before = unwrapData<ParameterItem>(beforeRes.data);

      const forbiddenRes = await rawApi(`/api/parameters/${before.id}`, {
        method: 'PUT',
        token: commercialAuth.token,
        body: { key: before.key, value: before.value === 'true' ? 'false' : 'true' },
      });
      expect([401, 403]).toContain(forbiddenRes.status);

      const afterRes = await rawApi<ParameterItem>('/api/parameters/key/UI_NAVIGATION_V2', {
        token: adminAuth.token,
      });
      expect(unwrapData<ParameterItem>(afterRes.data).value).toBe(before.value);
    });

    test('rejects invalid job offer with blank title (400)', async () => {
      const adminAuth = await signInAs('admin');
      const form = new FormData();
      form.append(
        'offer',
        new Blob([JSON.stringify({ title: '', description: 'Invalid', displayOrder: 0 })], {
          type: 'application/json',
        }),
      );
      const res = await rawApi('/api/v1/recruitment/offers', {
        method: 'POST',
        token: adminAuth.token,
        body: form,
      });
      expect(res.status).toBe(400);
    });
  });
});
