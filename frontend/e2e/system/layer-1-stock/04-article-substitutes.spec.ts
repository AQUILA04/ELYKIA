import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, resolveDefaultAgencyAndArticle, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';

test.describe('Layer 1 — Article substitutes of the same type @layer-1', () => {
  const invariants = new InvariantAsserter();

  test.describe('Happy Flow (Nominal)', () => {
    test('manager configures a same-type substitute and the article sheet shows it', async ({ browser }) => {
      const admin = await signInAs('admin');
      const { articleId } = await resolveDefaultAgencyAndArticle(admin.token);
      const sourceRes = await rawApi<{ id: number; type?: string }>(`/api/v1/articles/${articleId}`, { token: admin.token });
      expect(sourceRes.ok, `article read failed: ${sourceRes.status} ${sourceRes.text}`).toBe(true);
      const source = unwrapData<{ id: number; type?: string }>(sourceRes.data);

      const enabled = await rawApi(`/api/v1/articles/enabled?size=50`, { token: admin.token });
      const articles = unwrapList<{ id: number; type?: string }>(enabled.data);
      const substitute = articles.find((a) => a.id !== articleId && (!source.type || a.type === source.type));
      expect(substitute, 'need a second article of the same type').toBeTruthy();

      const before = await invariants.stock.snapshot({ agencyId: (await resolveDefaultAgencyAndArticle(admin.token)).agencyId, articleId });

      const save = await rawApi(`/api/v1/articles/${articleId}/substitutes`, {
        method: 'PUT',
        token: admin.token,
        body: { substituteArticleIds: [substitute!.id] },
      });
      expect(save.ok, `substitute save failed: ${save.status} ${save.text}`).toBe(true);

      const configured = await rawApi(`/api/v1/articles/${articleId}/substitutes/configured`, { token: admin.token });
      expect(configured.ok).toBe(true);
      const rows = unwrapList<{ articleId: number }>(configured.data);
      expect(rows.some((row) => row.articleId === substitute!.id)).toBe(true);

      await withProfilePage(browser, 'gestionnaire', async (page) => {
        const base = new BasePage(page);
        await base.navigateTo(`/article/details/${articleId}`);
        await expect(page.getByTestId('e2e-article-substitutes')).toBeVisible({ timeout: 20_000 });
      });

      await invariants.stock.assertUnchanged(before);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('commercial cannot replace substitutes and warehouse stock stays unchanged', async () => {
      const admin = await signInAs('admin');
      const commercial = await signInAs('commercial');
      const { agencyId, articleId } = await resolveDefaultAgencyAndArticle(admin.token);
      const before = await invariants.stock.snapshot({ agencyId, articleId });

      const forbidden = await rawApi(`/api/v1/articles/${articleId}/substitutes`, {
        method: 'PUT',
        token: commercial.token,
        body: { substituteArticleIds: [] },
      });
      expect([401, 403]).toContain(forbidden.status);
      await invariants.stock.assertUnchanged(before);
    });
  });
});
