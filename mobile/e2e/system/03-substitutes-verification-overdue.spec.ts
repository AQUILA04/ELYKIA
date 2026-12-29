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
