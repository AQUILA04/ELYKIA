import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { App } from '@capacitor/app';
import { Browser } from '@capacitor/browser';
import { Capacitor } from '@capacitor/core';
import { Preferences } from '@capacitor/preferences';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthResponse, MobileAuthDiscovery } from '../../models/auth.model';
import { DeviceIdentityService } from './device-identity.service';
import { FeatureFlagService, FeatureFlags } from './feature-flag.service';

const DISCOVERY_CACHE_KEY = 'elykia_mobile_auth_discovery';
const MOBILE_REDIRECT_URI = 'com.optimize.elykia://auth/callback';

const DEFAULT_DISCOVERY: MobileAuthDiscovery = {
  mode: 'JWT',
  provider: null,
  legacyPasswordLoginEnabled: true,
  oauth2Enabled: false,
  oauth2: null,
};

interface OAuth2TokenPayload {
  access_token: string;
  refresh_token?: string;
  id_token?: string;
  token_type?: string;
  expires_in?: number;
}

interface SessionProfilePayload {
  id: number | string;
  username: string;
  email: string;
  roles: string[];
  profil?: string;
  agencyId?: number;
  deviceRestrictionActive?: boolean;
  mustChangePassword?: boolean;
}

/**
 * Client OAuth 2.1 / OIDC PKCE (S256) natif Capacitor pour l'application mobile terrain.
 * Respecte RFC 8252 (Chrome Custom Tabs via @capacitor/browser + deep link com.optimize.elykia://auth/callback)
 * sans jamais altérer la persistance SQLite local-first ni le filtrage commercialUsername.
 */
@Injectable({
  providedIn: 'root',
})
export class MobileOAuth2PkceService {
  private cachedDiscovery: MobileAuthDiscovery = DEFAULT_DISCOVERY;

  constructor(
    private readonly http: HttpClient,
    private readonly deviceIdentityService: DeviceIdentityService,
    private readonly featureFlagService: FeatureFlagService,
  ) {}

  async loadDiscovery(): Promise<MobileAuthDiscovery> {
    try {
      const remote = await firstValueFrom(
        this.http.get<MobileAuthDiscovery>(`${environment.apiUrl}/api/auth/config`, {
          params: { channel: 'mobile' },
        }),
      );
      if (remote?.mode) {
        this.cachedDiscovery = remote;
        await Preferences.set({ key: DISCOVERY_CACHE_KEY, value: JSON.stringify(remote) });
        return remote;
      }
    } catch {
      const { value } = await Preferences.get({ key: DISCOVERY_CACHE_KEY });
      if (value) {
        try {
          this.cachedDiscovery = JSON.parse(value) as MobileAuthDiscovery;
          return this.cachedDiscovery;
        } catch {
          // ignore malformed cache
        }
      }
    }
    return this.cachedDiscovery;
  }

  getDiscoverySnapshot(): MobileAuthDiscovery {
    return this.cachedDiscovery;
  }

  async buildAuthorizationRequest(discovery: MobileAuthDiscovery): Promise<{
    authorizationUrl: string;
    codeVerifier: string;
    state: string;
    redirectUri: string;
  }> {
    const oauth2 = discovery.oauth2;
    if (!discovery.oauth2Enabled || !oauth2?.authorizationEndpoint) {
      throw new Error("L'authentification OAuth2 n'est pas activée sur ce serveur.");
    }

    const codeVerifier = this.generateRandomUrlSafe(64);
    const codeChallenge = await this.sha256Base64Url(codeVerifier);
    const state = this.generateRandomUrlSafe(32);
    const redirectUri = this.resolveRedirectUri();

    const params = new URLSearchParams({
      response_type: oauth2.responseType || 'code',
      client_id: oauth2.clientId,
      redirect_uri: redirectUri,
      scope: oauth2.scopes || 'openid profile email',
      state,
      code_challenge: codeChallenge,
      code_challenge_method: oauth2.codeChallengeMethod || 'S256',
    });

    const sep = oauth2.authorizationEndpoint.includes('?') ? '&' : '?';
    return {
      authorizationUrl: `${oauth2.authorizationEndpoint}${sep}${params.toString()}`,
      codeVerifier,
      state,
      redirectUri,
    };
  }

  async authenticate(): Promise<AuthResponse> {
    const discovery = await this.loadDiscovery();
    const { authorizationUrl, codeVerifier, state, redirectUri } = await this.buildAuthorizationRequest(discovery);

    if (!Capacitor.isNativePlatform()) {
      throw new Error("Le flux Custom Tabs mobile nécessite un appareil natif Android/iOS ou une redirection navigateur dédiée.");
    }

    const callbackUrl = await this.openBrowserAndAwaitCallback(authorizationUrl, redirectUri);
    const parsed = new URL(callbackUrl);
    const error = parsed.searchParams.get('error');
    if (error) {
      throw new Error(parsed.searchParams.get('error_description') || `Connexion OAuth2 refusée (${error})`);
    }
    const receivedState = parsed.searchParams.get('state');
    if (!receivedState || receivedState !== state) {
      throw new Error('Paramètre de sécurité state invalide.');
    }
    const code = parsed.searchParams.get('code');
    if (!code) {
      throw new Error("Code d'autorisation manquant dans le retour OAuth2.");
    }

    const tokens = await this.exchangeCode(discovery, code, codeVerifier, redirectUri);
    return this.hydrateMobileProfile(tokens);
  }

