import { describe, expect, it } from 'vitest';
import { generateUuidV7, isNumericServerId, isUuid, legacySyncUid } from './uid.util';

describe('uid.util (Sync Engine v2)', () => {
  it('generates monotonic RFC 4122 UUIDv7 strings', () => {
    const a = generateUuidV7(1_735_300_000_000);
    const b = generateUuidV7(1_735_300_000_001);
    const c = generateUuidV7(1_735_300_000_002);

    expect(isUuid(a)).toBe(true);
    expect(isUuid(b)).toBe(true);
    expect(isUuid(c)).toBe(true);
    // Version nibble = 7
    expect(a.split('-')[2][0]).toBe('7');
    // Variant nibble = 8, 9, a, or b
    expect(['8', '9', 'a', 'b']).toContain(a.split('-')[3][0]);
    // Chronological ordering
    expect(a < b).toBe(true);
    expect(b < c).toBe(true);
  });

  it('computes deterministic legacySyncUid with byte-for-byte PostgreSQL V134 & Java SyncUidCodec parity', () => {
    // Vectors exacts validés contre PostgreSQL md5('elykia:sync:v2:...') et Java SyncUidCodec
    expect(legacySyncUid('CLIENT', 42)).toBe('e8aa2aa9-ad86-5036-98bc-7aed60221183');
    expect(legacySyncUid('client', '42')).toBe('e8aa2aa9-ad86-5036-98bc-7aed60221183');
    expect(legacySyncUid('DISTRIBUTION', 999)).toBe('22c28d66-2b00-5186-857e-530233eb3ac2');
    expect(legacySyncUid('CLIENT', 42)).not.toBe(legacySyncUid('CLIENT', 43));
  });

  it('distinguishes UUIDs from numeric legacy server IDs', () => {
    expect(isUuid('78b6fa8c-7ebe-5667-ab78-8aff42cf3bbd')).toBe(true);
    expect(isUuid('42')).toBe(false);
    expect(isNumericServerId('42')).toBe(true);
    expect(isNumericServerId(42)).toBe(true);
    expect(isNumericServerId('78b6fa8c-7ebe-5667-ab78-8aff42cf3bbd')).toBe(false);
    expect(isNumericServerId(null)).toBe(false);
  });
});
