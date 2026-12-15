import { FormControl } from '@angular/forms';
import { togoMobilePhoneValidator } from './togo-phone.validator';

describe('togoMobilePhoneValidator', () => {
  const validate = (value: unknown) => togoMobilePhoneValidator()(new FormControl(value));

  it('ignores empty values (handled by required)', () => {
    expect(validate('')).toBeNull();
    expect(validate(null)).toBeNull();
  });

  it('accepts a Togolese mobile number', () => {
    expect(validate('90 12 34 56')).toBeNull();
    expect(validate('+22879123456')).toBeNull();
  });

  it('flags numbers with an unknown prefix or wrong length', () => {
    expect(validate('94123456')).toEqual({ togoPhone: true });
    expect(validate('9012345')).toEqual({ togoPhone: true });
  });

  it('enforces server-provided prefixes and forbidden generic phones', () => {
    const custom = togoMobilePhoneValidator({
      allowedPrefixes: () => ['72', '90'],
      forbiddenPhones: () => ['90000000'],
    });
    expect(custom(new FormControl('72123456'))).toBeNull();
    expect(custom(new FormControl('90000000'))).toEqual({ togoPhone: true });
    expect(custom(new FormControl('99123456'))).toEqual({ togoPhone: true });
  });

  it('ignores a blank prefix and normalizes a forbidden number', () => {
    const custom = togoMobilePhoneValidator({
      allowedPrefixes: () => ['', '90'],
      forbiddenPhones: () => ['90 00 00 00'],
    });
    expect(custom(new FormControl('90123456'))).toBeNull();
    expect(custom(new FormControl('90000000'))).toEqual({ togoPhone: true });
    expect(custom(new FormControl('72123456'))).toEqual({ togoPhone: true });
  });
});
