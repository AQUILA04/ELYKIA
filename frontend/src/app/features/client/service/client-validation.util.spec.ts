import { describe, it, expect } from 'vitest';
import {
  DEFAULT_CLIENT_VALIDATION_RULES,
  collectMissingClientCriteria,
  normalizeTogoPhone,
  validateClientBirthDate,
  validateClientCard,
  validateClientName,
  validateClientPhone,
  validateContactPerson,
} from './client-validation.util';

describe('frontend client-validation.util (Validation Clients 2027)', () => {
  it('normalizes Togo phone numbers and enforces 8 digits, allowed prefixes, and forbidden generics', () => {
    expect(normalizeTogoPhone('+228 90 12 34 56')).toBe('90123456');
    expect(validateClientPhone('90123456')).toBeNull();
    expect(validateClientPhone('72123456')).toBeNull();
    expect(validateClientPhone('901234567')).not.toBeNull();
    expect(validateClientPhone('44123456')).not.toBeNull();
    expect(validateClientPhone('90000000')).not.toBeNull();
  });

  it('enforces dynamic minAge using exact month and day', () => {
    const today = new Date('2027-03-10T00:00:00Z');
    expect(validateClientBirthDate('2009-03-10', DEFAULT_CLIENT_VALIDATION_RULES, today)).toBeNull();
    expect(validateClientBirthDate('2009-03-11', DEFAULT_CLIENT_VALIDATION_RULES, today)).not.toBeNull();
  });

  it('rejects names with digits or fewer than 2 letters', () => {
    expect(validateClientName('Kodjo', 'Le prénom')).toBeNull();
    expect(validateClientName('K2', 'Le prénom')).not.toBeNull();
    expect(validateClientName('A', 'Le nom')).not.toBeNull();
  });

  it('rejects generic card IDs and duplicate contact person phone', () => {
    expect(validateClientCard('CNI', 'TG-889900')).toBeNull();
    expect(validateClientCard('CNI', '00000000')).not.toBeNull();
    expect(validateContactPerson('Kofi', '90123456', '90123456')).not.toBeNull();
    expect(validateContactPerson('Kofi', '91123456', '90123456')).toBeNull();
  });

  it('lists all missing criteria (RG-02) including card photo and phone verification on renewal', () => {
    const missing = collectMissingClientCriteria(
      {
        firstname: 'Afi',
        lastname: 'Mensah',
        phone: '90123456',
        address: 'Tokoin',
        quarter: 'Tokoin',
        occupation: 'Commerçante',
        dateOfBirth: '1995-05-01',
        cardType: 'CNI',
        cardID: 'TG-123456',
        phoneVerifiedWithClient: false,
      },
      DEFAULT_CLIENT_VALIDATION_RULES,
      { hasCardPhoto: false, requirePhoneVerified: true, today: new Date('2027-03-10T00:00:00Z') }
    );
    expect(missing.length).toBe(2);
    expect(missing[0]).toContain('photo');
    expect(missing[1]).toContain('vérifié');
  });
});