  async exchangeCode(
    discovery: MobileAuthDiscovery,
    code: string,
    codeVerifier: string,
    redirectUri: string,
  ): Promise<OAuth2TokenPayload> {
    const oauth2 = discovery.oauth2;
    if (!oauth2?.tokenEndpoint) {
      throw new Error("Point de terminaison token OAuth2 manquant.");
    }
    const body = new HttpParams()
      .set('grant_type', 'authorization_code')
      .set('client_id', oauth2.clientId)
      .set('code', code)
      .set('redirect_uri', redirectUri)
      .set('code_verifier', codeVerifier);

    return firstValueFrom(
      this.http.post<OAuth2TokenPayload>(oauth2.tokenEndpoint, body.toString(), {
        headers: new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' }),
      }),
    );
  }

  async refreshToken(refreshToken: string): Promise<OAuth2TokenPayload | null> {
    const discovery = this.cachedDiscovery.oauth2 ? this.cachedDiscovery : await this.loadDiscovery();
    const oauth2 = discovery.oauth2;
    if (!oauth2?.tokenEndpoint) {
      return null;
    }
    const body = new HttpParams()
      .set('grant_type', 'refresh_token')
      .set('client_id', oauth2.clientId)
      .set('refresh_token', refreshToken);

    return firstValueFrom(
      this.http.post<OAuth2TokenPayload>(oauth2.tokenEndpoint, body.toString(), {
        headers: new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' }),
      }),
    );
  }

  async hydrateMobileProfile(tokens: OAuth2TokenPayload): Promise<AuthResponse> {
    let headers = new HttpHeaders({
      Authorization: `Bearer ${tokens.access_token}`,
    });

    if (this.featureFlagService.isFeatureEnabled(FeatureFlags.MobileDeviceRestriction)) {
      const device = await this.deviceIdentityService.getDeviceIdentity();
      if (device.deviceId) headers = headers.set('X-Device-Id', device.deviceId);
      if (device.deviceLabel) headers = headers.set('X-Device-Label', device.deviceLabel);
      if (device.platform) headers = headers.set('X-Device-Platform', device.platform);
      if (device.model) headers = headers.set('X-Device-Model', device.model);
      if (device.appVersion) headers = headers.set('X-App-Version', device.appVersion);
    }

    const profile = await firstValueFrom(
      this.http.get<SessionProfilePayload>(`${environment.apiUrl}/api/auth/me`, { headers }),
    );

    return {
      id: String(profile.id),
      username: profile.username,
      email: profile.email,
      roles: profile.roles || [],
      profil: profile.profil,
      tokenType: tokens.token_type || 'Bearer',
      accessToken: tokens.access_token,
      refreshToken: tokens.refresh_token || '',
      idToken: tokens.id_token,
      authMode: 'OAUTH2',
      deviceRestrictionActive: profile.deviceRestrictionActive === true,
      mustChangePassword: profile.mustChangePassword === true,
      agencyId: profile.agencyId,
    };
  }

  resolveRedirectUri(): string {
    return Capacitor.isNativePlatform()
      ? MOBILE_REDIRECT_URI
      : `${window.location.origin}/auth/callback`;
  }

  private openBrowserAndAwaitCallback(authorizationUrl: string, redirectUri: string): Promise<string> {
    return new Promise<string>((resolve, reject) => {
      let settled = false;
      let urlListenerHandle: { remove: () => Promise<void> } | null = null;
      let browserFinishedHandle: { remove: () => Promise<void> } | null = null;

      const cleanup = () => {
        void urlListenerHandle?.remove();
        void browserFinishedHandle?.remove();
      };

      void App.addListener('appUrlOpen', (event) => {
        if (!settled && event.url && event.url.startsWith(redirectUri)) {
          settled = true;
          cleanup();
          void Browser.close().catch(() => undefined);
          resolve(event.url);
        }
      }).then((h) => (urlListenerHandle = h));

      void Browser.addListener('browserFinished', () => {
        if (!settled) {
          settled = true;
          cleanup();
          reject(new Error('Connexion OAuth2 annulée par l’utilisateur.'));
        }
      }).then((h) => (browserFinishedHandle = h));

      void Browser.open({ url: authorizationUrl, toolbarColor: '#0a2472' }).catch((err) => {
        if (!settled) {
          settled = true;
          cleanup();
          reject(err);
        }
      });
    });
  }

  private generateRandomUrlSafe(byteLength: number): string {
    const bytes = new Uint8Array(byteLength);
    crypto.getRandomValues(bytes);
    return this.toBase64Url(bytes);
  }

  private async sha256Base64Url(input: string): Promise<string> {
    const data = new TextEncoder().encode(input);
    const digest = await crypto.subtle.digest('SHA-256', data);
    return this.toBase64Url(new Uint8Array(digest));
  }

  private toBase64Url(bytes: Uint8Array): string {
    let binary = '';
    for (let i = 0; i < bytes.length; i++) {
      binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
  }
}
