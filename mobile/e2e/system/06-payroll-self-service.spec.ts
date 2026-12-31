import { workingAgencyHeader } from '../../../frontend/e2e/fixtures/working-agency';
import { expect, test } from '@playwright/test';

const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
const SEED_PASS = process.env['E2E_COMMERCIAL_PASSWORD'] ?? 'elykia_e2e_seed';
const ADMIN_PASS = process.env['E2E_ADMIN_PASSWORD'] ?? SEED_PASS;

async function signIn(username: string, password = SEED_PASS): Promise<{ token: string; id?: number }> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  expect(res.ok, `signin failed for ${username}: ${res.status} ${text}`).toBe(true);
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  return {
    token: String(inner['accessToken'] ?? inner['token']),
    id: typeof inner['id'] === 'number' ? inner['id'] : undefined,
  };
}

function unwrap<T>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in (payload as Record<string, unknown>)) {
    const inner = (payload as { data: T }).data;
    if (inner !== undefined) return inner;
  }
  return payload as T;
}

async function api(path: string, token: string, init: RequestInit = {}): Promise<{ ok: boolean; status: number; text: string; data: unknown }> {
  const write = !!init.method && init.method !== 'GET';
  const res = await fetch(`${API_URL}${path}`, {
    ...init,
    headers: {
      ...(write ? await workingAgencyHeader(API_URL, token) : {}),
      Authorization: `Bearer ${token}`,
      ...(init.body ? { 'Content-Type': 'application/json' } : {}),
      ...(init.headers ?? {}),
    },
  });
  const text = await res.text();
  let data: unknown = text;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { ok: res.ok, status: res.status, text, data };
}

async function ensureStaffProfile(commercialToken: string, commercialUserId: number | undefined): Promise<void> {
  const profile = await api('/api/v2/staff/my-profile', commercialToken);
  if (profile.ok) {
    return;
  }
  const admin = await signIn('manager', ADMIN_PASS);
  const refs = unwrap<{ jobRoles: Array<{ code: string }> }>((await api('/api/v2/staff/references', admin.token)).data);
  const created = await api('/api/v2/staff', admin.token, {
    method: 'POST',
    body: JSON.stringify({
      firstName: 'Com',
      lastName: 'Merciale',
      userId: commercialUserId,
      jobRoleCode: refs.jobRoles[0]?.code ?? 'COMMERCIAL',
      phoneNumber: '90000020',
    }),
  });
  expect(created.ok, created.text).toBe(true);
}

test.describe('Mobile payroll self-service @layer-3', () => {
  test('commercial reads own remuneration and cannot open a foreign payslip', async () => {
    const commercialUser = process.env['E2E_COMMERCIAL_USERNAME'] ?? 'COM020';
    const commercial = await signIn(commercialUser);
    await ensureStaffProfile(commercial.token, commercial.id);

    const mine = await api('/api/v2/payroll/my-remuneration', commercial.token);
    expect(mine.ok, mine.text).toBe(true);
    const view = unwrap<Record<string, unknown>>(mine.data);
    expect(view['staffMemberId']).toBeTruthy();
    expect(Array.isArray(view['dailyEarnings'])).toBe(true);
    expect(view['pendingVariableMtd']).toBeDefined();
    expect(Array.isArray(view['payslips'])).toBe(true);
    expect(Array.isArray(view['scaleRules'])).toBe(true);

    const profile = await api('/api/v2/staff/my-profile', commercial.token);
    expect(profile.ok, profile.text).toBe(true);

    const foreign = await api('/api/v2/payroll/my-remuneration/payslips/999999999/pdf', commercial.token);
    expect(foreign.status).toBeGreaterThanOrEqual(400);
    expect(foreign.status).toBeLessThan(500);

    const auditPdf = await api('/api/v2/payroll/payslips/1/pdf', commercial.token);
    expect([401, 403]).toContain(auditPdf.status);
  });
});

test.describe('Mobile payroll — demande d’avance renvoyée @layer-3', () => {
  test('deux envois avec la même clé ne créent qu’une avance', async () => {
    const commercial = await signIn('COM020');
    await ensureStaffProfile(commercial.token, commercial.id);
    const body = JSON.stringify({ amount: 1000, reason: 'E2E renvoi', clientRequestId: `e2e-adv-${Date.now()}` });
    const post = () => api('/api/v2/payroll/my-remuneration/advances', commercial.token, { method: 'POST', body });

    const first = await post();
    // Sans contrat actif avec salaire de base, le serveur refuse : rien à comparer.
    test.skip(!first.ok, `Avance refusée par le jeu de données : ${first.text}`);
    const replay = await post();

    expect(replay.ok, replay.text).toBe(true);
    expect(unwrap<{ id: number }>(replay.data).id).toBe(unwrap<{ id: number }>(first.data).id);
  });
});
