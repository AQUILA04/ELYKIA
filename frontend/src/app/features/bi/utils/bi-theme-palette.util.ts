/**
 * Résout la palette graphique des tableaux de bord BI à partir des tokens CSS
 * `--ely-*` configurés par le profil entreprise (CompanyBrandingService).
 * Aucune couleur hexadécimale figée.
 */
export interface BiChartPalette {
  primary: string;
  accent: string;
  primarySubtle: string;
  ok: string;
  warn: string;
  late: string;
  muted: string;
  info: string;
  fontSans: string;
}

function readToken(name: string, fallback: string): string {
  if (typeof window === 'undefined' || typeof document === 'undefined') {
    return fallback;
  }
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return value || fallback;
}

export function getBiChartPalette(): BiChartPalette {
  return {
    primary: readToken('--ely-color-primary', 'rgb(10, 36, 114)'),
    accent: readToken('--ely-color-accent', 'rgb(21, 101, 192)'),
    primarySubtle: readToken('--ely-color-primary-subtle', 'rgb(232, 237, 248)'),
    ok: readToken('--ely-status-ok', 'rgb(46, 125, 50)'),
    warn: readToken('--ely-status-warn', 'rgb(146, 96, 10)'),
    late: readToken('--ely-status-late', 'rgb(181, 72, 0)'),
    muted: readToken('--ely-text-subtle', 'rgb(100, 116, 139)'),
    info: readToken('--ely-status-info', 'rgb(10, 36, 114)'),
    fontSans: readToken('--ely-font-sans', 'sans-serif'),
  };
}
