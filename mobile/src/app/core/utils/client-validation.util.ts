export interface ClientIdCardTypeRule {
  id?: number;
  code: string;
  label: string;
  regexPattern?: string | null;
  minLength: number;
  maxLength: number;
  active: boolean;
}

export interface ClientValidationRules {
  minAge: number;
  contactPersonRequired: boolean;
  idCardPhotoRequired: boolean;
  strictValidationEnabled: boolean;
  activeCycleYear: number;
  allowedPhonePrefixes: string[];
  forbiddenGenericPhones: string[];
  forbiddenGenericCardIds: string[];
  idCardTypes: ClientIdCardTypeRule[];
  updatedAt?: string | null;
  updatedBy?: string | null;
}

export const DEFAULT_CLIENT_VALIDATION_RULES: ClientValidationRules = {
  minAge: 18,
  contactPersonRequired: false,
  idCardPhotoRequired: true,
  strictValidationEnabled: true,
  activeCycleYear: 2027,
  allowedPhonePrefixes: ['90', '91', '92', '93', '96', '97', '98', '99', '70', '71', '72', '78', '79'],
  forbiddenGenericPhones: ['00000000', '90000000', '91000000', '99999999'],
  forbiddenGenericCardIds: ['00000000', 'XXXX'],
  idCardTypes: [
    { code: 'CNI', label: "Carte nationale d'identité (CNI)", regexPattern: '^[A-Za-z0-9\\-/]{6,30}$', minLength: 6, maxLength: 30, active: true },
    { code: 'CARTE_ELECTEUR', label: "Carte d'électeur", regexPattern: '^[A-Za-z0-9\\-/]{6,30}$', minLength: 6, maxLength: 30, active: true },
    { code: 'PASSEPORT', label: 'Passeport', regexPattern: '^[A-Za-z0-9\\-/]{6,20}$', minLength: 6, maxLength: 20, active: true },
    { code: 'PERMIS_CONDUIRE', label: 'Permis de conduire', regexPattern: '^[A-Za-z0-9\\-/]{5,25}$', minLength: 5, maxLength: 25, active: true },
    { code: 'CARTE_CONSULAIRE', label: 'Carte consulaire', regexPattern: '^[A-Za-z0-9\\-/]{5,30}$', minLength: 5, maxLength: 30, active: true },
    { code: 'ATTESTATION_IDENTITE', label: "Attestation d'identité", regexPattern: '^[A-Za-z0-9\\-/]{5,30}$', minLength: 5, maxLength: 30, active: true },
  ],
};

export interface ClientValidationInput {
  firstname?: string | null;
  lastname?: string | null;
  phone?: string | null;
  address?: string | null;
  quarter?: string | null;
  occupation?: string | null;
  dateOfBirth?: string | null;
  cardType?: string | null;
  cardID?: string | null;
  contactPersonName?: string | null;
  contactPersonPhone?: string | null;
  phoneVerifiedWithClient?: boolean | null;
}

/**
 * Normalise un numéro togolais : retire espaces, tirets, points et indicatif +228 / 00228.
 */
export function normalizeTogoPhone(raw?: string | null): string {
  if (!raw) {
    return '';
  }
  let cleaned = raw.trim().replace(/[\s\-().]/g, '');
  if (cleaned.startsWith('+228')) {
    cleaned = cleaned.slice(4);
  } else if (cleaned.startsWith('00228')) {
    cleaned = cleaned.slice(5);
  } else if (cleaned.startsWith('228') && cleaned.length === 11) {
    cleaned = cleaned.slice(3);
  }
  return cleaned;
}

export function validateClientPhone(
  raw: string | null | undefined,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES
): string | null {
  const phone = normalizeTogoPhone(raw);
  if (!phone) {
    return 'Le numéro de téléphone est obligatoire.';
  }
  if (!/^[0-9]{8}$/.test(phone)) {
    return 'Le numéro de téléphone doit contenir exactement 8 chiffres.';
  }
  const prefixes = rules.allowedPhonePrefixes?.length
    ? rules.allowedPhonePrefixes
    : DEFAULT_CLIENT_VALIDATION_RULES.allowedPhonePrefixes;
  const prefix = phone.slice(0, 2);
  if (!prefixes.includes(prefix)) {
    return `Préfixe téléphonique non autorisé (${prefix}). Préfixes valides : ${prefixes.join(', ')}.`;
  }
  const forbidden = (rules.forbiddenGenericPhones || []).map(p => normalizeTogoPhone(p));
  if (forbidden.includes(phone)) {
    return 'Ce numéro générique ou fictif est interdit.';
  }
  return null;
}

export function validateClientName(raw: string | null | undefined, fieldLabel: string): string | null {
  const trimmed = (raw || '').trim();
  if (!trimmed) {
    return `${fieldLabel} est obligatoire.`;
  }
  if (/[0-9]/.test(trimmed)) {
    return `${fieldLabel} ne doit pas contenir de chiffres.`;
  }
  const letters = trimmed.replace(/[^A-Za-zÀ-ÖØ-öø-ÿ]/g, '');
  if (letters.length < 2) {
    return `${fieldLabel} doit contenir au moins 2 lettres.`;
  }
  return null;
}

export function calculateAge(dateOfBirth: Date, today: Date = new Date()): number {
  let age = today.getFullYear() - dateOfBirth.getFullYear();
  const monthDiff = today.getMonth() - dateOfBirth.getMonth();
  if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < dateOfBirth.getDate())) {
    age--;
  }
  return age;
}

