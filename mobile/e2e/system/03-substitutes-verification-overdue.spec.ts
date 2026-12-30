import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';

async function signIn(username: string, password = SEED_PASS): Promise<string> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return String(inner['accessToken'] ?? inner['token']);
}

test.describe('Mobile System — substitutes, secretary verification, overdue preview @layer-3', () => {
  test('commercial can read substitute availability and overdue preview requires a session', async () => {
    const token = await signIn(process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020');
    const articlesRes = await fetch(`${API_URL}/api/v1/articles/enabled?size=5`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(articlesRes.ok).toBe(true);
    const articlesBody = (await articlesRes.json()) as { data?: { content?: Array<{ id: number }> } | Array<{ id: number }> };
    const inner = articlesBody.data;
    const articles = Array.isArray(inner) ? inner : (inner?.content ?? []);
    if (articles.length > 0) {
      const substitutes = await fetch(
        `${API_URL}/api/v1/articles/${articles[0]!.id}/substitutes?channel=CREDIT&quantity=1`,
        { headers: { Authorization: `Bearer ${token}` } },
      );
      expect(substitutes.ok, `substitutes failed: ${substitutes.status}`).toBe(true);
    }

    const unauthPreview = await fetch(`${API_URL}/api/v1/tontines/members/1/overdue-credit-preview`);
    expect([401, 403]).toContain(unauthPreview.status);
  });

  test('the article bootstrap carries the substitute list used offline', async () => {
    const token = await signIn(process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020');
    const page = await fetch(
      `${API_URL}/api/v2/mobile/sync/bootstrap?entityType=ARTICLE&afterId=0&limit=20&snapshotCursor=0`,
      { headers: { Authorization: `Bearer ${token}` } },
    );
    expect(page.ok, `bootstrap ARTICLE failed: ${page.status}`).toBe(true);
    const body = (await page.json()) as { data?: { items: Array<{ payload: { substitutes?: unknown } }> } };
    const items = body.data?.items ?? [];
    expect(items.length).toBeGreaterThan(0);
    expect(items.every(item => Array.isArray(item.payload.substitutes))).toBe(true);
  });

  test('stock positions name articles by server id, the key used to deduct unsent sales', async () => {
    const username = process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020';
    const token = await signIn(username);
    const res = await fetch(
      `${API_URL}/api/v2/commercial-stocks/positions?commercialUsername=${username}&activityType=CREDIT&onlyPositive=false`,
      { headers: { Authorization: `Bearer ${token}` } },
    );
    expect(res.ok, `positions failed: ${res.status}`).toBe(true);
    const body = (await res.json()) as unknown;
    const positions = (Array.isArray(body) ? body : (body as { data: unknown[] }).data) as Array<{ articleId: unknown }>;
    expect(positions.every(position => typeof position.articleId === 'number')).toBe(true);
  });

  test('commercial cannot cancel a delivered tontine handover', async () => {
    const token = await signIn(process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020');
    const cancel = await fetch(`${API_URL}/api/v1/tontines/deliveries/999999991/cancel-delivered`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ reason: 'Tentative commerciale G12' }),
    });
    expect([401, 403, 404]).toContain(cancel.status);
  });

  test('commercial cannot open the secretary verification queue', async () => {
    const token = await signIn(process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020');
    const forbidden = await fetch(`${API_URL}/api/v1/clients/secretary-verification`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect([401, 403]).toContain(forbidden.status);
  });
});
