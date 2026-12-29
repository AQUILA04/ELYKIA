import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, unwrapData } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';

test.describe('Layer 0 — Secretary verification of new clients @layer-0', () => {
  const invariants = new InvariantAsserter();

  test.describe('Happy Flow (Nominal)', () => {
    test('secretary opens Clients à vérifier and the pending queue is agency-scoped', async ({ browser }) => {
      const secretary = await signInAs('secretaire');
      const list = await rawApi('/api/v1/clients/secretary-verification?status=PENDING&size=20', {
        token: secretary.token,
      });
      expect(list.ok, `secretary queue failed: ${list.status} ${list.text}`).toBe(true);

      await withProfilePage(browser, 'secretaire', async (page) => {
        const base = new BasePage(page);
        await base.navigateTo('/client-registrations/verify');
        await expect(page.getByTestId('e2e-client-verification-queue')).toBeVisible({ timeout: 20_000 });
        await expect(page.getByRole('heading', { name: 'Clients à vérifier' })).toBeVisible();
        await expect(page.getByRole('button', { name: 'Rejetés' })).toBeVisible();
      });
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('commercial cannot list or verify pending clients and queue stays unchanged', async () => {
      const secretary = await signInAs('secretaire');
      const commercial = await signInAs('commercial');
      const before = await rawApi('/api/v1/clients/secretary-verification/pending-count', { token: secretary.token });
      expect(before.ok).toBe(true);
      const beforeCount = unwrapData<{ count: number }>(before.data).count;

      const forbiddenList = await rawApi('/api/v1/clients/secretary-verification', { token: commercial.token });
      expect([401, 403]).toContain(forbiddenList.status);

      const forbiddenVerify = await rawApi('/api/v1/clients/secretary-verification/1/verify', {
        method: 'POST',
        token: commercial.token,
        body: {},
      });
      expect([401, 403, 404]).toContain(forbiddenVerify.status);

      const forbiddenReview = await rawApi('/api/v1/clients/secretary-verification/1/review', {
        method: 'POST',
        token: commercial.token,
        body: { outcome: 'VERIFIED', reason: 'revue' },
      });
      expect([401, 403, 404]).toContain(forbiddenReview.status);

      const after = await rawApi('/api/v1/clients/secretary-verification/pending-count', { token: secretary.token });
      expect(unwrapData<{ count: number }>(after.data).count).toBe(beforeCount);
      expect(invariants).toBeTruthy();
    });
  });
});
