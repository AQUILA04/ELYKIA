/** Jour civil de l'agence (Africa/Lome), jamais l'horloge UTC brute. */
export function lomeBusinessDate(at: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Africa/Lome',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(at);
}

export function lomePayrollMonth(at: Date = new Date()): string {
  return lomeBusinessDate(at).slice(0, 7);
}
