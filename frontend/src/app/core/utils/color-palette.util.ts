import {
  BrandDesignTokensConfig,
  BrandFontMono,
  BrandFontSans,
  BrandRadiusPreset,
  DEFAULT_BRAND_COLORS,
} from '@core/models/company-branding.model';

const HEX_COLOR_RE = /^#[0-9a-fA-F]{6}$/;

export const MIN_WCAG_AA_CONTRAST = 4.5;
export const WHITE_HEX = '#ffffff';
export const DEFAULT_PRIMARY_HEX = '#0a2472';

export interface RgbColor {
  r: number;
  g: number;
  b: number;
}

const FONT_SANS_STACKS: Record<BrandFontSans, string> = {
  INTER: "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif",
  PLUS_JAKARTA_SANS: "'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif",
  ROBOTO: "'Roboto', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif",
};

const FONT_MONO_STACKS: Record<BrandFontMono, string> = {
  DM_MONO: "'DM Mono', ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace",
  ROBOTO_MONO: "'Roboto Mono', ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace",
};

const RADIUS_SCALE: Record<BrandRadiusPreset, { sm: string; md: string; lg: string }> = {
  SHARP: { sm: '4px', md: '6px', lg: '10px' },
  DEFAULT: { sm: '8px', md: '12px', lg: '16px' },
  ROUNDED: { sm: '12px', md: '16px', lg: '22px' },
};

export function isValidHexColor(value: string | null | undefined): value is string {
  return typeof value === 'string' && HEX_COLOR_RE.test(value.trim());
}

export function normalizeHexColor(value: string | null | undefined, fallback: string): string {
  if (isValidHexColor(value)) {
    return value.trim().toLowerCase();
  }
  return fallback.toLowerCase();
}

export function hexToRgb(hex: string): RgbColor {
  const clean = normalizeHexColor(hex, DEFAULT_BRAND_COLORS.primaryColor).slice(1);
  return {
    r: parseInt(clean.slice(0, 2), 16),
    g: parseInt(clean.slice(2, 4), 16),
    b: parseInt(clean.slice(4, 6), 16),
  };
}

export function rgbToHex({ r, g, b }: RgbColor): string {
  const clamp = (n: number) => Math.max(0, Math.min(255, Math.round(n)));
  const toHex = (n: number) => clamp(n).toString(16).padStart(2, '0');
  return `#${toHex(r)}${toHex(g)}${toHex(b)}`;
}

export function hexToRgbTuple(hex: string): string {
  const { r, g, b } = hexToRgb(hex);
  return `${r}, ${g}, ${b}`;
}

/**
 * Linearly blends two hex colors. weightA in [0, 1] is the proportion of hexA.
 */
export function mixHex(hexA: string, hexB: string, weightA: number): string {
  const w = Math.max(0, Math.min(1, weightA));
  const a = hexToRgb(hexA);
  const b = hexToRgb(hexB);
  return rgbToHex({
    r: a.r * w + b.r * (1 - w),
    g: a.g * w + b.g * (1 - w),
    b: a.b * w + b.b * (1 - w),
  });
}

export function darkenHex(hex: string, amount: number): string {
  return mixHex('#000000', hex, amount);
}

export function lightenHex(hex: string, amount: number): string {
  return mixHex('#ffffff', hex, amount);
}

export function getRelativeLuminance(hex: string): number {
  const { r, g, b } = hexToRgb(hex);
  const channel = (c: number) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  };
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
}

export function getContrastRatio(hexA: string, hexB: string): number {
  const lumA = getRelativeLuminance(hexA);
  const lumB = getRelativeLuminance(hexB);
  const lighter = Math.max(lumA, lumB);
  const darker = Math.min(lumA, lumB);
  return (lighter + 0.05) / (darker + 0.05);
}

export function isDarkColor(hex: string): boolean {
  return getRelativeLuminance(hex) < 0.35;
}

export function getContrastTextColor(bgHex: string): '#ffffff' | '#0f172a' {
  return isDarkColor(bgHex) ? '#ffffff' : '#0f172a';
}

export function resolveFontSansStack(fontSans?: BrandFontSans | null): string {
  if (fontSans && fontSans in FONT_SANS_STACKS) {
    return FONT_SANS_STACKS[fontSans];
  }
  return FONT_SANS_STACKS.INTER;
}

