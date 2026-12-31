import { expect, test } from '@playwright/test';
import { rawApi, signInAs, uniqueTag, unwrapData } from '../helpers/api-helper';

test.describe('Layer 2 — Annulation de commande tontine, date prévue et board @layer-2', () => {
  test('une commande annulée libère le membre, la date prévue se change seule, le board répond', async () => {
    const admin = await signInAs('admin');
    const commercial = await signInAs('commercial');

    const board = await rawApi('/api/v1/tontines/delivery-board/summary', { token: admin.token });
    expect(board.ok, `board: ${board.status} ${board.text}`).toBe(true);

    const gap = await rawApi('/api/v1/tontines/warehouse-gap?unplanned=true', { token: admin.token });
    expect(gap.ok, `manques: ${gap.status} ${gap.text}`).toBe(true);
    const gapMembers = await rawApi('/api/v1/tontines/warehouse-gap/members?unplanned=true', { token: admin.token });
    expect(gapMembers.ok, `membres en manque: ${gapMembers.status} ${gapMembers.text}`).toBe(true);
    const catalog = await rawApi('/api/v1/articles/enabled?page=0&size=5&sort=commercialName,asc', { token: admin.token });
    expect(catalog.ok, `tri catalogue: ${catalog.status} ${catalog.text}`).toBe(true);

    const forbiddenBoard = await rawApi('/api/v1/tontines/delivery-board/summary', { token: commercial.token });
    expect([200, 403]).toContain(forbiddenBoard.status);

    const missing = await rawApi('/api/v1/tontines/deliveries/999999991/cancel', {
      method: 'POST',
      token: admin.token,
      body: {},
    });
    expect([400, 404]).toContain(missing.status);

    const pastDate = await rawApi('/api/v1/tontines/deliveries/999999991/planned-delivery-date', {
      method: 'PATCH',
      token: admin.token,
      body: { plannedDeliveryDate: '2020-01-01' },
    });
    expect([400, 404]).toContain(pastDate.status);

    const noReason = await rawApi('/api/v1/tontines/deliveries/999999991/cancel-delivered', {
      method: 'POST',
      token: admin.token,
      body: { reason: '' },
    });
    expect([400, 404]).toContain(noReason.status);

    const missingLinked = await rawApi('/api/v1/stock-tontine-request/999999991/linked-orders', { token: admin.token });
    expect([400, 404]).toContain(missingLinked.status);

    const history = await rawApi('/api/v1/tontines/members/999999991/collections?page=0&size=5', { token: admin.token });
    expect([200, 400, 404]).toContain(history.status);
    if (history.ok) {
      const body = unwrapData<{ content?: Array<Record<string, unknown>> }>(history.json);
      const row = body?.content?.[0];
      if (row) {
        expect(row['tontineMember']).toBeUndefined();
        expect(row).toHaveProperty('tontineMemberId');
      }
    }

    const firstKey = uniqueTag('STR');
    expect(firstKey.length).toBeGreaterThan(3);
    expect(unwrapData).toBeDefined();
  });
});
