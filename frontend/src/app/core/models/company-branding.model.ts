export type BrandFontSans = 'INTER' | 'PLUS_JAKARTA_SANS' | 'ROBOTO';
export type BrandFontMono = 'DM_MONO' | 'ROBOTO_MONO';
export type BrandRadiusPreset = 'SHARP' | 'DEFAULT' | 'ROUNDED';

export interface CompanyBranding {
  companyName: string;
  shortName: string | null;
  tagline: string | null;
  address: string | null;
  phone: string | null;
  email: string | null;
  website: string | null;
  taxId: string | null;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  sidebarBgColor: string;
  sidebarTextColor: string;
  backgroundColor: string;
  fontSans: BrandFontSans;
  fontMono: BrandFontMono;
  radiusPreset: BrandRadiusPreset;
  hasLogo: boolean;
  logoFilename: string | null;
  logoUrl: string | null;
  hasLogoMark: boolean;
  logoMarkFilename: string | null;
  logoMarkUrl: string | null;
  themeVersion: number;
  updatedAt: string | null;
  updatedBy: string | null;
}

export interface CompanyBrandingUpdatePayload {
  companyName: string;
  shortName: string | null;
  tagline: string | null;
  address: string | null;
  phone: string | null;
  email: string | null;
  website: string | null;
  taxId: string | null;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  sidebarBgColor: string;
  sidebarTextColor: string;
  backgroundColor: string;
  fontSans?: BrandFontSans;
  fontMono?: BrandFontMono;
  radiusPreset?: BrandRadiusPreset;
}

export type BrandPaletteColors = Pick<
  CompanyBranding,
  | 'primaryColor'
  | 'secondaryColor'
  | 'accentColor'
  | 'sidebarBgColor'
  | 'sidebarTextColor'
  | 'backgroundColor'
>;

export type BrandDesignTokensConfig = BrandPaletteColors &
  Pick<CompanyBranding, 'fontSans' | 'fontMono' | 'radiusPreset'>;

export interface BrandThemePreset {
  id: string;
  name: string;
  description: string;
  colors: BrandPaletteColors;
}

export interface BrandOption<T extends string> {
  value: T;
  label: string;
  description: string;
}

export const FONT_SANS_OPTIONS: readonly BrandOption<BrandFontSans>[] = [
  { value: 'INTER', label: 'Inter', description: 'Police interface moderne et lisible (défaut)' },
  { value: 'PLUS_JAKARTA_SANS', label: 'Plus Jakarta Sans', description: 'Géométrique et chaleureuse' },
  { value: 'ROBOTO', label: 'Roboto', description: 'Neutre et institutionnelle' },
];

export const FONT_MONO_OPTIONS: readonly BrandOption<BrandFontMono>[] = [
  { value: 'DM_MONO', label: 'DM Mono', description: 'Chiffres tabulaires équilibrés (défaut)' },
  { value: 'ROBOTO_MONO', label: 'Roboto Mono', description: 'Monospace dense et technique' },
];

export const RADIUS_PRESET_OPTIONS: readonly BrandOption<BrandRadiusPreset>[] = [
  { value: 'SHARP', label: 'Net (4 / 6 / 10 px)', description: 'Angles francs, style comptable' },
  { value: 'DEFAULT', label: 'Standard (8 / 12 / 16 px)', description: 'Équilibre Elykia par défaut' },
  { value: 'ROUNDED', label: 'Arrondi (12 / 16 / 22 px)', description: 'Cartes et boutons plus doux' },
];

export const DEFAULT_BRAND_COLORS: BrandPaletteColors = {
  primaryColor: '#0a2472',
  secondaryColor: '#1565c0',
  accentColor: '#00c2a8',
  sidebarBgColor: '#ffffff',
  sidebarTextColor: '#0d1b3e',
  backgroundColor: '#f2f5fc',
};

export const DEFAULT_COMPANY_BRANDING: CompanyBranding = {
  companyName: 'AMENOUVEVE-YAVEH',
  shortName: 'ELYKIA',
  tagline: 'Gestion Elykia',
  address: null,
  phone: null,
  email: null,
  website: null,
  taxId: null,
  ...DEFAULT_BRAND_COLORS,
  fontSans: 'INTER',
  fontMono: 'DM_MONO',
  radiusPreset: 'DEFAULT',
  hasLogo: false,
  logoFilename: null,
  logoUrl: null,
  hasLogoMark: false,
  logoMarkFilename: null,
  logoMarkUrl: null,
  themeVersion: 1,
  updatedAt: null,
  updatedBy: null,
};

export const BRAND_THEME_PRESETS: readonly BrandThemePreset[] = [
  {
    id: 'elykia-navy',
    name: 'Elykia Navy (Défaut)',
    description: 'Bleu marine de référence (#0a2472) et menu clair',
    colors: { ...DEFAULT_BRAND_COLORS },
  },
  {
    id: 'navy-dark-sidebar',
    name: 'Marine Prestige',
    description: 'Bleu marine profond avec barre de navigation sombre',
    colors: {
      primaryColor: '#0a2472',
      secondaryColor: '#1565c0',
      accentColor: '#00c2a8',
      sidebarBgColor: '#071540',
      sidebarTextColor: '#e2e8f0',
      backgroundColor: '#f2f5fc',
    },
  },
  {
    id: 'emerald-corporate',
    name: 'Émeraude Corporate',
    description: 'Vert forêt & turquoise, idéal finance/microfinance',
    colors: {
      primaryColor: '#065f46',
      secondaryColor: '#0d9488',
      accentColor: '#f59e0b',
      sidebarBgColor: '#042f2e',
      sidebarTextColor: '#e2f1ed',
      backgroundColor: '#f1f7f5',
    },
  },
  {
    id: 'bordeaux-prestige',
    name: 'Bordeaux Institutionnel',
    description: 'Bordeaux & or ambré, signature haut de gamme',
    colors: {
      primaryColor: '#7a1f2b',
      secondaryColor: '#b45309',
      accentColor: '#d97706',
      sidebarBgColor: '#ffffff',
      sidebarTextColor: '#291515',
      backgroundColor: '#f8f5f5',
    },
  },
  {
    id: 'indigo-slate',
    name: 'Indigo & Ardoise',
    description: 'Indigo moderne avec barre de navigation ardoise sombre',
    colors: {
      primaryColor: '#1e3a8a',
      secondaryColor: '#2563eb',
      accentColor: '#10b981',
      sidebarBgColor: '#0f172a',
      sidebarTextColor: '#e2e8f0',
      backgroundColor: '#f3f5fa',
    },
  },
];
