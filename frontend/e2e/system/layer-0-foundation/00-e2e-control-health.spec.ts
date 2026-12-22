import { expect, test } from '@playwright/test';
import { E2eControlClient } from '../helpers/e2e-control-client';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { ScenarioSeeder } from '../fixtures/scenario-seeder';
import { BasePage } from '../pages/base.page';

test.describe('Lot 0 — E2E System Foundation Health @layer-0', () => {
  const control = new E2eControlClient();
  const invariants = new InvariantAsserter(control);
  const seeder = new ScenarioSeeder();

  test('clock control endpoint advances and resets deterministically', async () => {
    const initial = await control.getClock();
    expect(initial.instant).toBeTruthy();
    expect(initial.localDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);

    const advanced = await control.advanceClock({ days: 2 });
    expect(advanced.offsetSeconds).toBeGreaterThanOrEqual(2 * 86_400);

    const reset = await control.resetClock();
    expect(reset.offsetSeconds).toBe(0);
    expect(reset.fixed).toBe(false);
  });

  test('OTP and PayGate stubs are active and reachable under e2e-system profile', async () => {
    await control.setFixedOtpCode('654321');
    await control.clearOtps();

    const payments = await control.listPaygatePayments();
    expect(Array.isArray(payments)).toBe(true);
  });

  test('ACID audit snapshot engine reports consistent unchanged stock state', async () => {
    const ctx = await seeder.seedFoundationContext();
    const article = await seeder.seedArticleWithWarehouseStock(5);

    const before = await invariants.stock.snapshot({
      agencyId: ctx.agencyId,
      articleId: article.id,
      commercialUsername: ctx.commercialUsername,
      activityType: 'CREDIT',
    });

    expect(before.warehouse.onHandQuantity).toBeGreaterThanOrEqual(0);
    await invariants.stock.assertUnchanged(before);

    const financeSnap = await invariants.finance.snapshot({
      agencyId: ctx.agencyId,
      businessDate: (await control.getClock()).localDate,
    });
    await invariants.finance.assertUnchanged(financeSnap, {
      agencyId: ctx.agencyId,
      businessDate: (await control.getClock()).localDate,
    });
  });

  test('authenticated shell renders using pre-seeded storageState', async ({ page }) => {
    const base = new BasePage(page);
    await base.navigateTo('/home');
    await base.expectAppShellVisible();
  });
});
