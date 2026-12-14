import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import { isValidTogoMobile, toUsername } from './phone-normalizer';

export interface TogoPhoneValidatorOptions {
  allowedPrefixes?: () => string[];
  forbiddenPhones?: () => string[];
}

/** Valide un numéro mobile togolais (laisse `Validators.required` gérer le champ vide). */
export function togoMobilePhoneValidator(options?: TogoPhoneValidatorOptions): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = control.value;
    if (raw == null || String(raw).trim() === '') {
      return null;
    }
    const normalized = toUsername(String(raw));
    const prefixes = options?.allowedPrefixes?.() ?? [];
    const forbidden = options?.forbiddenPhones?.() ?? [];
    if (forbidden.length > 0 && forbidden.includes(normalized)) {
      return { togoPhone: true };
    }
    if (prefixes.length > 0) {
      const ok = /^\d{8}$/.test(normalized) && prefixes.some((p) => normalized.startsWith(p));
      return ok ? null : { togoPhone: true };
    }
    return isValidTogoMobile(String(raw)) ? null : { togoPhone: true };
  };
}
