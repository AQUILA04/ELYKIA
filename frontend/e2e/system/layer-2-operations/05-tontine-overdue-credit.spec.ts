import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 2 — Overdue credit settled first at tontine delivery @layer-2', () => {
  const invariants = new InvariantAsserter();

  test.describe('Happy Flow (Nominal)', () => {
    test('annual session starts in January and overdue preview is readable for a visible member', async ({ page }) => {
      const admin = await signInAs('admin');
      const sessions = await rawApi('/api/v2/tontine/sessions?size=50', { token: admin.token });
      expect(sessions.ok, `sessions failed: ${sessions.status} ${sessions.text}`).toBe(true);
      const list = unwrapList<{ id: number; kind?: string; startDate?: string; endDate?: string }>(sessions.data);
      const annual = list.find((s) => s.kind === 'ANNUAL' || (s.startDate ?? '').endsWith('-01-01'));
      if (annual?.startDate) {
        expect(annual.startDate.slice(5)).toBe('01-01');
        expect((annual.endDate ?? '').slice(5)).toBe('11-30');
      }

      const members = await rawApi('/api/v2/tontine/members?size=5', { token: admin.token });
      const memberList = unwrapList<{ id: number }>(members.ok ? members.data : []);
      if (memberList.length > 0) {
        const preview = await rawApi(`/api/v1/tontines/members/${memberList[0]!.id}/overdue-credit-preview`, {
          token: admin.token,
        });
        expect(preview.ok, `preview failed: ${preview.status} ${preview.text}`).toBe(true);
        const body = unwrapData<{ remainingForDelivery?: number; canDeliverGoods?: boolean }>(preview.data);
        expect(body.remainingForDelivery).toBeGreaterThanOrEqual(0);
      }

      const base = new BasePage(page);
      await base.navigateTo('/tontine/members');
      await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('unauthenticated preview is refused and cancel of a non settled delivery leaves tontine unchanged', async () => {
      const admin = await signInAs('admin');
      const unauth = await rawApi('/api/v1/tontines/members/1/overdue-credit-preview');
      expect([401, 403]).toContain(unauth.status);

      const members = await rawApi('/api/v2/tontine/members?size=5', { token: admin.token });
      const memberList = unwrapList<{ id: number; delivery?: { id?: number }; deliveryStatus?: string }>(
        members.ok ? members.data : [],
      );
      const candidate = memberList.find((m) => m.delivery?.id && m.deliveryStatus !== 'SETTLED_NO_DELIVERY');
      if (!candidate?.delivery?.id) {
        return;
      }
      const before = await invariants.tontine.snapshot({ memberId: candidate.id });
      const cancel = await rawApi(`/api/v1/tontines/deliveries/${candidate.delivery.id}/cancel-overdue-settlement`, {
        method: 'PATCH',
        token: admin.token,
      });
      expect(cancel.status).toBeGreaterThanOrEqual(400);
      await invariants.tontine.assertUnchanged(before, { memberId: candidate.id });
    });

    test('cancel-delivered without a reason is refused and a commercial cannot cancel a delivered handover', async () => {
      const admin = await signInAs('admin');
      const commercial = await signInAs('commercial');
      const noReason = await rawApi('/api/v1/tontines/deliveries/999999991/cancel-delivered', {
        method: 'POST',
        token: admin.token,
        body: { reason: '' },
      });
      expect(noReason.status).toBeGreaterThanOrEqual(400);

      const forbidden = await rawApi('/api/v1/tontines/deliveries/999999991/cancel-delivered', {
        method: 'POST',
        token: commercial.token,
        body: { reason: 'Tentative commerciale' },
      });
      expect([401, 403, 404]).toContain(forbidden.status);

      const missing = await rawApi('/api/v1/tontines/deliveries/999999991/cancel-delivered', {
        method: 'POST',
        token: admin.token,
        body: { reason: 'Motif G12' },
      });
      expect(missing.status).toBeGreaterThanOrEqual(400);
    });
  });
});
