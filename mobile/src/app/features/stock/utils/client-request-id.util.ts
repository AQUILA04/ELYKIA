/** Clé d'idempotence d'une demande : la même pour chaque envoi d'une même saisie. */
export function createClientRequestId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return `tontine-${Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')}`;
}
