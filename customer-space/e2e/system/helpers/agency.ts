import { expect } from '@playwright/test';
import { workingAgencyHeader } from '../../../../frontend/e2e/fixtures/working-agency';
import { API_URL, gestionnaireToken } from './customer-e2e-helper';

const SEED = process.env['E2E_ADMIN_PASSWORD'] ?? 'elykia_e2e_seed';

/** Gestes faits par l'agence pendant qu'un client utilise son espace. */
export async function openAgency() {
  const manager = await gestionnaireToken();
  const signin = await (await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'manager', password: SEED }),
  })).json();
  const admin: string = signin.data?.accessToken ?? signin.accessToken ?? signin.data?.token ?? signin.token;

  async function call<T = any>(path: string, method = 'GET', body?: unknown, token = manager): Promise<T> {
    const res = await fetch(`${API_URL}${path}`, {
      method,
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
        ...(method === 'GET' ? {} : await workingAgencyHeader(API_URL, token)),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    const json = text ? JSON.parse(text) : {};
    expect(res.ok && !(json.statusCode >= 400), `${method} ${path} : ${res.status} ${text.slice(0, 300)}`).toBe(true);
    return (json.data ?? json) as T;
  }

  return {
    manager,
    call,

    /** Session tontine de l'année ouverte, quelle que soit la date du jour. */
    async openTontineSession() {
      const current = await call('/api/v1/tontines/sessions/current');
      const endDate = new Date(Date.now() + 300 * 86_400_000).toISOString().slice(0, 10);
      const yearEnd = `${new Date().getFullYear()}-12-31`;
      await call('/api/v1/tontines/sessions/current', 'PUT', {
        startDate: current.startDate,
        endDate: endDate < yearEnd ? endDate : yearEnd,
      });
    },

    async openAccount(clientId: number, accountNumber: string, accountBalance: number) {
      const account = await call('/api/v1/accounts', 'POST', { clientId, accountNumber, accountBalance });
      if (account.status !== 'ACTIF') await call(`/api/v1/accounts/activate/${account.id}`, 'POST');
    },

    /** Met un article en magasin puis dans le stock du commercial ges003, pour pouvoir livrer. */
    async supply(articleId: number, tag: string) {
      const agencyId = 1;
      const article = await call(`/api/v1/articles/${articleId}`);
      const supplier = await call('/api/v2/stock/suppliers', 'POST', {
        code: `CS-${tag}`, name: `Fournisseur ${tag}`, defaultLeadTimeDays: 1, active: true,
      });
      const reception = await call('/api/v2/stock/receptions', 'POST', {
        agencyId,
        supplierId: supplier.id,
        deliveryNoteNumber: `BL-${tag}`,
        lines: [{ articleId, quantityReceived: 20, quantityRejected: 0, unitPrice: article.purchasePrice }],
      });
      const receptionId = reception.header?.id ?? reception.id;
      await call(`/api/v2/stock/receptions/${receptionId}/submit`, 'POST');
      await call(`/api/v2/stock/receptions/${receptionId}/validate`, 'POST', undefined, admin);

      const request = await call('/api/v2/commercial-stock-requests', 'POST', {
        agencyId, commercialUsername: 'ges003', activityType: 'CREDIT', items: [{ articleId, quantity: 10 }],
      }, admin);
      const base = `/api/v2/commercial-stock-requests/${request.id}`;
      await call(`${base}/validate`, 'POST', undefined, admin);
      const preparation = await call(`${base}/preparation`, 'GET', undefined, admin);
      const line = preparation.lines[0];
      await call(`${base}/prepare`, 'POST', { lines: [{ itemId: line.itemId ?? line.id, quantityPrepared: 10 }] }, admin);
      await call(`${base}/hand-over`, 'POST', { receivedBy: 'ges003' }, admin);
    },
  };
}
