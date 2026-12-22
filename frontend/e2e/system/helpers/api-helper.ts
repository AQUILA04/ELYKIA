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
