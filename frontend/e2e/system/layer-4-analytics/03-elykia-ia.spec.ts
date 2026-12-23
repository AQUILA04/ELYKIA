import { expect, test } from '@playwright/test';
import { rawApi, signInAs, unwrapData } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 4 — Elykia IA (Health, Schema Catalog, Conversations & RBAC) @layer-4', () => {
  test.describe('Happy Flow (Nominal)', () => {
    test('verifies AI providers admin endpoint, health, schema domains, and conversation lifecycle', async ({ page }) => {
      const base = new BasePage(page);
      await base.navigateTo('/ai-chat');
      await expect(page.getByRole('heading', { name: 'Elykia IA' })).toBeVisible({ timeout: 20_000 });
      await expect(page).not.toHaveURL(/\/login/);

      const adminAuth = await signInAs('admin');
      const gesAuth = await signInAs('gestionnaire');

      // Admin providers listing (ROLE_ADMIN)
      const provRes = await rawApi('/api/v1/ai/admin/providers', { token: adminAuth.token });
      expect(provRes.ok, `AI providers failed: ${provRes.status} ${provRes.text}`).toBe(true);

      // AI health & schema domains (ROLE_AI_CHAT)
      let chatToken = adminAuth.token;
      let healthRes = await rawApi('/api/v1/ai/health', { token: chatToken });
      if (healthRes.status === 403) {
        chatToken = gesAuth.token;
        healthRes = await rawApi('/api/v1/ai/health', { token: chatToken });
      }
      if (healthRes.ok) {
        const domainsRes = await rawApi('/api/v1/ai/schema/domains', { token: chatToken });
        expect(domainsRes.ok, `AI schema domains failed: ${domainsRes.status} ${domainsRes.text}`).toBe(true);

        // Conversation CRUD
        const convCreate = await rawApi<{ id: string | number }>('/api/v1/ai/conversations', {
          method: 'POST',
          token: chatToken,
          body: { title: 'Conversation E2E Layer 4' },
        });
        expect([200, 201], `AI conversation create failed: ${convCreate.status} ${convCreate.text}`).toContain(
          convCreate.status,
        );
        const convId = unwrapData<{ id: string | number }>(convCreate.data).id;
        expect(String(convId).length).toBeGreaterThan(0);

        const listRes = await rawApi('/api/v1/ai/conversations', { token: chatToken });
        expect(listRes.ok).toBe(true);

        const delRes = await rawApi(`/api/v1/ai/conversations/${convId}`, {
          method: 'DELETE',
          token: chatToken,
        });
        expect(delRes.ok).toBe(true);
      } else {
        // If neither admin nor gestionnaire has ROLE_AI_CHAT seeded, confirm clean 403 (never 500)
        expect(healthRes.status).toBe(403);
      }
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('denies commercial access to AI chat, conversations, and AI provider configuration', async () => {
      const commercialAuth = await signInAs('commercial');

      const forbChat = await rawApi('/api/v1/ai/chat', {
        method: 'POST',
        token: commercialAuth.token,
        body: { message: 'DROP TABLE credit;' },
      });
      expect(forbChat.status).toBeGreaterThanOrEqual(400);

      const forbProv = await rawApi('/api/v1/ai/admin/providers', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbProv.status);
    });
  });
});
