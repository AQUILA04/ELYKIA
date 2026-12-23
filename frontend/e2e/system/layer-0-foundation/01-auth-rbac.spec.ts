import { expect, test } from '@playwright/test';
import { loginAs, logout } from '../../fixtures/auth';
import { rawApi, signInAs, signInToken, unwrapList } from '../helpers/api-helper';
import { BasePage } from '../pages/base.page';

test.describe('Layer 0 — Auth & RBAC @layer-0', () => {
  test.use({ storageState: { cookies: [], origins: [] } });

  test.describe('Happy Flow (Nominal)', () => {
    test('exposes OAuth2 HYBRID + EMBEDDED discovery metadata and RSA JWKS by default', async () => {
      const cfgRes = await rawApi<{
        mode: string;
        provider: string;
        legacyPasswordLoginEnabled: boolean;
        oauth2Enabled: boolean;
        oauth2?: { issuer?: string; authorizationEndpoint?: string; tokenEndpoint?: string; pkceRequired?: boolean };
      }>('/api/auth/config?channel=web');
      expect(cfgRes.status).toBe(200);
      expect(cfgRes.data.mode).toBe('HYBRID');
      expect(cfgRes.data.provider).toBe('EMBEDDED');
      expect(cfgRes.data.oauth2Enabled).toBe(true);
      expect(cfgRes.data.legacyPasswordLoginEnabled).toBe(true);
      expect(cfgRes.data.oauth2?.pkceRequired).toBe(true);

      const oidcRes = await rawApi<{
        issuer: string;
        authorization_endpoint: string;
        token_endpoint: string;
        jwks_uri: string;
      }>('/.well-known/openid-configuration');
      expect(oidcRes.status).toBe(200);
      expect(oidcRes.data.issuer).toBeTruthy();
      expect(oidcRes.data.authorization_endpoint).toBeTruthy();
      expect(oidcRes.data.token_endpoint).toBeTruthy();
      expect(oidcRes.data.jwks_uri).toBeTruthy();

      const jwksRes = await rawApi<{ keys: Array<{ kty: string }> }>('/oauth2/jwks');
      expect(jwksRes.status).toBe(200);
      expect(jwksRes.data.keys.length).toBeGreaterThanOrEqual(1);
      expect(jwksRes.data.keys[0]?.kty).toBe('RSA');
    });

    test('admin and gestionnaire sign in through real UI, inspect /api/auth/me, navigate /modules, and logout', async ({
      page,
    }) => {
      const base = new BasePage(page);
      for (const userKey of ['admin', 'gestionnaire'] as const) {
        await loginAs(page, userKey);
        await base.expectAppShellVisible();

        await base.navigateTo('/modules');
        await base.expectAppShellVisible();

        const auth = await signInAs(userKey);
        const me = await rawApi<Record<string, unknown>>('/api/auth/me', { token: auth.token });
        expect(me.status).toBe(200);

        await logout(page);
        await expect(page).toHaveURL(/\/login/);
      }
    });
  });

  test.describe('Scénarios Alternatifs', () => {
    test('all operational profiles authenticate cleanly and reach the app shell', async ({ page }) => {
      for (const userKey of ['magasinier', 'commercial', 'secretaire', 'recoveryManager'] as const) {
        await loginAs(page, userKey);
        await expect(page.getByTestId('e2e-app-shell')).toBeVisible();
        await logout(page);
      }
    });
  });

  test.describe('Cas Limites & Permissions', () => {
    test('wrong password shows login error and stores no token', async ({ page }) => {
      await page.goto('/login');
      await page.getByTestId('e2e-login-username').fill('ges003');
      await page.getByTestId('e2e-login-password').fill('WrongPass!999');
      await page.getByTestId('e2e-login-submit').click();

      await expect(page.getByTestId('e2e-login-error')).toBeVisible({ timeout: 10_000 });
      await expect(page).toHaveURL(/\/login/);
      const token = await page.evaluate(() => localStorage.getItem('auth-token'));
      expect(token).toBeNull();
    });

    test('unauthenticated access to protected route redirects to /login', async ({ page }) => {
      await page.goto('/client/list');
      await expect(page).toHaveURL(/\/login/, { timeout: 15_000 });
    });

    test('commercial is blocked from admin branding screen and API denies write', async ({ page }) => {
      await loginAs(page, 'commercial');
      await page.goto('/administration/entreprise');
      await expect(page).toHaveURL(/\/home|\/login/, { timeout: 15_000 });

      const commercialAuth = await signInAs('commercial');
      const res = await rawApi('/api/v1/admin/company', {
        method: 'PUT',
        token: commercialAuth.token,
        body: {
          companyName: 'HACKED',
          primaryColor: '#0a2472',
          secondaryColor: '#0f766e',
          accentColor: '#d97706',
          sidebarBgColor: '#0a2472',
          sidebarTextColor: '#ffffff',
          backgroundColor: '#f8fafc',
        },
      });
      // AgencyScopeFilter rejects terrain user without agency with 401; @PreAuthorize rejects with 403.
      expect([401, 403]).toContain(res.status);
    });

    test('RG-05: deactivating a user blocks login and revokes refresh token', async ({ page }) => {
      const adminAuth = await signInAs('admin');
      const profilesRes = await rawApi('/api/v1/profils/all', { token: adminAuth.token });
      expect(profilesRes.ok).toBe(true);
      const profiles = unwrapList<{ id: number; name?: string; profilName?: string }>(profilesRes.data);
      const promoterProfile =
        profiles.find((p) => (p.name ?? p.profilName ?? '').toUpperCase() === 'PROMOTER') ?? profiles[0]!;

      const username = `sysrg${Date.now().toString().slice(-6)}`;
      const password = 'TempUser!2027';

      const signupRes = await rawApi('/api/auth/signup', {
        method: 'POST',
        token: adminAuth.token,
        body: {
          username,
          email: `${username}@elykia.test`,
          firstname: 'Temp',
          lastname: 'Agent',
          gender: 'MALE',
          password,
          phone: '90998877',
          profilId: promoterProfile.id,
        },
      });
      expect(signupRes.ok, `signup failed: ${signupRes.status} ${signupRes.text}`).toBe(true);

      // Resolve created user ID and activate (new UserAccount defaults to active=false)
      const usersRes = await rawApi('/api/v1/users/all', { token: adminAuth.token });
      const users = unwrapList<{ id: number; username: string }>(usersRes.data);
      const created = users.find((u) => u.username === username);
      expect(created, 'Created temp user must exist in /api/v1/users/all').toBeTruthy();

      const activateRes = await rawApi(`/api/v1/users/${created!.id}/activate`, {
        method: 'PATCH',
        token: adminAuth.token,
      });
      expect(activateRes.ok, `activate failed: ${activateRes.status} ${activateRes.text}`).toBe(true);

      // Verify user can sign in while active
      const tempAuth = await signInToken(username, password);
      expect(tempAuth.token).toBeTruthy();

      // Deactivate user (RG-05)
      const deactivateRes = await rawApi(`/api/v1/users/${created!.id}/deactivate`, {
        method: 'PATCH',
        token: adminAuth.token,
      });
      expect(deactivateRes.ok, `deactivate failed: ${deactivateRes.status} ${deactivateRes.text}`).toBe(true);

      // UI login must now fail
      await page.goto('/login');
      await page.getByTestId('e2e-login-username').fill(username);
      await page.getByTestId('e2e-login-password').fill(password);
      await page.getByTestId('e2e-login-submit').click();
      await expect(page.getByTestId('e2e-login-error')).toBeVisible({ timeout: 10_000 });
      await expect(page).toHaveURL(/\/login/);

      // Refresh token must be revoked (if issued)
      if (tempAuth.refreshToken) {
        const refreshRes = await rawApi('/api/auth/refreshtoken', {
          method: 'POST',
          body: { refreshToken: tempAuth.refreshToken },
        });
        expect([401, 403]).toContain(refreshRes.status);
      }
    });
  });
});
