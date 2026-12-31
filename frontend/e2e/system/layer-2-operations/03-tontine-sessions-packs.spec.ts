import { expect, test } from '@playwright/test';
import { InvariantAsserter } from '../assertions/invariant-asserter';
import { createE2eClient, fetchBinary, rawApi, resolveDefaultAgencyAndArticle, signInAs, uniqueTag, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';
import { TontinePage } from '../pages/tontine.page';

test.describe('Layer 2 — Tontine Sessions, Packs (RG-37), 2-Date Collections & Settlement @layer-2', () => {
  const invariants = new InvariantAsserter();

  const PACK_PRICE = 20000;
  let articleId: number;
  let articleId2: number;
  let annualSessionId: number;
  let annualSessionName: string;

  async function createClient(token: string): Promise<number> {
    return (await createE2eClient(token, 'ges003')).id;
  }

  test.beforeAll(async () => {
    const adminAuth = await signInAs('admin');
    const { agencyId } = await resolveDefaultAgencyAndArticle(adminAuth.token);

    const artRes = await rawApi(`/api/v1/articles/enabled?agencyId=${agencyId}&size=50`, { token: adminAuth.token });
    expect(artRes.ok).toBe(true);
    const articles = unwrapList<{ id: number; creditSalePrice?: number; sellingPrice?: number }>(artRes.data);
    expect(articles.length).toBeGreaterThanOrEqual(2);
    // RG-03 : le prix du pack ne dépasse pas la valeur au détail. Sans grille tontine globale, celle-ci
    // vient du prix de vente de l'article ; le premier article doit donc couvrir à lui seul le prix du pack.
    const covering = articles.find((a) => Number(a.creditSalePrice || a.sellingPrice || 0) >= PACK_PRICE);
    expect(covering, `aucun article activé à ${PACK_PRICE} F ou plus`).toBeTruthy();
    articleId = covering!.id;
    articleId2 = articles.find((a) => a.id !== articleId)!.id;

    const curRes = await rawApi<{ id: number }>('/api/v1/tontines/sessions/current', { token: adminAuth.token });
    expect(curRes.ok, `current tontine session failed: ${curRes.status} ${curRes.text}`).toBe(true);

    // Create an open EXTRA session spanning today..+90d so enrollment works on any calendar date (even late December)
    const today = new Date().toISOString().slice(0, 10);
    const endDate = new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10);
    const tag = uniqueTag('MAIN');
    annualSessionName = `Tontine Active ${tag}`;
    const openRes = await rawApi<{ id: number }>('/api/v2/tontine/sessions', {
      method: 'POST',
      token: adminAuth.token,
      body: { name: annualSessionName, code: `ACT-${tag}`, startDate: today, endDate },
    });
    expect(openRes.status, `active session create failed: ${openRes.status} ${openRes.text}`).toBe(201);
    annualSessionId = unwrapData<{ id: number }>(openRes.data).id;
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('renders Tontine v2 UI, creates & publishes Pack (RG-37 prorata), enrolls member, records 2-date collection & verifies receipt PDF', async ({
      page,
    }) => {
      const adminAuth = await signInAs('admin');
      const base = new BasePage(page);

      for (const route of ['/tontine', '/tontine/sessions', '/tontine/members', '/tontine/packs']) {
        await base.navigateTo(route);
        await expect(page.locator('body')).not.toBeEmpty({ timeout: 20_000 });
        await expect(page).not.toHaveURL(/\/login/);
      }

      // 1. Define tontine pricing for article so pack prorata (RG-37) has a known reference price
      for (const aId of [articleId, articleId2]) {
        const priceRes = await rawApi('/api/v2/tontine/pricing', {
          method: 'POST',
          token: adminAuth.token,
          body: { articleId: aId, unitPrice: 12000 },
        });
        expect([200, 201]).toContain(priceRes.status);
      }

      // 2. Create and publish Tontine Pack with discounted packPrice (RG-37 prorata)
      const packTag = uniqueTag('PK');
      const packRes = await rawApi<{ id: number; packPrice: number; items?: Array<{ allocatedLineAmount?: number }> }>(
        '/api/v2/tontine/packs',
        {
          method: 'POST',
          token: adminAuth.token,
          body: {
            tontineSessionId: annualSessionId,
            code: `PK-${packTag}`,
            name: `Pack E2E ${packTag}`,
            description: 'Pack E2E RG-37',
            scopeAllAgencies: true,
            packPrice: PACK_PRICE,
            quota: 50,
            items: [{ articleId, salePackMode: 'UNIT', unitsPerPack: 1, quantity: 1 }, { articleId: articleId2, salePackMode: 'UNIT', unitsPerPack: 1, quantity: 1 }],
          },
        },
      );
      expect(packRes.status, `pack create failed: ${packRes.status} ${packRes.text}`).toBe(201);
      const pack = unwrapData<{ id: number; packPrice: number; items?: Array<{ allocatedLineAmount?: number }> }>(
        packRes.data,
      );
      if (pack.items && pack.items.length > 0) {
        const allocSum = pack.items.reduce((acc, it) => acc + Number(it.allocatedLineAmount ?? 0), 0);
        expect(allocSum).toBeCloseTo(PACK_PRICE, 1);
      }

      const pubRes = await rawApi(`/api/v2/tontine/packs/${pack.id}/publish`, {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(pubRes.ok, `pack publish failed: ${pubRes.status} ${pubRes.text}`).toBe(true);

      // 3. Enroll client in annual session (pack RG-37 already published via API)
      const client = await createE2eClient(adminAuth.token, 'ges003');
      const clientId = client.id;
      const lastName = client.fullName.split(' ').slice(-1)[0]!;
      await new TontinePage(page).enroll(lastName, annualSessionName, 1000);
      const membersRes = await rawApi(`/api/v1/tontines/members?sessionId=${annualSessionId}&size=50`, {
        token: adminAuth.token,
      });
      expect(membersRes.ok, `members list failed: ${membersRes.status} ${membersRes.text}`).toBe(true);
      const member = unwrapList<{ id: number; clientId?: number; client?: { id?: number } }>(membersRes.data)
        .find((row) => row.clientId === clientId || row.client?.id === clientId);
      expect(member?.id, `membre tontine introuvable pour le client ${clientId}`).toBeTruthy();
      const memberId = member!.id;

      // 4. Record 2-date collection (cotisationDate = yesterday, receivedOn = today) & assert ACID cascade
      const today = new Date().toISOString().slice(0, 10);
      const yesterday = new Date(Date.now() - 86_400_000).toISOString().slice(0, 10);
      const before = await invariants.tontine.snapshot({
        sessionId: annualSessionId,
        memberId,
        clientId,
        packId: pack.id,
      });

      // Guard check: cotisationDate before member registration date (today) must be rejected with 0 ACID variation
      const tooEarly = await rawApi('/api/v2/tontine/collections', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          memberId,
          amount: 2000,
          reference: `TC-EARLY-${uniqueTag('C')}`,
          cotisationDate: yesterday,
          receivedOn: today,
        },
      });
      expect(tooEarly.status).toBe(400);
      await invariants.tontine.assertUnchanged(before, {
        sessionId: annualSessionId,
        memberId,
        clientId,
        packId: pack.id,
      });

      await new TontinePage(page).collect(memberId, 2000);
      const colList = await rawApi(`/api/v2/tontine/collections?memberId=${memberId}&size=10`, { token: adminAuth.token });
      expect(colList.ok, `collections list failed: ${colList.status} ${colList.text}`).toBe(true);
      const col = unwrapList<{ id: number; authenticityCode?: string }>(colList.data)[0];
      expect(col?.id, 'collecte UI introuvable').toBeTruthy();

      await invariants.tontine.assertCollectionCascade(
        before,
        { sessionId: annualSessionId, memberId, clientId, packId: pack.id },
        2000,
      );

      // 5. Receipt PDF & verification
      await new TontinePage(page).downloadReceipt();
      const pdf = await fetchBinary(`/api/v2/tontine/collections/${col!.id}/receipt`, adminAuth.token);
      expect(pdf.status).toBe(200);
      expect(pdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');
      if (col!.authenticityCode) {
        const ver = await rawApi(
          `/api/v2/tontine/collections/verify?code=${encodeURIComponent(col!.authenticityCode)}`,
          { token: adminAuth.token },
        );
        expect(ver.ok).toBe(true);
      }
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('pack offer is built from the common catalog and takes the proposed stake (V2-C2)', async () => {
      const adminAuth = await signInAs('admin');
      const tag = uniqueTag('OF');
      const draft = await rawApi<{ id: number }>('/api/v2/stock/packs', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          code: `OF-${tag}`,
          name: `Offre catalogue ${tag}`,
          usages: ['TONTINE'],
          items: [{ articleId, quantity: 1 }, { articleId: articleId2, quantity: 1 }],
        },
      });
      expect(draft.status, `catalog draft failed: ${draft.status} ${draft.text}`).toBe(201);
      const catalogPackId = unwrapData<{ id: number }>(draft.data).id;

      const body = { tontineSessionId: annualSessionId, catalogPackId, packPrice: PACK_PRICE, scopeAllAgencies: true };
      const beforeActivation = await rawApi('/api/v2/tontine/packs/offers', { method: 'POST', token: adminAuth.token, body });
      expect(beforeActivation.status).toBe(400);

      const activated = await rawApi(`/api/v2/stock/packs/${catalogPackId}/activate`, { method: 'POST', token: adminAuth.token });
      expect(activated.ok, `activate failed: ${activated.status} ${activated.text}`).toBe(true);
      const offerRes = await rawApi<{ id: number; associatedDailyStake: number; items: unknown[] }>(
        '/api/v2/tontine/packs/offers',
        { method: 'POST', token: adminAuth.token, body },
      );
      expect(offerRes.status, `offer failed: ${offerRes.status} ${offerRes.text}`).toBe(201);
      const offer = unwrapData<{ id: number; associatedDailyStake: number; items: unknown[] }>(offerRes.data);
      expect(offer.items).toHaveLength(2);
      expect(Number(offer.associatedDailyStake) % 100).toBe(0);

      const twice = await rawApi('/api/v2/tontine/packs/offers', { method: 'POST', token: adminAuth.token, body });
      expect(twice.status).toBe(400);
      const published = await rawApi(`/api/v2/tontine/packs/${offer.id}/publish`, { method: 'POST', token: adminAuth.token });
      expect(published.ok, `publish failed: ${published.status} ${published.text}`).toBe(true);
    });

    test('EXTRA session lifecycle: create -> enroll -> collect -> close -> reject collection on closed session (ACID) -> reopen & settle-without-delivery', async () => {
      const adminAuth = await signInAs('admin');
      const today = new Date().toISOString().slice(0, 10);
      const endDate = new Date(Date.now() + 90 * 86_400_000).toISOString().slice(0, 10);
      const tag = uniqueTag('EX');

      const extraRes = await rawApi<{ id: number; kind?: string }>('/api/v2/tontine/sessions', {
        method: 'POST',
        token: adminAuth.token,
        body: { name: `Tontine Extra ${tag}`, code: `EX-${tag}`, startDate: today, endDate },
      });
      expect(extraRes.status, `extra session create failed: ${extraRes.status} ${extraRes.text}`).toBe(201);
      const extraSessionId = unwrapData<{ id: number }>(extraRes.data).id;

      const clientId = await createClient(adminAuth.token);
      const enrollRes = await rawApi<{ id: number }>('/api/v1/tontines/members', {
        method: 'POST',
        token: adminAuth.token,
        body: { clientId, sessionId: extraSessionId, frequency: 'DAILY', amount: 1500 },
      });
      expect([200, 201], `enroll failed: ${enrollRes.status} ${enrollRes.text}`).toContain(enrollRes.status);
      const memberId = unwrapData<{ id: number }>(enrollRes.data).id;

      const col1 = await rawApi('/api/v2/tontine/collections', {
        method: 'POST',
        token: adminAuth.token,
        body: { memberId, amount: 3000, reference: `EX-C1-${tag}`, cotisationDate: today, receivedOn: today },
      });
      expect(col1.status).toBe(201);

      // Close checks + close EXTRA session + PDF closure sheet
      const checks = await rawApi(`/api/v2/tontine/sessions/${extraSessionId}/close-checks`, { token: adminAuth.token });
      expect(checks.ok).toBe(true);

      const closeRes = await rawApi(`/api/v2/tontine/sessions/${extraSessionId}/close`, {
        method: 'POST',
        token: adminAuth.token,
        body: { reason: 'Clôture E2E session extraordinaire' },
      });
      expect(closeRes.ok, `session close failed: ${closeRes.status} ${closeRes.text}`).toBe(true);

      const closurePdf = await fetchBinary(
        `/api/v2/tontine/sessions/${extraSessionId}/closure-sheet/pdf`,
        adminAuth.token,
      );
      expect(closurePdf.status).toBe(200);
      expect(closurePdf.bytes.subarray(0, 5).toString('ascii')).toBe('%PDF-');

      // Collection on closed session MUST be rejected with 0 ACID variation
      const beforeClosed = await invariants.tontine.snapshot({ sessionId: extraSessionId, memberId, clientId });
      const rejectedCol = await rawApi('/api/v2/tontine/collections', {
        method: 'POST',
        token: adminAuth.token,
        body: { memberId, amount: 1500, reference: `EX-CLOSED-${tag}`, cotisationDate: today, receivedOn: today },
      });
      expect(rejectedCol.status).toBeGreaterThanOrEqual(400);
      await invariants.tontine.assertUnchanged(beforeClosed, { sessionId: extraSessionId, memberId, clientId });

      // Create client account before settling without delivery (so net balance can be credited)
      const accRes = await rawApi('/api/v1/accounts', {
        method: 'POST',
        token: adminAuth.token,
        body: { clientId, accountBalance: 0 },
      });
      expect([200, 201, 409]).toContain(accRes.status);

      // Settle member without delivery -> status becomes SETTLED_NO_DELIVERY & client account credited
      const settleRes = await rawApi(`/api/v2/tontine/members/${memberId}/settle-without-delivery`, {
        method: 'POST',
        token: adminAuth.token,
        body: { reason: 'Solde sans livraison E2E' },
      });
      expect(settleRes.ok, `settle-without-delivery failed: ${settleRes.status} ${settleRes.text}`).toBe(true);
      const afterSettle = await invariants.tontine.snapshot({ sessionId: extraSessionId, memberId, clientId });
      expect(String(afterSettle.member['delivery_status'])).toBe('SETTLED_NO_DELIVERY');

      // Reopen EXTRA session
      const reopenRes = await rawApi(`/api/v2/tontine/sessions/${extraSessionId}/reopen`, {
        method: 'POST',
        token: adminAuth.token,
        body: { reason: 'Réouverture E2E audit', confirmAfterDeliveries: true },
      });
      expect(reopenRes.ok, `reopen failed: ${reopenRes.status} ${reopenRes.text}`).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects zero/negative collection and unauthorized session/pack mutations with ACID assertUnchanged', async () => {
      const adminAuth = await signInAs('admin');
      const commercialAuth = await signInAs('commercial');

      const clientId = await createClient(adminAuth.token);
      const enrollRes = await rawApi<{ id: number }>('/api/v1/tontines/members', {
        method: 'POST',
        token: adminAuth.token,
        body: { clientId, sessionId: annualSessionId, frequency: 'DAILY', amount: 1000 },
      });
      expect([200, 201], `enroll failed: ${enrollRes.status} ${enrollRes.text}`).toContain(enrollRes.status);
      const memberId = unwrapData<{ id: number }>(enrollRes.data).id;

      const before = await invariants.tontine.snapshot({ sessionId: annualSessionId, memberId, clientId });

      const badAmount = await rawApi('/api/v2/tontine/collections', {
        method: 'POST',
        token: adminAuth.token,
        body: { memberId, amount: -500, reference: `NEG-${uniqueTag('N')}` },
      });
      expect(badAmount.status).toBe(400);

      const forbiddenClose = await rawApi(`/api/v2/tontine/sessions/${annualSessionId}/close`, {
        method: 'POST',
        token: commercialAuth.token,
        body: { reason: 'Unauthorized' },
      });
      expect([401, 403]).toContain(forbiddenClose.status);

      const forbiddenPack = await rawApi('/api/v2/tontine/packs', {
        method: 'POST',
        token: commercialAuth.token,
        body: { tontineSessionId: annualSessionId, code: 'NOPE', name: 'Nope', packPrice: 1000, items: [] },
      });
      expect([401, 403]).toContain(forbiddenPack.status);

      await invariants.tontine.assertUnchanged(before, { sessionId: annualSessionId, memberId, clientId });
    });

    test('lists membership requests with pack, customer source and zero entry fee', async ({ page }) => {
      const adminAuth = await signInAs('admin');
      const listRes = await rawApi<{ content: Array<{ source?: string; membershipFeeAmount?: number }> }>(
        '/api/v2/tontine/membership-requests?page=0&size=5',
        { token: adminAuth.token },
      );
      expect(listRes.ok, `membership-requests failed: ${listRes.status} ${listRes.text}`).toBe(true);
      const rows = unwrapList<{ source?: string; membershipFeeAmount?: number }>(listRes.data);
      for (const row of rows) {
        expect(row.source).toBe('CUSTOMER_SPACE');
        expect(Number(row.membershipFeeAmount ?? 0)).toBe(0);
      }

      const base = new BasePage(page);
      await base.navigateTo('/tontine/inbox');
      await page.getByRole('tab', { name: "Demandes d'adhésion" }).click().catch(async () => {
        await page.getByText("Demandes d'adhésion").click();
      });
      await expect(page.locator('body')).toContainText(/Demandes d'adhésion|Aucune demande d'adhésion/);
    });
  });
});
