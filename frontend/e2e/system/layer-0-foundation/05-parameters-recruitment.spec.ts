import path from 'node:path';
import { expect, test } from '@playwright/test';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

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

        const updateRes = await rawApi(`/api/parameters/${original.id}`, {
          method: 'PUT',
          token: adminAuth.token,
          body: {
            key: original.key,
            value: nextValue,
            description: original.description ?? '',
          },
        });
        expect(updateRes.ok).toBe(true);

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

    test('creates, lists, publishes, and withdraws a recruitment job offer', async () => {
      const adminAuth = await signInAs('admin');
      const title = `E2E Commercial ${Date.now().toString().slice(-5)}`;

      const form = new FormData();
      form.append(
        'offer',
        new Blob(
          [
            JSON.stringify({
              title,
              description: 'Offre de test E2E automatisée.',
              highlights: ['Autonomie', 'Terrain'],
              displayOrder: 1,
            }),
          ],
          { type: 'application/json' },
        ),
      );

      const createRes = await rawApi('/api/v1/recruitment/offers', {
        method: 'POST',
        token: adminAuth.token,
        body: form,
      });
      expect(createRes.status, `offer create failed: ${createRes.status} ${createRes.text}`).toBe(201);
      const offer = unwrapData<{ id: number }>(createRes.data);

      const publishRes = await rawApi(`/api/v1/recruitment/offers/${offer.id}/publish`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(publishRes.ok).toBe(true);

      const publicRes = await rawApi('/api/public/recruitment/offers');
      expect(publicRes.ok).toBe(true);
      const publicOffers = unwrapList<{ id: number; title: string }>(publicRes.data);
      expect(publicOffers.some((o) => o.id === offer.id)).toBe(true);

      const withdrawRes = await rawApi(`/api/v1/recruitment/offers/${offer.id}/withdraw`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(withdrawRes.ok).toBe(true);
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
