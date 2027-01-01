import { expect, test } from '@playwright/test';
import { rawApi, signInAs, unwrapData } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 4 — Audit d’activité mobile terrain (Commercial & RM) @layer-4', () => {
  test.describe('Happy Flow (Nominal)', () => {
    test('ingests authenticated mobile offline events and verifies /audit/mobile UI, filters and session timeline', async ({ page }) => {
      const adminAuth = await signInAs('admin');
      const promoterAuth = await signInAs('promoter');

      const sessionId = `e2e-sess-${Date.now()}`;
      const eventId = crypto.randomUUID();
      const ingestRes = await rawApi<{ accepted: number; received: number }>('/api/v2/mobile/activity-logs', {
        method: 'POST',
        token: promoterAuth.token,
        body: {
          events: [
            {
              eventId,
              occurredAt: new Date().toISOString(),
              category: 'BUSINESS',
              eventType: 'RECOVERY_RECORDED',
              entityType: 'RECOVERY',
              entityUid: 'e2e-rec-uid-001',
              offline: true,
              deviceId: 'e2e-dev-mobile-1',
              sessionId,
              platform: 'android',
              appVersion: '3.20.0',
              screen: '/tabs/recovery',
              message: 'Recouvrement terrain hors ligne E2E',
              metadata: { amount: 15000, password: 'must-be-stripped' },
            },
          ],
        },
      });
      expect(ingestRes.ok, `Mobile activity ingest failed: ${ingestRes.status} ${ingestRes.text}`).toBe(true);
      expect(unwrapData<{ accepted: number }>(ingestRes.data).accepted).toBe(1);

      // Admin search + summary + session timeline API
      const searchRes = await rawApi<{ content: Array<{ eventId: string; offline: boolean; metadata?: Record<string, unknown> }> }>(
        `/api/v1/mobile-activity-logs?sessionId=${encodeURIComponent(sessionId)}&offline=true`,
        { token: adminAuth.token },
      );
      expect(searchRes.ok, `Mobile activity search failed: ${searchRes.status} ${searchRes.text}`).toBe(true);
      const pageData = unwrapData<{ content: Array<{ eventId: string; offline: boolean; metadata?: Record<string, unknown> }> }>(searchRes.data);
      expect(pageData.content.some((e) => e.eventId === eventId && e.offline === true)).toBe(true);
      const recorded = pageData.content.find((e) => e.eventId === eventId);
      expect(recorded?.metadata?.['password']).toBeUndefined();

      const summaryRes = await rawApi<{ totalEvents: number; offlineEventCount: number }>(
        `/api/v1/mobile-activity-logs/summary?sessionId=${encodeURIComponent(sessionId)}`,
        { token: adminAuth.token },
      );
      expect(summaryRes.ok).toBe(true);
      expect(unwrapData<{ offlineEventCount: number }>(summaryRes.data).offlineEventCount).toBeGreaterThanOrEqual(1);

      const timelineRes = await rawApi<Array<{ eventId: string }>>(
        `/api/v1/mobile-activity-logs/sessions/${encodeURIComponent(sessionId)}`,
        { token: adminAuth.token },
      );
      expect(timelineRes.ok).toBe(true);
      expect(unwrapData<Array<{ eventId: string }>>(timelineRes.data).length).toBeGreaterThanOrEqual(1);

      // UI verification on /audit/mobile
      const base = new BasePage(page);
      await base.navigateTo('/audit/mobile');
      await expect(page.getByTestId('e2e-mobile-activity-audit-page')).toBeVisible({ timeout: 20_000 });
      await expect(page.getByRole('heading', { name: 'Journal mobile terrain' })).toBeVisible();
    });
  });

  test.describe('RBAC & Refusal (Invariant)', () => {
    test('forbids promoter without ROLE_AUDIT from reading /api/v1/mobile-activity-logs', async () => {
      const promoterAuth = await signInAs('promoter');
      const forbiddenRes = await rawApi('/api/v1/mobile-activity-logs', { token: promoterAuth.token });
      expect(forbiddenRes.status).toBe(403);
    });
  });
});