export function validateClientBirthDate(
  raw: string | null | undefined,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES,
  today: Date = new Date()
): string | null {
  if (!raw || !raw.trim()) {
    return 'La date de naissance est obligatoire.';
  }
  const parsed = new Date(raw);
  if (Number.isNaN(parsed.getTime())) {
    return 'Date de naissance invalide.';
  }
  if (parsed.getTime() > today.getTime()) {
    return 'La date de naissance ne peut pas être dans le futur.';
  }
  const minAge = rules.minAge ?? 18;
  const age = calculateAge(parsed, today);
  if (age < minAge) {
    return `Le client doit avoir au moins ${minAge} ans (âge actuel : ${age} ans).`;
  }
  return null;
}

export function findMatchingIdCardType(
  cardType: string | null | undefined,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES
): ClientIdCardTypeRule | undefined {
  if (!cardType?.trim()) {
    return undefined;
  }
  const needle = cardType.trim().toLowerCase();
  const activeTypes = (rules.idCardTypes || DEFAULT_CLIENT_VALIDATION_RULES.idCardTypes).filter(t => t.active);
  return activeTypes.find(
    t => t.code.toLowerCase() === needle || t.label.toLowerCase() === needle
  );
}

export function validateClientCard(
  cardType: string | null | undefined,
  cardID: string | null | undefined,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES
): string | null {
  if (!cardType?.trim()) {
    return "Le type de pièce d'identité est obligatoire.";
  }
  const id = (cardID || '').trim();
  if (!id) {
    return "Le numéro de pièce d'identité est obligatoire.";
  }
  const forbidden = (rules.forbiddenGenericCardIds || []).map(v => v.trim().toUpperCase());
  if (forbidden.includes(id.toUpperCase())) {
    return "Ce numéro de pièce d'identité générique est interdit.";
  }
  const matched = findMatchingIdCardType(cardType, rules);
  if (matched) {
    if (id.length < matched.minLength || id.length > matched.maxLength) {
      return `Le numéro (${matched.label}) doit contenir entre ${matched.minLength} et ${matched.maxLength} caractères.`;
    }
    if (matched.regexPattern) {
      try {
        const regex = new RegExp(matched.regexPattern);
        if (!regex.test(id)) {
          return `Format de numéro invalide pour ${matched.label}.`;
        }
      } catch {
        // Ignorer une regex mal configurée côté serveur
      }
    }
  } else if (id.length < 4) {
    return "Le numéro de pièce d'identité est trop court (minimum 4 caractères).";
  }
  return null;
}

export function validateContactPerson(
  contactName: string | null | undefined,
  contactPhone: string | null | undefined,
  clientPhone: string | null | undefined,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES
): string | null {
  const hasName = !!contactName?.trim();
  const hasPhone = !!contactPhone?.trim();
  if (rules.contactPersonRequired && (!hasName || !hasPhone)) {
    return 'La personne à contacter (nom et téléphone) est obligatoire.';
  }
  if (hasPhone) {
    const phoneErr = validateClientPhone(contactPhone, rules);
    if (phoneErr) {
      return `Téléphone personne à contacter : ${phoneErr}`;
    }
    const normalizedContact = normalizeTogoPhone(contactPhone);
    const normalizedClient = normalizeTogoPhone(clientPhone);
    if (normalizedClient && normalizedContact === normalizedClient) {
      return 'Le numéro de la personne à contacter doit être différent de celui du client.';
    }
  }
  return null;
}

/**
 * Liste ordonnée des critères manquants ou invalides (RG-02) pour bloquer la validation et guider la saisie.
 */
export function collectMissingClientCriteria(
  input: ClientValidationInput,
  rules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES,
  options?: {
    hasCardPhoto?: boolean;
    requirePhoneVerified?: boolean;
    today?: Date;
  }
): string[] {
  const errors: string[] = [];

  const firstErr = validateClientName(input.firstname, 'Le prénom');
  if (firstErr) errors.push(firstErr);

  const lastErr = validateClientName(input.lastname, 'Le nom');
  if (lastErr) errors.push(lastErr);

  const phoneErr = validateClientPhone(input.phone, rules);
  if (phoneErr) errors.push(phoneErr);

  const dobErr = validateClientBirthDate(input.dateOfBirth, rules, options?.today);
  if (dobErr) errors.push(dobErr);

  if (!input.address?.trim()) {
    errors.push("L'adresse est obligatoire.");
  }
  if (!input.quarter?.trim()) {
    errors.push('Le quartier / localité est obligatoire.');
  }
  if (!input.occupation?.trim()) {
    errors.push('La profession est obligatoire.');
  }

  const cardErr = validateClientCard(input.cardType, input.cardID, rules);
  if (cardErr) errors.push(cardErr);

  const contactErr = validateContactPerson(
    input.contactPersonName,
    input.contactPersonPhone,
    input.phone,
    rules
  );
  if (contactErr) errors.push(contactErr);

  if (rules.idCardPhotoRequired && options?.hasCardPhoto === false) {
    errors.push("La photo de la pièce d'identité est obligatoire.");
  }

  if (options?.requirePhoneVerified && !input.phoneVerifiedWithClient) {
    errors.push('Confirmez que le numéro de téléphone a été vérifié avec le client.');
  }

  return errors;
}

export function isClientActiveForCycle(client: {
  activationStatus?: string | null;
  pendingRenewal?: boolean | number | null;
}): boolean {
  if (client.pendingRenewal === true || client.pendingRenewal === 1) {
    return true;
  }
  const status = (client.activationStatus || 'ACTIVE').toUpperCase();
  return status === 'ACTIVE';
}

export function isClientDormant(client: {
  activationStatus?: string | null;
  pendingRenewal?: boolean | number | null;
}): boolean {
  if (client.pendingRenewal === true || client.pendingRenewal === 1) {
    return false;
  }
  return (client.activationStatus || '').toUpperCase() === 'DORMANT';
}
