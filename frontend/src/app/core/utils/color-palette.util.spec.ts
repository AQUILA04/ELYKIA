import { describe, expect, it } from 'vitest';
import {
  buildBrandCssVariables,
  darkenHex,
  getContrastRatio,
  getContrastTextColor,
  hexToRgbTuple,
  isValidHexColor,
  lightenHex,
  MIN_WCAG_AA_CONTRAST,
  normalizeHexColor,
} from './color-palette.util';
import { DEFAULT_BRAND_COLORS } from '@core/models/company-branding.model';

describe('color-palette.util', () => {
  it('validates and normalizes 6-digit hex colors', () => {
    expect(isValidHexColor('#0a2472')).toBe(true);
    expect(isValidHexColor('#AbCdEf')).toBe(true);
    expect(isValidHexColor('#fff')).toBe(false);
    expect(isValidHexColor('0a2472')).toBe(false);
    expect(isValidHexColor(null)).toBe(false);

    expect(normalizeHexColor(' #1B4D3E ', '#0a2472')).toBe('#1b4d3e');
    expect(normalizeHexColor('invalid', '#0a2472')).toBe('#0a2472');
  });

  it('converts hex to RGB tuple and computes darken/lighten ramps', () => {
    expect(hexToRgbTuple('#0a2472')).toBe('10, 36, 114');
    expect(darkenHex('#ffffff', 0.5)).toBe('#808080');
    expect(lightenHex('#000000', 0.5)).toBe('#808080');
  });

  it('computes WCAG contrast ratio and readable contrast text color', () => {
    expect(getContrastRatio('#0a2472', '#ffffff')).toBeGreaterThanOrEqual(MIN_WCAG_AA_CONTRAST);
    expect(getContrastRatio('#cccccc', '#ffffff')).toBeLessThan(MIN_WCAG_AA_CONTRAST);
    expect(getContrastTextColor('#0a2472')).toBe('#ffffff');
    expect(getContrastTextColor('#ffffff')).toBe('#0f172a');
    expect(getContrastTextColor('#f2f5fc')).toBe('#0f172a');
  });

  it('builds semantic --ely-* tokens and keeps legacy --brand-* aliases synchronized', () => {
    const vars = buildBrandCssVariables({
      ...DEFAULT_BRAND_COLORS,
      primaryColor: '#7a1f2b',
      secondaryColor: '#b45309',
      accentColor: '#d97706',
      sidebarBgColor: '#ffffff',
      sidebarTextColor: '#291515',
      backgroundColor: '#f8f5f5',
      fontSans: 'PLUS_JAKARTA_SANS',
      fontMono: 'ROBOTO_MONO',
      radiusPreset: 'ROUNDED',
    });

    // Level 2 semantic tokens (--ely-*)
    expect(vars['--ely-color-primary']).toBe('#7a1f2b');
    expect(vars['--ely-color-primary-rgb']).toBe('122, 31, 43');
    expect(vars['--ely-color-on-primary']).toBe('#ffffff');
    expect(vars['--ely-color-accent']).toBe('#b45309');
    expect(vars['--ely-surface-page']).toBe('#f8f5f5');
    expect(vars['--ely-surface-card']).toBe('#ffffff');
    expect(vars['--ely-status-late']).toBe('#b54800');
    expect(vars['--ely-status-ok']).toBe('#2e7d32');
    expect(vars['--ely-status-info']).toBe('#7a1f2b');
    expect(vars['--ely-font-sans']).toContain('Plus Jakarta Sans');
    expect(vars['--ely-font-mono']).toContain('Roboto Mono');
    expect(vars['--ely-radius-sm']).toBe('12px');
    expect(vars['--ely-radius-md']).toBe('16px');
    expect(vars['--ely-radius-lg']).toBe('22px');
    expect(vars['--ely-nav-active-bg']).toBe('#7a1f2b');
    expect(vars['--ely-nav-active-text']).toBe('#ffffff');

    // No navy left when using a custom brand primary (#7a1f2b)
    expect(vars['--ely-color-primary']).not.toBe('#0a2472');
    expect(vars['--ely-shadow-sm']).toContain('122, 31, 43');

    // Legacy aliases preserved
    expect(vars['--brand-primary']).toBe('#7a1f2b');
    expect(vars['--navy-700']).toBe('#7a1f2b');
    expect(vars['--teal-500']).toBe('#d97706');
  });

  it('falls back to ELYKIA defaults when partial/empty config is provided', () => {
    const vars = buildBrandCssVariables({});
    expect(vars['--ely-color-primary']).toBe('#0a2472');
    expect(vars['--ely-font-sans']).toContain('Inter');
    expect(vars['--ely-font-mono']).toContain('DM Mono');
    expect(vars['--ely-radius-md']).toBe('12px');
  });

  it('keeps the module navigation light whatever the company sidebar colour', () => {
    const vars = buildBrandCssVariables({ primaryColor: '#0a2472', sidebarBgColor: '#003da5', sidebarTextColor: '#ffffff' });

    expect(vars['--ely-nav-bg']).toBe('#ffffff');
    expect(vars['--ely-nav-active-bg']).toBe('#0a2472');
    // The legacy sidebar keeps the configured colour.
    expect(vars['--brand-sidebar-bg']).toBe('#003da5');
  });
});
