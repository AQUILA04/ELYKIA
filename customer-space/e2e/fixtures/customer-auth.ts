import { Page } from '@playwright/test';
import {
  E2E_MOCK_OTP_CODE,
  E2E_REGISTER_PHONE,
  jsonResponse,
  MOCK_ARTICLES,
  MOCK_DASHBOARD,
  MOCK_ORDER_RESPONSE,
  MOCK_PURCHASE_DETAIL,
  MOCK_PURCHASE_ID,
  MOCK_PURCHASES,
  MOCK_RECOVERIES,
  MOCK_REGISTER_SESSION,
  MOCK_SESSION,
  MOCK_NOTIFICATIONS,
  MOCK_TONTINE_DETAIL,
  MOCK_TONTINE_PAYMENTS,
  MOCK_TONTINE_SESSION,
  MOCK_TONTINES,
  MOCK_TOP_ARTICLE_TYPES,
} from './mock-customer-api';

export { E2E_MOCK_OTP_CODE, E2E_REGISTER_PHONE, MOCK_REGISTER_SESSION };

/** Remplit l'input natif d'un ion-input identifié par data-testid. */
export async function fillIonTestId(page: Page, testId: string, value: string): Promise<void> {
  const input = page.getByTestId(testId).locator('input.native-input:not(.cloned-input)');
  await input.fill(value);
  await input.blur();
}

/** PNG 1×1 minimal pour les uploads photo du wizard. */
export const E2E_TINY_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
);

const MOCK_PAYMENT_PROOF = {
  id: 9001,
  fileName: 'proof.png',
  contentType: 'image/png',
  size: E2E_TINY_PNG.length,
  ocrStatus: 'NO_REFERENCE' as const,
  detectedReference: null,
};

/** Upload un justificatif via l'input fichier du picker (active le submit). */
export async function uploadPaymentProof(
  page: Page,
  testIdPrefix = 'e2e-payment-proof',
): Promise<void> {
  const upload = page.waitForResponse(
    (r) => r.url().includes('/payment-proofs') && r.request().method() === 'POST' && r.ok(),
  );
  await page.getByTestId(`${testIdPrefix}-image-input`).setInputFiles({
    name: 'proof.png',
    mimeType: 'image/png',
    buffer: E2E_TINY_PNG,
  });
  await upload;
  await page.getByTestId(`${testIdPrefix}-preview`).waitFor({ state: 'visible', timeout: 10_000 });
}

function isPaymentProofPost(url: string, method: string): boolean {
  return url.includes('/payment-proofs') && method === 'POST' && !url.match(/\/payment-proofs\/\d+/);
}

function isPaymentProofDelete(url: string, method: string): boolean {
  return !!url.match(/\/payment-proofs\/\d+$/) && method === 'DELETE';
}

/** Répond aux routes justificatif si elles matchent ; sinon false. */
async function tryFulfillPaymentProofRoute(route: {
  request: () => { url: () => string; method: () => string };
  fulfill: (response: { status: number; contentType?: string; body?: string }) => Promise<void>;
}): Promise<boolean> {
  const url = route.request().url();
  const method = route.request().method();
  if (isPaymentProofPost(url, method)) {
    await route.fulfill(jsonResponse(MOCK_PAYMENT_PROOF, 201));
    return true;
  }
  if (isPaymentProofDelete(url, method)) {
    await route.fulfill({ status: 204, body: '' });
    return true;
  }
  return false;
}

