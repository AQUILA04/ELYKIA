import { describe, it, expect } from 'vitest';
import {
  DEFAULT_CLIENT_VALIDATION_RULES,
  collectMissingClientCriteria,
  isClientActiveForCycle,
  isClientDormant,
  normalizeTogoPhone,
  validateClientBirthDate,
  validateClientCard,
  validateClientName,
  validateClientPhone,
  validateContactPerson,
} from './client-validation.util';

describe('client-validation.util (Validation Clients 2027)', () => {
  it('normalizes Togo phone numbers with spaces or +228 prefix', () => {
    expect(normalizeTogoPhone('+228 90 12 34 56')).toBe('90123456');
    expect(normalizeTogoPhone('00228-72-11-22-33')).toBe('72112233');
    expect(normalizeTogoPhone('91 22 33 44')).toBe('91223344');
  });

  it('rejects unanchored >8 digit phones, invalid prefixes, and forbidden generic phones (RG-04)', () => {
    expect(validateClientPhone('90123456')).toBeNull();
    expect(validateClientPhone('72123456')).toBeNull();
    expect(validateClientPhone('901234569')).not.toBeNull();
    expect(validateClientPhone('55123456')).not.toBeNull();
    expect(validateClientPhone('90000000')).not.toBeNull();
    expect(validateClientPhone('00000000')).not.toBeNull();
  });

  it('validates names without digits and at least 2 letters', () => {
    expect(validateClientName('Afi', 'Le prénom')).toBeNull();
    expect(validateClientName('A', 'Le prénom')).not.toBeNull();
    expect(validateClientName('Afi123', 'Le prénom')).not.toBeNull();
  });

  it('validates exact minAge using month and day', () => {
    const today = new Date('2027-06-15T12:00:00Z');
    expect(validateClientBirthDate('2009-06-15', DEFAULT_CLIENT_VALIDATION_RULES, today)).toBeNull();
    expect(validateClientBirthDate('2009-06-16', DEFAULT_CLIENT_VALIDATION_RULES, today)).not.toBeNull();
    expect(validateClientBirthDate('2029-01-01', DEFAULT_CLIENT_VALIDATION_RULES, today)).not.toBeNull();
  });

  it('rejects forbidden generic card IDs and enforces card length', () => {
    expect(validateClientCard('CNI', 'TG-123456')).toBeNull();
    expect(validateClientCard('CNI', '00000000')).not.toBeNull();
    expect(validateClientCard('CNI', 'XXXX')).not.toBeNull();
    expect(validateClientCard('CNI', '123')).not.toBeNull();
  });

  it('rejects contact person phone equal to client phone', () => {
    expect(validateContactPerson('Kofi', '90123456', '90123456')).not.toBeNull();
    expect(validateContactPerson('Kofi', '91123456', '90123456')).toBeNull();
  });

  it('collects all missing criteria (RG-02) including photo and phone verification on renewal', () => {
    const missing = collectMissingClientCriteria(
      {
        firstname: 'K',
        lastname: 'Mensah',
        phone: '90000000',
        address: 'Rue 1',
        quarter: '',
        occupation: 'Commerçante',
        dateOfBirth: '2012-01-01',
        cardType: 'CNI',
        cardID: '00000000',
        phoneVerifiedWithClient: false,
      },
      DEFAULT_CLIENT_VALIDATION_RULES,
      { hasCardPhoto: false, requirePhoneVerified: true, today: new Date('2027-06-15T00:00:00Z') }
    );
    expect(missing.length).toBeGreaterThanOrEqual(6);
    expect(missing.some(m => m.includes('photo'))).toBe(true);
    expect(missing.some(m => m.includes('vérifié'))).toBe(true);
  });

  it('distinguishes ACTIVE, pendingRenewal (local), and DORMANT clients', () => {
    expect(isClientActiveForCycle({ activationStatus: 'ACTIVE', pendingRenewal: false })).toBe(true);
    expect(isClientActiveForCycle({ activationStatus: 'DORMANT', pendingRenewal: false })).toBe(false);
    expect(isClientDormant({ activationStatus: 'DORMANT', pendingRenewal: false })).toBe(true);
    expect(isClientActiveForCycle({ activationStatus: 'DORMANT', pendingRenewal: true })).toBe(true);
    expect(isClientDormant({ activationStatus: 'DORMANT', pendingRenewal: true })).toBe(false);
    expect(isClientActiveForCycle({ activationStatus: 'ARCHIVED', pendingRenewal: false })).toBe(false);
  });
});
