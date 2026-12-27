/**
 * Utilitaires d'identité universelle immuable (`sync_uid`) pour le Mobile Sync Engine v2.
 *
 * - `generateUuidV7()` : génère un UUIDv7 monotone (RFC 9562) dès la création hors ligne.
 *   Cet identifiant devient la clé primaire définitive dans SQLite ET `sync_uid` côté PostgreSQL.
 * - `legacySyncUid(entityType, serverId)` : algorithme strictement identique au bit près à
 *   `public.elykia_legacy_sync_uid(p_entity_type, p_server_id)` en PostgreSQL (`V134`) et à
 *   `SyncUidCodec.legacySyncUid` en Java, permettant la migration 100 % hors ligne `v52 -> v53`.
 */

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const PREFIX = 'elykia:sync:v2:';

let lastTimestampMs = 0;
let lastSeq = 0;

export function isUuid(value: unknown): value is string {
  return typeof value === 'string' && UUID_REGEX.test(value.trim());
}

export function isNumericServerId(value: unknown): boolean {
  if (typeof value === 'number') {
    return Number.isInteger(value) && value > 0;
  }
  return typeof value === 'string' && /^\d+$/.test(value.trim());
}

/**
 * Génère un UUIDv7 (RFC 9562) ordonné chronologiquement et monotone dans le même milliseconde.
 */
export function generateUuidV7(nowMs: number = Date.now()): string {
  let ts = Math.max(0, Math.floor(nowMs));
  if (ts <= lastTimestampMs) {
    ts = lastTimestampMs;
    lastSeq = (lastSeq + 1) & 0x0fff;
    if (lastSeq === 0) {
      ts += 1;
      lastTimestampMs = ts;
    }
  } else {
    lastTimestampMs = ts;
    lastSeq = randomUint16() & 0x0fff;
  }

  const bytes = new Uint8Array(16);
  // 48-bit big-endian Unix timestamp (ms)
  bytes[0] = Math.floor(ts / 0x10000000000) & 0xff;
  bytes[1] = Math.floor(ts / 0x100000000) & 0xff;
  bytes[2] = (ts >>> 24) & 0xff;
  bytes[3] = (ts >>> 16) & 0xff;
  bytes[4] = (ts >>> 8) & 0xff;
  bytes[5] = ts & 0xff;

  // Version 7 (0111) + 12-bit monotonic sequence
  bytes[6] = 0x70 | ((lastSeq >>> 8) & 0x0f);
  bytes[7] = lastSeq & 0xff;

  // Variant RFC 4122 (10xxxxxx) + 62 bits aléatoires
  const rand = randomBytes(8);
  bytes[8] = (rand[0] & 0x3f) | 0x80;
  for (let i = 1; i < 8; i++) {
    bytes[8 + i] = rand[i];
  }

  return formatUuidBytes(bytes);
}

/**
 * Calcule le `sync_uid` déterministe d'une entité serveur historique `(entityType, serverId)`.
 * Strictement identique à `public.elykia_legacy_sync_uid` (PostgreSQL V134) et `SyncUidCodec.legacySyncUid` (Java).
 */
export function legacySyncUid(entityType: string, serverId: number | string): string {
  const normalizedType = String(entityType ?? '').trim().toLowerCase();
  const normalizedId = String(serverId ?? '').trim();
  if (!normalizedType || !normalizedId) {
    throw new Error(`legacySyncUid requires non-empty entityType and serverId (got ${entityType}, ${serverId})`);
  }
  const hex = md5Hex(`${PREFIX}${normalizedType}:${normalizedId}`);
  const variantByte = Number.parseInt(hex.slice(16, 18), 16);
  const rfcVariant = (variantByte & 0x3f) | 0x80;
  const variantHex = rfcVariant.toString(16).padStart(2, '0');
  return (
    `${hex.slice(0, 8)}-` +
    `${hex.slice(8, 12)}-` +
    `5${hex.slice(13, 16)}-` +
    `${variantHex}${hex.slice(18, 20)}-` +
    `${hex.slice(20, 32)}`
  );
}

function randomUint16(): number {
  const arr = randomBytes(2);
  return (arr[0] << 8) | arr[1];
}