/** Injecte le flag E2E et intercepte l'API customer. */
export async function mockCustomerApi(page: Page): Promise<void> {
  await page.addInitScript(() => {
    (window as Window & { __E2E__?: boolean }).__E2E__ = true;
  });

  await page.route('**/api/public/customer/showcase', async (route) => {
    await route.fulfill(jsonResponse([]));
  });

  await page.route('**/api/public/company/branding', async (route) => {
    await route.fulfill(
      jsonResponse({
        companyName: 'AMENOUVEVE-YAVEH',
        shortName: 'Amenouveve-yaveh',
        tagline: 'Gestion Elykia',
        address: 'Lomé',
        phone: '+228 90 00 00 00',
        email: 'support@optimizesolux.com',
        website: null,
        taxId: null,
        primaryColor: '#003366',
        secondaryColor: '#0095c8',
        accentColor: '#00c2a8',
        sidebarBgColor: '#ffffff',
        sidebarTextColor: '#1e293b',
        backgroundColor: '#f2f4f8',
        hasLogo: false,
        logoFilename: null,
        logoUrl: null,
        themeVersion: 1,
      }),
    );
  });

  await page.route('**/api/customer/**', async (route) => {
    if (await tryFulfillPaymentProofRoute(route)) {
      return;
    }

    const url = route.request().url();
    const method = route.request().method();

    if (url.includes('/auth/check-phone') && method === 'POST') {
      await route.fulfill(jsonResponse({
        exists: true,
        pinConfigured: true,
        canRegister: false,
        maskedName: 'Jean K.',
        activationStatus: 'ACTIVE',
      }));
      return;
    }

    if (url.includes('/auth/register') && method === 'POST') {
      await route.fulfill(jsonResponse({
        ...MOCK_REGISTER_SESSION,
      }));
      return;
    }

    if (url.includes('/onboarding/status') && method === 'GET') {
      await route.fulfill(jsonResponse({
        clientId: MOCK_SESSION.clientId,
        fullName: MOCK_SESSION.fullName,
        phone: MOCK_SESSION.phone,
        activationStatus: 'ACTIVE',
        idDocumentUploaded: true,
        initialDepositStatus: 'NONE',
      }));
      return;
    }

    if (url.includes('/auth/login') && method === 'POST') {
      await route.fulfill(jsonResponse(MOCK_SESSION));
      return;
    }

    if (url.includes('/auth/send-otp') && method === 'POST') {
      console.log(`[E2E] send-otp mock — phone OTP code=${E2E_MOCK_OTP_CODE}`);
      await route.fulfill(jsonResponse({
        sessionId: '00000000-0000-0000-0000-000000000001',
        expiresAt: new Date(Date.now() + 300_000).toISOString(),
        channel: 'SMS',
        reference: 'E2E1',
        // Champ informatif pour les tests / debug (non consommé par l'API réelle)
        debugOtpCode: E2E_MOCK_OTP_CODE,
      }, 202));
      return;
    }

    if (url.includes('/auth/verify-otp') && method === 'POST') {
      await route.fulfill(jsonResponse({
        verified: true,
        otpProofToken: 'e2e-mock-otp-proof',
      }));
      return;
    }

    if (url.includes('/auth/setup-pin') && method === 'POST') {
      await route.fulfill(jsonResponse(MOCK_SESSION));
      return;
    }

    if (url.includes('/auth/reset-pin') && method === 'POST') {
      await route.fulfill(jsonResponse(MOCK_SESSION));
      return;
    }

    if (url.includes('/dashboard') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_DASHBOARD));
      return;
    }

    if (url.match(/\/purchases\/[^/]+\/mobile-money-recipients$/) && method === 'GET') {
      await route.fulfill(jsonResponse({
        collector: 'COM001',
        collectorName: 'Jean Commercial',
        mixxNumber: '90123456',
        moovNumber: '97654321',
        mixxUsesGlobalDefault: false,
        moovUsesGlobalDefault: true,
      }));
      return;
    }

    if (url.match(/\/purchases\/[^/]+\/recoveries$/) && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_RECOVERIES));
      return;
    }

    if (url.match(/\/purchases\/[^/]+$/) && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_PURCHASE_DETAIL));
      return;
    }

    if (url.endsWith('/purchases') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_PURCHASES));
      return;
    }

    if (url.match(/\/tontine\/contributions\/[^/]+\/payments/) && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_TONTINE_PAYMENTS));
      return;
    }

    if (url.endsWith('/tontine/session/current') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_TONTINE_SESSION));
      return;
    }

    if (url.includes('/tontine/packs') && method === 'GET') {
      await route.fulfill(jsonResponse([]));
      return;
    }

    if (url.endsWith('/tontine/mobile-money-recipients') && method === 'GET') {
      await route.fulfill(jsonResponse({
        collector: 'COM_TONTINE',
        collectorName: 'Commercial Tontine',
        mixxNumber: '90001111',
        moovNumber: '90002222',
      }));
      return;
    }

    if (url.endsWith('/tontine/join') && method === 'POST') {
      await route.fulfill(jsonResponse({
        memberId: '88',
        sessionYear: 2026,
        dailyStake: 200,
        initialPaymentStatus: null,
      }, 201));
      return;
    }

    if (url.match(/\/tontine\/contributions\/[^/]+\/mobile-money-recipients$/) && method === 'GET') {
      await route.fulfill(jsonResponse({
        collector: 'COM_TONTINE',
        collectorName: 'Commercial Tontine',
        mixxNumber: '90001111',
        moovNumber: '90002222',
      }));
      return;
    }

    if (url.match(/\/tontine\/contributions\/[^/]+\/mobile-money$/) && method === 'POST') {
      await route.fulfill(jsonResponse({
        id: 'tp-mm-1',
        reference: 'TXN-TONTINE-1',
        amount: 500,
        collectionDate: '2026-09-17T10:00:00',
        deliveryCollection: false,
        societyShareAmount: 0,
        status: 'INITIE',
      }, 201));
      return;
    }

    if (url.match(/\/tontine\/contributions\/[^/]+$/) && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_TONTINE_DETAIL));
      return;
    }

    if (url.endsWith('/tontine/contributions') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_TONTINES));
      return;
    }

    if (url.includes('/articles/top-types') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_TOP_ARTICLE_TYPES));
      return;
    }

    if (url.includes('/articles') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_ARTICLES));
      return;
    }

    if (url.endsWith('/orders') && method === 'POST') {
      await route.fulfill(jsonResponse(MOCK_ORDER_RESPONSE));
      return;
    }

    if (url.includes('/recoveries/mobile-money') && method === 'POST') {
      await route.fulfill(jsonResponse({
        id: 'mm-1',
        installmentNumber: 3,
        amount: 35_000,
        paymentDate: '2026-06-18',
        status: 'INITIE',
      }));
      return;
    }

    if (url.includes('/notifications/unread-count') && method === 'GET') {
      await route.fulfill(jsonResponse({ count: MOCK_NOTIFICATIONS.filter((n) => !n.read).length }));
      return;
    }

    if (url.includes('/notifications/read-all') && method === 'POST') {
      MOCK_NOTIFICATIONS.forEach((n) => { n.read = true; });
      await route.fulfill(jsonResponse({ updated: MOCK_NOTIFICATIONS.length }));
      return;
    }

    if (url.match(/\/notifications\/\d+\/read$/) && method === 'POST') {
      const id = Number(url.match(/\/notifications\/(\d+)\/read$/)?.[1]);
      const item = MOCK_NOTIFICATIONS.find((n) => n.id === id);
      if (item) item.read = true;
      await route.fulfill(jsonResponse(item ?? { id, read: true }));
      return;
    }

    if (url.includes('/notifications') && method === 'GET') {
      await route.fulfill(jsonResponse(MOCK_NOTIFICATIONS));
      return;
    }

    if (url.includes('/adhesions/declarations') && method === 'POST') {
      await route.fulfill(jsonResponse({
        id: 9,
        adhesionType: 'BUSINESS',
        requestKind: 'SUBSCRIBE',
        status: 'INITIE',
        mobileMoneyAmount: 2000,
        mobileMoneyReference: 'MM-E2E',
      }, 201));
      return;
    }

    if (url.includes('/adhesions') && method === 'GET') {
      await route.fulfill(jsonResponse({
        adhesions: [{
          id: 1,
          clientId: 42,
          adhesionType: 'PERSONAL',
          status: 'ACTIVE',
          adhesionFee: 500,
          feeWaived: false,
          balance: 500,
          creditCeiling: 35000,
          source: 'COUNTER',
        }],
        submissions: [],
      }));
      return;
    }

    await route.fulfill(jsonResponse({ message: 'Not mocked' }, 404));
  });
}

