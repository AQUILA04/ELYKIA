const UUID_BYTE_COUNT = 16;

function formatUuidV4(source: Uint8Array): string {
  const copy = new Uint8Array(source);
  copy[6] = (copy[6] & 0x0f) | 0x40;
  copy[8] = (copy[8] & 0x3f) | 0x80;
  const parts: string[] = [];
  for (let index = 0; index < copy.length; index++) {
    parts.push(copy[index].toString(16).padStart(2, '0'));
  }
  return [
    parts.slice(0, 4).join(''),
    parts.slice(4, 6).join(''),
    parts.slice(6, 8).join(''),
    parts.slice(8, 10).join(''),
    parts.slice(10, 16).join('')
  ].join('-');
}

/** Identifiant d'envoi d'une demande tontine. Utilise le générateur cryptographique du navigateur. */
export function createClientRequestId(): string {
  const deviceCrypto = globalThis.crypto;
  if (deviceCrypto?.randomUUID) {
    return deviceCrypto.randomUUID();
  }
  if (!deviceCrypto?.getRandomValues) {
    throw new Error('Le téléphone ne peut pas générer un identifiant de demande.');
  }
  return formatUuidV4(deviceCrypto.getRandomValues(new Uint8Array(UUID_BYTE_COUNT)));
}
