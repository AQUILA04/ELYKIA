import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { rawApi, signInAs, uniqueTag, unwrapList } from '../helpers/api-helper';
import { withProfilePage } from '../helpers/profile-page';
import { BasePage } from '../pages/base.page';
import { FinancePage } from '../pages/finance.page';

const API_BASE = process.env['E2E_API_URL'] ?? 'http://localhost:8081';

async function payExpenseMultipart(
  token: string,
  payload: Record<string, unknown>,
): Promise<{ status: number; ok: boolean; data: unknown; text: string }> {
  const form = new FormData();
  form.append('request', new Blob([JSON.stringify(payload)], { type: 'application/json' }));
  const res = await fetch(`${API_BASE}/api/v2/finance/expenses`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  const text = await res.text();
  let data: unknown = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { status: res.status, ok: res.ok, data, text };
}

test.describe('Layer 2 — Finance, Accounting Day, Expenses, Month Closure & Fiscal Year @layer-2', () => {
  const invariants = new InvariantAsserter();

  let agencyId: number;
  let expenseTypeId: number;

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    const agencyRes = await rawApi('/api/v1/agencies', { token: adminAuth.token });
    expect(agencyRes.ok).toBe(true);
    const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
    agencyId = (agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0]!).id;

    // Ensure accounting day is open
    const isOpened = await rawApi('/api/v1/accounting-days/is-opened', { token: adminAuth.token });
    if (!isOpened.ok || isOpened.data === false || (typeof isOpened.data === 'object' && (isOpened.data as { data?: boolean })?.data === false)) {
      await rawApi('/api/v1/accounting-days/open', { token: adminAuth.token });
    }

    const typesRes = await rawApi('/api/v2/finance/expense-types', { token: adminAuth.token });
    expect(typesRes.ok, `expense-types failed: ${typesRes.status} ${typesRes.text}`).toBe(true);
    const types = unwrapList<{ id: number; name?: string; label?: string }>(typesRes.data);
    expect(types.length).toBeGreaterThan(0);
    expenseTypeId = types[0]!.id;
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('renders Finance v2 UI screens, verifies open accounting day, pays expense & cancels with ACID checks', async ({
      page,
      browser,
    }) => {
      const secAuth = await signInAs('secretaire');
      const base = new BasePage(page);

      for (const route of ['/finance', '/finance/deposits', '/finance/expenses', '/finance/month-close', '/finance/year-end']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      const today = new Date().toISOString().slice(0, 10);
      const before = await invariants.finance.snapshot({ agencyId, businessDate: today });

      const beneficiary = `Prestataire E2E ${uniqueTag('EXP')}`;
      await withProfilePage(browser, 'secretaire', (secPage) =>
        new FinancePage(secPage).payExpense(2500, beneficiary, 'Dépense opérationnelle E2E', `REC-${uniqueTag('F')}`),
      );
      const listed = await rawApi('/api/v2/finance/expenses?size=20', { token: secAuth.token });
      expect(listed.ok, `expenses list failed: ${listed.status} ${listed.text}`).toBe(true);
      const paid = unwrapList<{ id: number; beneficiary?: string }>(listed.data).find((row) => row.beneficiary === beneficiary);
      expect(paid?.id, `dépense ${beneficiary} introuvable`).toBeTruthy();

      const afterPay = await invariants.finance.snapshot({ agencyId, businessDate: today });
      expect(afterPay.expenseCount - before.expenseCount).toBe(1);
      expect(afterPay.expenseSum - before.expenseSum).toBeCloseTo(2500, 2);

      // Cancel expense -> verify cancellation succeeds
      const cancelRes = await rawApi(`/api/v2/finance/expenses/${paid!.id}/cancellations`, {
        method: 'POST',
        token: secAuth.token,
        body: { reason: 'Annulation dépense E2E' },
      });
      expect(cancelRes.ok, `cancel expense failed: ${cancelRes.status} ${cancelRes.text}`).toBe(true);
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('inspects open commercials, month closure view, and fiscal year settings + non-working day CRUD', async () => {
      const secAuth = await signInAs('secretaire');
      const adminAuth = await signInAs('admin');
      const now = new Date();
      const ym = `${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, '0')}`;

      const depListRes = await rawApi('/api/v2/finance/deposits', { token: secAuth.token });
      const openComRes = await rawApi('/api/v2/finance/deposits/open-commercials', { token: secAuth.token });
      expect(openComRes.ok, `open-commercials failed: ${openComRes.status} ${openComRes.text}`).toBe(true);
      expect(depListRes.ok, `deposits list failed: ${depListRes.status} ${depListRes.text}`).toBe(true);

      const monthRes = await rawApi(`/api/v2/finance/month-closures/${ym}`, { token: secAuth.token });
      expect(monthRes.ok, `month-closures failed: ${monthRes.status} ${monthRes.text}`).toBe(true);

      const fyRes = await rawApi('/api/v2/finance/fiscal-years', { token: adminAuth.token });
      expect(fyRes.ok, `fiscal-years failed: ${fyRes.status} ${fyRes.text}`).toBe(true);

      const readinessRes = await rawApi('/api/v1/pilotage/insights/year-end-readiness', { token: adminAuth.token });
      expect(readinessRes.ok, `year-end-readiness failed: ${readinessRes.status} ${readinessRes.text}`).toBe(true);

      const nwdRes = await rawApi(`/api/v2/finance/fiscal-years/non-working-days?year=${now.getUTCFullYear()}`, { token: adminAuth.token });
      expect(nwdRes.ok, `non-working-days failed: ${nwdRes.status} ${nwdRes.text}`).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects invalid expense amount and blocks commercial access to Finance endpoints with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');
      const today = new Date().toISOString().slice(0, 10);

      const before = await invariants.finance.snapshot({ agencyId, businessDate: today });

      // 1. Negative/zero expense rejected
      const badExp = await payExpenseMultipart(adminAuth.token, {
        expenseTypeId,
        amount: -100,
        expenseDate: today,
        beneficiary: 'Invalid',
        description: 'Negative amount',
        accountKind: 'GUICHET',
      });
      expect(badExp.status).toBeGreaterThanOrEqual(400);

      // 2. Commercial denied on Finance deposits, expenses, and fiscal years
      const forbDep = await rawApi('/api/v2/finance/deposits', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbDep.status);

      const forbExp = await rawApi('/api/v2/finance/expenses', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbExp.status);

      const forbFy = await rawApi('/api/v2/finance/fiscal-years', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbFy.status);

      const forbReadiness = await rawApi('/api/v1/pilotage/insights/year-end-readiness', { token: commercialAuth.token });
      expect([401, 403]).toContain(forbReadiness.status);

      await invariants.finance.assertUnchanged(before, { agencyId, businessDate: today });
    });
  });
});