export function resolveFontMonoStack(fontMono?: BrandFontMono | null): string {
  if (fontMono && fontMono in FONT_MONO_STACKS) {
    return FONT_MONO_STACKS[fontMono];
  }
  return FONT_MONO_STACKS.DM_MONO;
}

export function resolveRadiusScale(preset?: BrandRadiusPreset | null): { sm: string; md: string; lg: string } {
  if (preset && preset in RADIUS_SCALE) {
    return RADIUS_SCALE[preset];
  }
  return RADIUS_SCALE.DEFAULT;
}

/**
 * Generates the complete set of CSS custom properties applied on `:root`:
 * - Level-2 semantic tokens (`--ely-*`) consumed by all new UI components and pages
 * - Level-1 brand primitives (`--brand-*`) and legacy aliases (`--navy*`, `--teal*`, `--ad-*`)
 *   kept synchronized during the migration.
 */
export function buildBrandCssVariables(
  config: Partial<BrandDesignTokensConfig>,
): Record<string, string> {
  const primary = normalizeHexColor(config.primaryColor, DEFAULT_BRAND_COLORS.primaryColor);
  const secondary = normalizeHexColor(config.secondaryColor, DEFAULT_BRAND_COLORS.secondaryColor);
  const accent = normalizeHexColor(config.accentColor, DEFAULT_BRAND_COLORS.accentColor);
  const sidebarBg = normalizeHexColor(config.sidebarBgColor, DEFAULT_BRAND_COLORS.sidebarBgColor);
  const sidebarText = normalizeHexColor(config.sidebarTextColor, DEFAULT_BRAND_COLORS.sidebarTextColor);
  const bg = normalizeHexColor(config.backgroundColor, DEFAULT_BRAND_COLORS.backgroundColor);

  const primaryHover = darkenHex(primary, 0.24);
  const primaryDark = darkenHex(primary, 0.26);
  const primaryDarker = darkenHex(primary, 0.42);
  const primaryMid = lightenHex(primary, 0.14);
  const primaryLight = lightenHex(primary, 0.3);
  const primary100 = lightenHex(primary, 0.76);
  const primarySubtle = lightenHex(primary, 0.89);
  const primarySurface = lightenHex(primary, 0.94);
  const onPrimary = getContrastTextColor(primary);

  const secondaryDark = darkenHex(secondary, 0.2);
  const secondaryPale = lightenHex(secondary, 0.88);

  const accentDark = darkenHex(accent, 0.18);
  const accentLight = lightenHex(accent, 0.18);
  const accentSoft = lightenHex(accent, 0.45);
  const accentPale = lightenHex(accent, 0.86);

  const sidebarIsDark = isDarkColor(sidebarBg);
  const sidebarHoverBg = sidebarIsDark
    ? lightenHex(sidebarBg, 0.1)
    : primarySubtle;
  const sidebarBorder = sidebarIsDark
    ? 'rgba(255, 255, 255, 0.12)'
    : '#e2e8f0';
  const sidebarMutedText = sidebarIsDark
    ? mixHex(sidebarText, sidebarBg, 0.65)
    : '#64748b';
  const sidebarActiveBg = sidebarIsDark ? primaryMid : primary;
  const sidebarActiveText = getContrastTextColor(sidebarActiveBg);

  const primaryRgb = hexToRgbTuple(primary);
  const secondaryRgb = hexToRgbTuple(secondary);
  const accentRgb = hexToRgbTuple(accent);

  const inkText = mixHex(primary, '#0f172a', 0.12);
  const fontSans = resolveFontSansStack(config.fontSans);
  const fontMono = resolveFontMonoStack(config.fontMono);
  const radius = resolveRadiusScale(config.radiusPreset);

  return {
    // ── Level 2: Semantic ELYKIA Design Tokens (--ely-*) ──────────────────
    '--ely-color-primary': primary,
    '--ely-color-primary-hover': primaryHover,
    '--ely-color-primary-subtle': primarySubtle,
    '--ely-color-primary-surface': primarySurface,
    '--ely-color-primary-rgb': primaryRgb,
    '--ely-color-on-primary': onPrimary,
    '--ely-color-accent': secondary,
    '--ely-color-accent-subtle': secondaryPale,

    '--ely-text': inkText,
    '--ely-text-muted': '#4a5568',
    '--ely-text-subtle': '#64748b',

    '--ely-surface-page': bg,
    '--ely-surface-card': '#ffffff',
    '--ely-border': '#e2e8f0',
    '--ely-border-strong': '#cbd5e1',

    '--ely-status-late': '#b54800',
    '--ely-status-late-bg': '#fff3e6',
    '--ely-status-warn': '#92600a',
    '--ely-status-warn-bg': '#fff8e1',
    '--ely-status-ok': '#2e7d32',
    '--ely-status-ok-bg': '#e8f5e9',
    '--ely-status-info': primary,
    '--ely-status-info-bg': primarySurface,

    '--ely-font-sans': fontSans,
    '--ely-font-mono': fontMono,

    '--ely-radius-sm': radius.sm,
    '--ely-radius-md': radius.md,
    '--ely-radius-lg': radius.lg,
    '--ely-radius-pill': '999px',

    '--ely-shadow-sm': `0 1px 3px rgba(${primaryRgb}, 0.08)`,
    '--ely-shadow-md': `0 4px 16px rgba(${primaryRgb}, 0.12)`,

    // Navigation par modules : toujours claire (maquette). La couleur de menu de la société
    // (`--brand-sidebar-*`) ne s'applique qu'à l'ancien menu latéral.
    '--ely-nav-bg': '#ffffff',
    '--ely-nav-text': inkText,
    '--ely-nav-text-muted': '#64748b',
    '--ely-nav-border': '#e2e8f0',
    '--ely-nav-active-bg': primary,
    '--ely-nav-active-text': onPrimary,
    '--ely-nav-hover-bg': primarySubtle,

    // ── Level 1: Brand Primitives & Legacy Aliases (--brand-*) ────────────
    '--brand-primary': primary,
    '--brand-primary-dark': primaryDark,
    '--brand-primary-darker': primaryDarker,
    '--brand-primary-mid': primaryMid,
    '--brand-primary-light': primaryLight,
    '--brand-primary-pale': primarySubtle,
    '--brand-primary-xpale': primarySurface,
    '--brand-primary-rgb': primaryRgb,
    '--brand-primary-contrast': onPrimary,

    '--brand-secondary': secondary,
    '--brand-secondary-dark': secondaryDark,
    '--brand-secondary-pale': secondaryPale,
    '--brand-secondary-rgb': secondaryRgb,

    '--brand-accent': accent,
    '--brand-accent-dark': accentDark,
    '--brand-accent-pale': accentPale,
    '--brand-accent-rgb': accentRgb,

    '--brand-sidebar-bg': sidebarBg,
    '--brand-sidebar-bg-hover': sidebarHoverBg,
    '--brand-sidebar-text': sidebarText,
    '--brand-sidebar-text-muted': sidebarMutedText,
    '--brand-sidebar-border': sidebarBorder,
    '--brand-sidebar-active-bg': sidebarActiveBg,
    '--brand-sidebar-active-text': sidebarActiveText,

    '--brand-bg': bg,

    // Synchronized legacy ELYKIA global design tokens (styles.scss)
    '--navy-900': primaryDarker,
    '--navy-800': primaryDark,
    '--navy-700': primary,
    '--navy-600': primaryMid,
    '--navy-500': secondary,
    '--navy-400': primaryLight,
    '--navy-100': primary100,
    '--navy-50': primarySubtle,
    '--navy-pale': primarySurface,

    '--teal-500': accent,
    '--teal-400': accentLight,
    '--teal-300': accentSoft,
    '--teal-100': accentPale,

    '--color-success': accent,
    '--color-info': secondary,
    '--color-success-bg': `rgba(${accentRgb}, 0.12)`,
    '--color-info-bg': `rgba(${secondaryRgb}, 0.12)`,

    '--surface-page': bg,
    '--shadow-glow': `0 0 8px rgba(${accentRgb}, 0.55)`,
    '--font-main': fontSans,

    // Article detail tokens
    '--ad-navy': primary,
    '--ad-navy-mid': primaryMid,
    '--ad-navy-light': primarySubtle,
    '--ad-navy-pale': primarySurface,
    '--ad-accent': secondary,
  };
}
