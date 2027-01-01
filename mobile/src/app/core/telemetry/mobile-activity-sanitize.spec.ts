import { describe, expect, it } from 'vitest';
import { normalizeScreenRoute, sanitizeMobileActivityProps } from './mobile-activity-sanitize';
import { mapSyncMutationToActivityEvent } from './sync-mutation-audit.mapper';

describe('mobile-activity-sanitize', () => {
  it('strips sensitive keys and reserved fields, and truncates long strings', () => {
    const longText = 'a'.repeat(600);
    const sanitized = sanitizeMobileActivityProps({
      amount: 12000,
      password: 'secret',
      accessToken: 'jwt-123',
      cardPhoto: 'data:image/jpeg;base64,...',
      pin: '1234',
      entityType: 'RECOVERY',
      note: longText,
    });

    expect(sanitized).toEqual({
      amount: 12000,
      note: `${'a'.repeat(100)}…[truncated]`,
    });
  });

  it('returns null when no metadata remains', () => {
    expect(sanitizeMobileActivityProps({ password: 'x', message: 'hello' })).toBeNull();
  });

  it('normalizes numeric and UUID route segments', () => {
    expect(normalizeScreenRoute('/tabs/clients/42?tab=credits')).toBe('/tabs/clients/:id');
    expect(
      normalizeScreenRoute('/rm-tabs/credit/0194f1a0-7b2c-7000-8000-123456789abc#top'),
    ).toBe('/rm-tabs/credit/:uid');
  });
});

describe('sync-mutation-audit.mapper', () => {
  it('maps commercial and RM mutations to expected categories and event types', () => {
    expect(mapSyncMutationToActivityEvent('DISTRIBUTION', 'CREATE')).toEqual({
      category: 'BUSINESS',
      eventType: 'DISTRIBUTION_CREATED',
    });
    expect(mapSyncMutationToActivityEvent('RECOVERY', 'CREATE')).toEqual({
      category: 'BUSINESS',
      eventType: 'RECOVERY_RECORDED',
    });
    expect(mapSyncMutationToActivityEvent('RM_FIELD_VISIT', 'CREATE')).toEqual({
      category: 'RM_ACTION',
      eventType: 'RM_FIELD_VISIT_RECORDED',
    });
    expect(mapSyncMutationToActivityEvent('RM_CASH_REMITTANCE', 'CREATE')).toEqual({
      category: 'RM_ACTION',
      eventType: 'RM_CASH_REMITTANCE_CREATED',
    });
    expect(mapSyncMutationToActivityEvent('UNKNOWN_TYPE', 'CREATE')).toBeNull();
  });
});
