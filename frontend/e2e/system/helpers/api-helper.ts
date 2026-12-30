import { workingAgencyHeader } from '../../fixtures/working-agency';
import { randomInt } from 'node:crypto';
import { API_URL, resolveCredentials } from '../../fixtures/test-data';

export interface RawApiResult<T = unknown> {
  status: number;
  ok: boolean;
  data: T;
  text: string;
  headers: Headers;
}

export async function signInToken(username: string, password: string): Promise<{ token: string; refreshToken?: string; id?: number; roles?: string[] }> {
  const res = await fetch(`${API_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const text = await res.text();
  if (!res.ok) {
    throw new Error(`Sign-in failed for ${username} (${res.status}): ${text}`);
  }
  const body = JSON.parse(text) as Record<string, unknown>;
  const inner = (body['data'] ?? body) as Record<string, unknown>;
  const token = String(inner['accessToken'] ?? inner['token'] ?? '');
  if (!token) {
    throw new Error(`No token in sign-in response for ${username}: ${text}`);
  }
  return {
    token,
    refreshToken: inner['refreshToken'] ? String(inner['refreshToken']) : undefined,
    id: typeof inner['id'] === 'number' ? inner['id'] : undefined,
    roles: Array.isArray(inner['roles']) ? (inner['roles'] as string[]) : undefined,
  };
}

export async function signInAs(userKey: 'gestionnaire' | 'magasinier' | 'commercial' | 'secretaire' | 'recoveryManager' | 'admin') {
  const creds = await resolveCredentials(userKey);
  return signInToken(creds.username, creds.password);
}

export async function rawApi<T = unknown>(
  path: string,
  options: { method?: string; token?: string; body?: unknown; headers?: Record<string, string> } = {},
): Promise<RawApiResult<T>> {
  const headers: Record<string, string> = { ...(options.headers ?? {}) };
  if (options.token) {
    headers['Authorization'] = `Bearer ${options.token}`;
  }
  let body: BodyInit | undefined;
  if (options.body instanceof FormData) {
    body = options.body;
  } else if (options.body !== undefined) {
    headers['Content-Type'] = headers['Content-Type'] ?? 'application/json';
    body = JSON.stringify(options.body);
  }
  if (options.token && options.method && options.method !== 'GET' && !headers['X-Agency-Id']) {
    // L'agence visée par la requête (inter-agences) passe avant l'agence par défaut.
    const targeted = (options.body as { agencyId?: number } | undefined)?.agencyId
      ?? new URL(path, API_URL).searchParams.get('agencyId');
    Object.assign(headers, targeted
      ? { 'X-Agency-Id': String(targeted) }
      : await workingAgencyHeader(API_URL, options.token));
  }
  const res = await fetch(`${API_URL}${path}`, {
    method: options.method ?? 'GET',
    headers,
    body,
  });
  const text = await res.text();
  let data: unknown = text;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return {
    status: res.status,
    ok: res.ok,
    data: data as T,
    text,
    headers: res.headers,
  };
}

export function unwrapData<T = Record<string, unknown>>(payload: unknown): T {
  if (payload && typeof payload === 'object' && 'data' in (payload as Record<string, unknown>)) {
    const inner = (payload as Record<string, unknown>)['data'];
    if (inner !== undefined) return inner as T;
  }
  return payload as T;
}

export function unwrapList<T = Record<string, unknown>>(payload: unknown): T[] {
  const inner = unwrapData<unknown>(payload);
  if (Array.isArray(inner)) return inner as T[];
  if (inner && typeof inner === 'object' && 'content' in (inner as Record<string, unknown>)) {
    const content = (inner as Record<string, unknown>)['content'];
    if (Array.isArray(content)) return content as T[];
  }
  return [];
}

/** Valid 1x1 PNG buffer (used for logo and client photo uploads). */
export const TINY_PNG_BASE64 =
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
export const TINY_PNG_DATA_URL = `data:image/png;base64,${TINY_PNG_BASE64}`;

/** Generates a valid Togolese 8-digit mobile number starting with 90/91/92/93/96/97/98/99. */
export function uniqueTogoPhone(seedOffset = 0): string {
  const prefixes = ['90', '91', '92', '93', '96', '97', '98', '99'];
  const n = Date.now() + seedOffset + randomInt(0, 1000);
  const prefix = prefixes[Math.abs(n) % prefixes.length]!;
  const rest = String(Math.abs(n) % 1_000_000).padStart(6, '0');
  return `${prefix}${rest}`;
}

/** Generates a unique alphabetic name (passes client name validator: letters only, no digits). */
export function uniqueAlphaName(prefix: string): string {
  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  let seed = Date.now() + randomInt(0, 99999);
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += letters[seed % letters.length];
    seed = Math.floor(seed / letters.length);
  }
  return `${prefix}${suffix}`;
}

/** Generates a compact unique alphanumeric tag for references, codes, and notes. */
export function uniqueTag(prefix: string): string {
  return `${prefix}${Date.now().toString(36).slice(-5)}${randomInt(0, 1000)}`.toUpperCase();
}

/** Fetches a binary endpoint (PDF / XLSX) with Bearer authentication. */
export async function fetchBinary(path: string, token: string): Promise<{ status: number; bytes: Buffer; contentType: string }> {
  const res = await fetch(`${API_URL}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const ab = await res.arrayBuffer();
  return {
    status: res.status,
    bytes: Buffer.from(ab),
    contentType: res.headers.get('content-type') ?? '',
  };
}

export interface DefaultAgencyArticle {
  agencyId: number;
  articleId: number;
  articleName: string;
  unitPrice: number;
  creditSalePrice: number;
}

/** Resolves agency DEFAULT and one enabled article. Always passes agencyId so a second agency does not break the lookup. */
export async function resolveDefaultAgencyAndArticle(token: string): Promise<DefaultAgencyArticle> {
  const agencyRes = await rawApi('/api/v1/agencies', { token });
  if (!agencyRes.ok) {
    throw new Error(`agencies lookup failed: ${agencyRes.status} ${agencyRes.text}`);
  }
  const agencies = unwrapList<{ id: number; code?: string }>(agencyRes.data);
  const agency = agencies.find((a) => a.code === 'DEFAULT') ?? agencies[0];
  if (!agency) {
    throw new Error(`No agency returned: ${agencyRes.text}`);
  }
  const artRes = await rawApi(
    `/api/v1/articles/enabled?agencyId=${agency.id}&size=50`,
    { token },
  );
  if (!artRes.ok) {
    throw new Error(`articles/enabled failed: ${artRes.status} ${artRes.text}`);
  }
  const articles = unwrapList<{
    id: number;
    name?: string;
    commercialName?: string;
    purchasePrice?: number;
    sellingPrice?: number;
    creditSalePrice?: number;
  }>(artRes.data);
  const chosen =
    [...articles]
      .sort(
        (a, b) =>
          Number(a.creditSalePrice ?? a.sellingPrice ?? 999999) -
          Number(b.creditSalePrice ?? b.sellingPrice ?? 999999),
      )
      .find((a) => Number(a.creditSalePrice ?? a.sellingPrice ?? 0) > 0) ?? articles[0];
  if (!chosen) {
    throw new Error('No enabled article for the default agency');
  }
  return {
    agencyId: agency.id,
    articleId: chosen.id,
    articleName: chosen.commercialName || chosen.name || String(chosen.id),
    unitPrice: chosen.purchasePrice && chosen.purchasePrice > 0 ? chosen.purchasePrice : 100,
    creditSalePrice: Number(chosen.creditSalePrice ?? chosen.sellingPrice ?? 0),
  };
}

/** Delivers warehouse stock to a commercial through the v2 request workflow. */
export async function deliverCommercialStock(
  adminToken: string,
  agencyId: number,
  articleId: number,
  commercialUsername: string,
  quantity: number,
): Promise<void> {
  const createRes = await rawApi<{ id: number }>('/api/v2/commercial-stock-requests', {
    method: 'POST',
    token: adminToken,
    body: {
      agencyId,
      commercialUsername,
      activityType: 'CREDIT',
      items: [{ articleId, quantity }],
    },
  });
  if (createRes.status !== 201 && !createRes.ok) {
    throw new Error(`commercial request create failed: ${createRes.status} ${createRes.text}`);
  }
  const reqId = unwrapData<{ id: number }>(createRes.data).id;
  const val = await rawApi(`/api/v2/commercial-stock-requests/${reqId}/validate`, {
    method: 'POST',
    token: adminToken,
  });
  if (!val.ok) throw new Error(`validate failed: ${val.status} ${val.text}`);
  const prep = await rawApi<{ lines: Array<{ itemId?: number; id?: number }> }>(
    `/api/v2/commercial-stock-requests/${reqId}/preparation`,
    { token: adminToken },
  );
  if (!prep.ok) throw new Error(`preparation failed: ${prep.status} ${prep.text}`);
  const itemId = unwrapData<{ lines: Array<{ itemId?: number; id?: number }> }>(prep.data).lines[0];
  const lineId = itemId?.itemId ?? itemId?.id;
  const prepared = await rawApi(`/api/v2/commercial-stock-requests/${reqId}/prepare`, {
    method: 'POST',
    token: adminToken,
    body: { lines: [{ itemId: lineId, quantityPrepared: quantity }] },
  });
  if (!prepared.ok) throw new Error(`prepare failed: ${prepared.status} ${prepared.text}`);
  const hand = await rawApi(`/api/v2/commercial-stock-requests/${reqId}/hand-over`, {
    method: 'POST',
    token: adminToken,
    body: { receivedBy: commercialUsername },
  });
  if (!hand.ok) throw new Error(`hand-over failed: ${hand.status} ${hand.text}`);
}

/** Creates a valid 2027 client passing all active validation rules (CNI, GPS, locality, photos). */
export async function createE2eClient(token: string, collector = 'ges003'): Promise<{ id: number; phone: string; fullName: string }> {
  let cardType = 'CNI';
  const rulesRes = await rawApi('/api/v1/clients/validation-rules', { token });
  if (rulesRes.ok) {
    const rules = unwrapData<{ idCardTypes?: Array<{ code: string; active?: boolean }> }>(rulesRes.data);
    const active = (rules.idCardTypes ?? []).find((t) => t.active !== false);
    if (active) cardType = active.code;
  }

  let quarter = 'Tokoin';
  const locRes = await rawApi('/api/v1/localities/all', { token });
  const locs = unwrapList<{ name: string }>(locRes.data);
  if (locs.length > 0) {
    quarter = locs[0]!.name;
  } else {
    const createdLoc = await rawApi('/api/v1/localities', {
      method: 'POST',
      token,
      body: { name: `LOC_${uniqueAlphaName('E')}` },
    });
    if (createdLoc.ok) {
      quarter = unwrapData<{ name: string }>(createdLoc.data).name;
    }
  }

  const firstname = uniqueAlphaName('Kofi');
  const lastname = uniqueAlphaName('Elys');
  const phone = uniqueTogoPhone(randomInt(0, 500));
  const cardID = `TG${Date.now().toString().slice(-7)}${randomInt(10, 99)}`;

  const res = await rawApi<{ id: number }>('/api/v1/clients', {
    method: 'POST',
    token,
    body: {
      firstname,
      lastname,
      address: 'Tokoin Hopital, Lome',
      phone,
      cardID,
      cardType,
      dateOfBirth: '1990-05-15',
      IDDoc: TINY_PNG_BASE64,
      profilPhoto: TINY_PNG_BASE64,
      collector,
      tontineCollector: collector,
      quarter,
      occupation: 'Commercant',
      clientType: 'CLIENT',
      phoneVerifiedWithClient: true,
      source: 'WEB',
      latitude: 6.1375,
      longitude: 1.2123,
    },
  });
  if (!res.ok) {
    throw new Error(`createE2eClient failed (${res.status}): ${res.text}`);
  }
  const created = unwrapData<{ id: number; activationStatus?: string }>(res.data);
  const id = created.id;
  let status = created.activationStatus;
  if (!status) {
    const got = await rawApi<{ activationStatus?: string }>(`/api/v1/clients/${id}`, { token });
    if (got.ok) {
      status = unwrapData<{ activationStatus?: string }>(got.data).activationStatus;
    }
  }
  // Après une bascule d'exercice, un client créé avant la date de coupure naît dormant.
  // Les parcours vente / tontine exigent une fiche active : le commercial assigné la renouvelle.
  if (status === 'DORMANT') {
    const renewer = collector === 'COM020' ? await signInAs('commercial') : await signInAs('gestionnaire');
    const renew = await rawApi(`/api/v1/clients/${id}/renew`, {
      method: 'POST',
      token: renewer.token,
      body: {
        firstname,
        lastname,
        address: 'Tokoin Hopital, Lome',
        phone,
        cardID,
        cardType,
        dateOfBirth: '1990-05-15',
        quarter,
        occupation: 'Commercant',
        collector,
        tontineCollector: collector,
        phoneVerifiedWithClient: true,
        profilPhoto: TINY_PNG_BASE64,
        cardPhoto: TINY_PNG_BASE64,
        source: 'WEB',
        latitude: 6.1375,
        longitude: 1.2123,
      },
    });
    if (!renew.ok) {
      throw new Error(`createE2eClient renew failed (${renew.status}): ${renew.text}`);
    }
  }
  return { id, phone, fullName: `${firstname} ${lastname}` };
}



/** Enables ENABLED_FIFO_STOCK_VALUATION parameter and activates FIFO stock valuation if needed. */
export async function ensureFifoEnabled(adminToken: string): Promise<void> {
  const statusRes = await rawApi<{ fifoEnabled?: boolean }>('/api/v1/stock/fifo/valuation', { token: adminToken });
  const fifoEnabled = statusRes.ok ? unwrapData<{ fifoEnabled?: boolean }>(statusRes.data).fifoEnabled : false;
  if (fifoEnabled) return;

  const pRes = await rawApi<{ id: number; key: string; value: string; description?: string }>(
    '/api/parameters/key/ENABLED_FIFO_STOCK_VALUATION',
    { token: adminToken },
  );
  if (pRes.ok) {
    const p = unwrapData<{ id: number; key: string; value: string; description?: string }>(pRes.data);
    if (p.value !== 'true') {
      const upd = await rawApi(`/api/parameters/${p.id}`, {
        method: 'PUT',
        token: adminToken,
        body: { key: p.key, value: 'true', description: p.description ?? '' },
      });
      if (!upd.ok) throw new Error(`FIFO param update failed: ${upd.status} ${upd.text}`);
    }
  }
  const act = await rawApi('/api/v1/stock/fifo/activate', { method: 'POST', token: adminToken });
  if (!act.ok) throw new Error(`FIFO activation failed: ${act.status} ${act.text}`);
}

/** Creates a supplier + free reception (submit as gestionnaire, validate as admin) to restock an agency article. */
export async function restockWarehouse(
  adminToken: string,
  agencyId: number,
  articleId: number,
  quantity: number,
  unitPrice: number,
  tagPrefix = 'RST',
): Promise<void> {
  const gesAuth = await signInAs('gestionnaire');
  const supRes = await rawApi<{ id: number }>('/api/v2/stock/suppliers', {
    method: 'POST',
    token: gesAuth.token,
    body: {
      code: `SUP-${uniqueTag(tagPrefix)}`,
      name: `Fournisseur ${tagPrefix} ${uniqueTag('S')}`,
      defaultLeadTimeDays: 1,
      active: true,
    },
  });
  if (![200, 201].includes(supRes.status)) {
    throw new Error(`Supplier create failed: ${supRes.status} ${supRes.text}`);
  }
  const supplierId = unwrapData<{ id: number }>(supRes.data).id;

  const recCreate = await rawApi<{ header?: { id: number }; id?: number }>('/api/v2/stock/receptions', {
    method: 'POST',
    token: gesAuth.token,
    body: {
      agencyId,
      supplierId,
      deliveryNoteNumber: `BL-${uniqueTag(tagPrefix)}`,
      lines: [
        {
          articleId,
          quantityReceived: quantity,
          quantityRejected: 0,
          unitPrice: Math.max(50, unitPrice),
          priceComment: `Réapprovisionnement E2E ${tagPrefix}`,
        },
      ],
    },
  });
  if (![200, 201].includes(recCreate.status)) {
    throw new Error(`Reception create failed: ${recCreate.status} ${recCreate.text}`);
  }
  const recPayload = unwrapData<{ header?: { id: number }; id?: number }>(recCreate.data);
  const recId = recPayload.header?.id ?? recPayload.id!;
  const sub = await rawApi(`/api/v2/stock/receptions/${recId}/submit`, { method: 'POST', token: gesAuth.token });
  if (!sub.ok) throw new Error(`Reception submit failed: ${sub.status} ${sub.text}`);
  const val = await rawApi(`/api/v2/stock/receptions/${recId}/validate`, { method: 'POST', token: adminToken });
  if (!val.ok) throw new Error(`Reception validate failed: ${val.status} ${val.text}`);
}