/**
 * Mock du parcours auto-inscription + onboarding pour {@link E2E_REGISTER_PHONE}.
 * État mutable : pièce / dépôt mis à jour au fil des POST.
 */
export async function mockRegistrationOnboardingFlow(page: Page): Promise<void> {
  await page.addInitScript(() => {
    (window as Window & { __E2E__?: boolean }).__E2E__ = true;
  });

  const state = {
    idDocumentUploaded: false,
    initialDepositStatus: 'NONE' as 'NONE' | 'INITIE' | 'VALIDE',
    deposit: null as null | {
      id: number;
      status: string;
      mobileMoneyAmount: number;
      mobileMoneyPhone: string;
      mobileMoneyReference: string;
    },
    activated: false,
  };

  await page.route('**/api/customer/**', async (route) => {
    if (await tryFulfillPaymentProofRoute(route)) {
      return;
    }

    const url = route.request().url();
    const method = route.request().method();

    if (url.includes('/auth/check-phone') && method === 'POST') {
      await route.fulfill(jsonResponse({
        exists: false,
        pinConfigured: false,
        canRegister: true,
      }));
      return;
    }

    if (url.includes('/auth/send-otp') && method === 'POST') {
      console.log(`[E2E] OTP mock pour ${E2E_REGISTER_PHONE} → ${E2E_MOCK_OTP_CODE}`);
      await route.fulfill(jsonResponse({
        sessionId: '00000000-0000-0000-0000-000000000069',
        expiresAt: new Date(Date.now() + 300_000).toISOString(),
        channel: 'SMS',
        reference: 'E2E1',
        debugOtpCode: E2E_MOCK_OTP_CODE,
      }, 202));
      return;
    }

    if (url.includes('/auth/localities') && method === 'GET') {
      await route.fulfill(jsonResponse([
        { id: 1, name: 'Tokoin' },
        { id: 2, name: 'Agoè' },
      ]));
      return;
    }

    if (url.includes('/auth/verify-otp') && method === 'POST') {
      await route.fulfill(jsonResponse({
        verified: true,
        otpProofToken: 'e2e-mock-otp-proof',
      }));
      return;
    }

    if (url.includes('/auth/localities') && method === 'GET') {
      await route.fulfill(jsonResponse([
        { id: 1, name: 'Tokoin' },
        { id: 2, name: 'Bè' },
        { id: 3, name: 'Agoè' },
      ]));
      return;
    }

    if (url.includes('/auth/register') && method === 'POST') {
      await route.fulfill(jsonResponse({ ...MOCK_REGISTER_SESSION }));
      return;
    }

    if (url.endsWith('/tontine/contributions') && method === 'GET') {
      await route.fulfill(jsonResponse([]));
      return;
    }

    if (url.includes('/dashboard') && method === 'GET') {
      await route.fulfill(jsonResponse({
        clientId: MOCK_REGISTER_SESSION.clientId,
        fullName: MOCK_REGISTER_SESSION.fullName,
        activeCreditCount: 0,
        totalCreditAmount: 0,
        totalPaidAmount: 0,
        totalRemainingAmount: 0,
        nextPaymentAmount: null,
        nextPaymentDate: null,
        nextPaymentCreditId: null,
        nextInstallmentNumber: null,
        progressPercent: 0,
        activationStatus: state.activated ? 'ACTIVE' : 'PENDING',
        idDocumentUploaded: state.idDocumentUploaded,
        initialDepositStatus: state.initialDepositStatus,
        recentActivities: [],
      }));
      return;
    }

    if (url.includes('/onboarding/status') && method === 'GET') {
      await route.fulfill(jsonResponse({
        clientId: MOCK_REGISTER_SESSION.clientId,
        fullName: MOCK_REGISTER_SESSION.fullName,
        phone: E2E_REGISTER_PHONE,
        activationStatus: state.activated ? 'ACTIVE' : 'PENDING',
        idDocumentUploaded: state.idDocumentUploaded,
        initialDepositStatus: state.initialDepositStatus,
        cardType: state.idDocumentUploaded ? 'CENI' : null,
        cardID: state.idDocumentUploaded ? 'E2E-CARD-70155169' : null,
      }));
      return;
    }

    if (url.includes('/onboarding/id-document') && method === 'POST') {
      state.idDocumentUploaded = true;
      await route.fulfill(jsonResponse({
        clientId: MOCK_REGISTER_SESSION.clientId,
        fullName: MOCK_REGISTER_SESSION.fullName,
        phone: E2E_REGISTER_PHONE,
        activationStatus: 'PENDING',
        idDocumentUploaded: true,
        initialDepositStatus: state.initialDepositStatus,
        cardType: 'CENI',
        cardID: 'E2E-CARD-70155169',
      }));
      return;
    }

    if (url.includes('/onboarding/mobile-money-recipients') && method === 'GET') {
      await route.fulfill(jsonResponse({
        collector: 'COM001',
        collectorName: 'Commercial E2E',
        mixxNumber: '90001111',
        moovNumber: '90002222',
      }));
      return;
    }

    if (url.includes('/onboarding/initial-deposit') && method === 'POST') {
      state.initialDepositStatus = 'INITIE';
      state.deposit = {
        id: 9,
        status: 'INITIE',
        mobileMoneyAmount: 50_000,
        mobileMoneyPhone: E2E_REGISTER_PHONE,
        mobileMoneyReference: 'TXN-E2E-70155169',
      };
      await route.fulfill(jsonResponse(state.deposit, 201));
      return;
    }

    if (url.includes('/onboarding/initial-deposit') && method === 'GET') {
      if (!state.deposit) {
        await route.fulfill(jsonResponse({ message: 'Aucun dépôt' }, 404));
        return;
      }
      await route.fulfill(jsonResponse(state.deposit));
      return;
    }

    if (url.includes('/notifications/unread-count') && method === 'GET') {
      await route.fulfill(jsonResponse({ count: state.activated ? 1 : 0 }));
      return;
    }

    if (url.includes('/notifications') && method === 'GET') {
      await route.fulfill(jsonResponse(state.activated ? [{
        id: 1,
        type: 'REGISTRATION_ACTIVATED',
        title: 'Compte activé',
        message: 'Votre compte est activé. Bienvenue !',
        linkPath: '/dashboard',
        read: false,
        createdAt: new Date().toISOString(),
      }] : []));
      return;
    }

    if (url.includes('/notifications/read-all') && method === 'POST') {
      await route.fulfill(jsonResponse({ updated: 0 }));
      return;
    }

    if (url.match(/\/notifications\/\d+\/read$/) && method === 'POST') {
      await route.fulfill(jsonResponse({ id: 1, read: true }));
      return;
    }

    await route.fulfill(jsonResponse({ message: `Not mocked: ${method} ${url}` }, 404));
  });
}

/** Session pré-chargée (parcours post-login). */
export async function loginAsCustomer(page: Page): Promise<void> {
  await mockCustomerApi(page);
  const session = { ...MOCK_SESSION, isAuthenticated: true };
  await page.addInitScript((s) => {
    localStorage.setItem('elykia_customer_session', JSON.stringify(s));
  }, session);
}

/** Parcours première connexion : téléphone sans PIN configuré. */
export async function mockNewCustomerAuth(page: Page): Promise<void> {
  await mockCustomerApi(page);
  await page.route('**/api/customer/auth/check-phone', async (route) => {
    if (route.request().method() === 'POST') {
      await route.fulfill(jsonResponse({
        exists: true,
        pinConfigured: false,
        maskedName: 'Marie A.',
      }));
    } else {
      await route.continue();
    }
  });
}

export { MOCK_PURCHASE_ID };
