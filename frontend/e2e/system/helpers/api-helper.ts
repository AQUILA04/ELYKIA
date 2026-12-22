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
  const n = Math.floor(Date.now() + seedOffset + Math.random() * 1000);
  const prefix = prefixes[Math.abs(n) % prefixes.length]!;
  const rest = String(Math.abs(n) % 1_000_000).padStart(6, '0');
  return `${prefix}${rest}`;
}

/** Generates a unique alphabetic name (passes client name validator: letters only, no digits). */
export function uniqueAlphaName(prefix: string): string {
  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  let seed = Date.now() + Math.floor(Math.random() * 99999);
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += letters[seed % letters.length];
    seed = Math.floor(seed / letters.length);
  }
  return `${prefix}${suffix}`;
}

/** Generates a compact unique alphanumeric tag for references, codes, and notes. */
export function uniqueTag(prefix: string): string {
  return `${prefix}${Date.now().toString(36).slice(-5)}${Math.floor(Math.random() * 1000)}`.toUpperCase();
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
  const phone = uniqueTogoPhone(Math.floor(Math.random() * 500));
  const cardID = `TG${Date.now().toString().slice(-7)}${Math.floor(10 + Math.random() * 89)}`;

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
  const id = unwrapData<{ id: number }>(res.data).id;
  return { id, phone, fullName: `${firstname} ${lastname}` };
}


