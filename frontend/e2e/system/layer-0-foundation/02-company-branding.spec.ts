import path from 'node:path';
import { expect, test } from '@playwright/test';
import { rawApi, signInAs, TINY_PNG_BASE64, unwrapData } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

const adminState = path.resolve(__dirname, '../../.auth/admin.json');

interface BrandingSnapshot {
  companyName: string;
  shortName?: string | null;
  tagline?: string | null;
  address?: string | null;
  phone?: string | null;
  email?: string | null;
  website?: string | null;
  taxId?: string | null;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  sidebarBgColor: string;
  sidebarTextColor: string;
  backgroundColor: string;
  fontSans?: string | null;
  fontMono?: string | null;
  radiusPreset?: string | null;
  themeVersion?: number;
}

test.describe('Layer 0 — Company Branding & Charte @layer-0', () => {
  test.use({ storageState: adminState });

  let initialBranding: BrandingSnapshot;

  test.beforeAll(async () => {
    const res = await rawApi('/api/public/company/branding');
    expect(res.ok).toBe(true);
    initialBranding = unwrapData<BrandingSnapshot>(res.data);
  });

  test.afterAll(async () => {
    const adminAuth = await signInAs('admin');
    await rawApi('/api/v1/admin/company', {
      method: 'PUT',
      token: adminAuth.token,
      body: {
        companyName: initialBranding.companyName,
        shortName: initialBranding.shortName ?? null,
        tagline: initialBranding.tagline ?? null,
        address: initialBranding.address ?? null,
        phone: initialBranding.phone ?? null,
        email: initialBranding.email ?? null,
        website: initialBranding.website ?? null,
        taxId: initialBranding.taxId ?? null,
        primaryColor: initialBranding.primaryColor,
        secondaryColor: initialBranding.secondaryColor,
        accentColor: initialBranding.accentColor,
        sidebarBgColor: initialBranding.sidebarBgColor,
        sidebarTextColor: initialBranding.sidebarTextColor,
        backgroundColor: initialBranding.backgroundColor,
        fontSans: initialBranding.fontSans ?? undefined,
        fontMono: initialBranding.fontMono ?? undefined,
        radiusPreset: initialBranding.radiusPreset ?? undefined,
      },
    });
    await rawApi('/api/v1/admin/company/logo', { method: 'DELETE', token: adminAuth.token });
  });

  test.describe('Happy Flow (Nominal)', () => {
    test('updates company branding via UI, increments themeVersion, supports ETag 304, and persists on reload', async ({
      page,
    }) => {
      const beforeRes = await rawApi('/api/public/company/branding');
      const before = unwrapData<BrandingSnapshot>(beforeRes.data);

      const base = new BasePage(page);
      await base.navigateTo('/administration/entreprise');
      await expect(page.getByTestId('company-name-input')).toBeVisible({ timeout: 20_000 });

      const updatedName = 'AMENOUVEVE-YAVEH E2E';
      await page.getByTestId('company-name-input').fill(updatedName);
      await page.getByTestId('company-save-btn').click();
      await base.expectSuccessToast();

      const afterRes = await rawApi('/api/public/company/branding');
      expect(afterRes.ok).toBe(true);
      const after = unwrapData<BrandingSnapshot>(afterRes.data);
      expect(after.companyName).toBe(updatedName);
      expect(after.themeVersion ?? 0).toBeGreaterThan(before.themeVersion ?? 0);

      const etag = afterRes.headers.get('etag');
      if (etag) {
        const cachedRes = await rawApi('/api/public/company/branding', {
          headers: { 'If-None-Match': etag },
        });
        expect(cachedRes.status).toBe(304);
      }

      await page.reload();
      await expect(page.getByTestId('company-name-input')).toHaveValue(updatedName, { timeout: 15_000 });
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('uploads valid PNG logo and resets theme to defaults', async () => {
      const adminAuth = await signInAs('admin');
      const pngBytes = Buffer.from(TINY_PNG_BASE64, 'base64');
      const form = new FormData();
      form.append('file', new Blob([pngBytes], { type: 'image/png' }), 'logo.png');

      const uploadRes = await rawApi('/api/v1/admin/company/logo', {
        method: 'POST',
        token: adminAuth.token,
        body: form,
      });
      expect(uploadRes.ok, `logo upload failed: ${uploadRes.status} ${uploadRes.text}`).toBe(true);

      const logoRes = await rawApi('/api/public/company/logo');
      expect(logoRes.status).toBe(200);
      expect(logoRes.headers.get('content-type') ?? '').toContain('image/png');

      const resetRes = await rawApi('/api/v1/admin/company/reset-theme', {
        method: 'POST',
        token: adminAuth.token,
      });
      expect(resetRes.ok).toBe(true);
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('rejects low-contrast colors (WCAG < 4.5:1) and malicious SVG without altering persisted branding', async () => {
      const adminAuth = await signInAs('admin');
      const beforeRes = await rawApi('/api/public/company/branding');
      const before = unwrapData<BrandingSnapshot>(beforeRes.data);

      const badContrastRes = await rawApi('/api/v1/admin/company', {
        method: 'PUT',
        token: adminAuth.token,
        body: {
          companyName: before.companyName,
          primaryColor: '#ffffff',
          secondaryColor: '#f5f5f5',
          accentColor: '#fafafa',
          sidebarBgColor: '#ffffff',
          sidebarTextColor: '#fefefe',
          backgroundColor: '#ffffff',
        },
      });
      expect(badContrastRes.status).toBeGreaterThanOrEqual(400);

      const evilSvg = '<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script></svg>';
      const form = new FormData();
      form.append('file', new Blob([evilSvg], { type: 'image/svg+xml' }), 'evil.svg');
      const badLogoRes = await rawApi('/api/v1/admin/company/logo', {
        method: 'POST',
        token: adminAuth.token,
        body: form,
      });
      expect(badLogoRes.status).toBeGreaterThanOrEqual(400);

      const afterRes = await rawApi('/api/public/company/branding');
      const after = unwrapData<BrandingSnapshot>(afterRes.data);
      expect(after.themeVersion).toBe(before.themeVersion);
      expect(after.primaryColor).toBe(before.primaryColor);
      expect(after.sidebarTextColor).toBe(before.sidebarTextColor);
    });

    test('gestionnaire cannot update admin company branding (403)', async () => {
      const gesAuth = await signInAs('gestionnaire');
      const res = await rawApi('/api/v1/admin/company', {
        method: 'PUT',
        token: gesAuth.token,
        body: {
          companyName: 'FORBIDDEN',
          primaryColor: '#0a2472',
          secondaryColor: '#0f766e',
          accentColor: '#d97706',
          sidebarBgColor: '#0a2472',
          sidebarTextColor: '#ffffff',
          backgroundColor: '#f8fafc',
        },
      });
      expect(res.status).toBe(403);
    });
  });
});