function randomBytes(length: number): Uint8Array {
  if (typeof globalThis.crypto === 'undefined' || typeof globalThis.crypto.getRandomValues !== 'function') {
    throw new Error('Cryptographically secure random number generator (crypto.getRandomValues) is unavailable.');
  }
  const arr = new Uint8Array(length);
  globalThis.crypto.getRandomValues(arr);
  return arr;
}

function formatUuidBytes(bytes: Uint8Array): string {
  const hex = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20, 32)}`;
}

// ----------------------------------------------------------------------------
// Implémentation MD5 UTF-8 pure (RFC 1321) — zéro dépendance Node/WebCrypto
// ----------------------------------------------------------------------------
function md5Hex(input: string): string {
  const utf8 = encodeUtf8(input);
  const bitLen = utf8.length * 8;
  const paddedLen = (((utf8.length + 8) >> 6) + 1) << 6;
  const buf = new Uint8Array(paddedLen);
  buf.set(utf8);
  buf[utf8.length] = 0x80;

  const view = new DataView(buf.buffer);
  view.setUint32(paddedLen - 8, bitLen >>> 0, true);
  view.setUint32(paddedLen - 4, Math.floor(bitLen / 0x100000000) >>> 0, true);

  let a0 = 0x67452301;
  let b0 = 0xefcdab89;
  let c0 = 0x98badcfe;
  let d0 = 0x10325476;

  const S = [
    7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
    5,  9, 14, 20, 5,  9, 14, 20, 5,  9, 14, 20, 5,  9, 14, 20,
    4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
    6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21
  ];

  const K = [
    0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613, 0xfd469501,
    0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193, 0xa679438e, 0x49b40821,
    0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d, 0x02441453, 0xd8a1e681, 0xe7d3fbc8,
    0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed, 0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a,
    0xfffa3942, 0x8771f681, 0x6d9d6122, 0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70,
    0x289b7ec6, 0xeaa127fa, 0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665,
    0xf4292244, 0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
    0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb, 0xeb86d391
  ];

  const M = new Uint32Array(16);
  for (let offset = 0; offset < paddedLen; offset += 64) {
    for (let i = 0; i < 16; i++) {
      M[i] = view.getUint32(offset + i * 4, true);
    }

    let A = a0;
    let B = b0;
    let C = c0;
    let D = d0;

    for (let i = 0; i < 64; i++) {
      let F: number;
      let g: number;
      if (i < 16) {
        F = (B & C) | (~B & D);
        g = i;
      } else if (i < 32) {
        F = (D & B) | (~D & C);
        g = (5 * i + 1) & 15;
      } else if (i < 48) {
        F = B ^ C ^ D;
        g = (3 * i + 5) & 15;
      } else {
        F = C ^ (B | ~D);
        g = (7 * i) & 15;
      }
      F = (F + A + K[i] + M[g]) >>> 0;
      A = D;
      D = C;
      C = B;
      B = (B + rotl32(F, S[i])) >>> 0;
    }

    a0 = (a0 + A) >>> 0;
    b0 = (b0 + B) >>> 0;
    c0 = (c0 + C) >>> 0;
    d0 = (d0 + D) >>> 0;
  }

  return toLittleEndianHex(a0) + toLittleEndianHex(b0) + toLittleEndianHex(c0) + toLittleEndianHex(d0);
}

function rotl32(x: number, n: number): number {
  return ((x << n) | (x >>> (32 - n))) >>> 0;
}

function toLittleEndianHex(n: number): string {
  return (
    (n & 0xff).toString(16).padStart(2, '0') +
    ((n >>> 8) & 0xff).toString(16).padStart(2, '0') +
    ((n >>> 16) & 0xff).toString(16).padStart(2, '0') +
    ((n >>> 24) & 0xff).toString(16).padStart(2, '0')
  );
}

function encodeUtf8(str: string): Uint8Array {
  if (typeof TextEncoder !== 'undefined') {
    return new TextEncoder().encode(str);
  }
  const out: number[] = [];
  for (let i = 0; i < str.length; i++) {
    let code = str.charCodeAt(i);
    if (code < 0x80) {
      out.push(code);
    } else if (code < 0x800) {
      out.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
    } else {
      out.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
    }
  }
  return new Uint8Array(out);
}
