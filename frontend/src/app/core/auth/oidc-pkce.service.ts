import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { AuthConfigService } from './auth-config.service';
import { OAuth2TokenResponse } from './auth-config.model';

const PKCE_STATE_STORAGE_KEY = 'elykia.oauth2.pkce_state';

interface StoredPkceState {
  codeVerifier: string;
  state: string;
  nonce: string;
  redirectUri: string;
  returnUrl: string;
  createdAt: number;
}

/**
 * Client OAuth 2.1 / OIDC Authorization Code + PKCE (S256) natif Web Crypto (0 dépendance tierce).
 */
@Injectable({
  providedIn: 'root',
})
export class OidcPkceService {
  constructor(
    private readonly http: HttpClient,
    private readonly authConfig: AuthConfigService,
  ) {}

  async buildAuthorizationUrl(returnUrl: string = '/home'): Promise<string> {
    const discovery = this.authConfig.getSnapshot();
    const oauth2 = discovery.oauth2;
    if (!discovery.oauth2Enabled || !oauth2?.authorizationEndpoint) {
      throw new Error("La connexion OAuth2 n'est pas configurée sur ce serveur.");
    }

    const codeVerifier = this.generateRandomUrlSafeString(64);
    const codeChallenge = await this.sha256Base64Url(codeVerifier);
    const state = this.generateRandomUrlSafeString(32);
    const nonce = this.generateRandomUrlSafeString(32);
    const redirectUri = this.resolveRedirectUri();

    const stored: StoredPkceState = {
      codeVerifier,
      state,
      nonce,
      redirectUri,
      returnUrl: returnUrl || '/home',
      createdAt: Date.now(),
    };
    sessionStorage.setItem(PKCE_STATE_STORAGE_KEY, JSON.stringify(stored));

    const params = new URLSearchParams({
      response_type: oauth2.responseType || 'code',
      client_id: oauth2.clientId,
      redirect_uri: redirectUri,
      scope: oauth2.scopes || 'openid profile email',
      state,
      nonce,
      code_challenge: codeChallenge,
      code_challenge_method: oauth2.codeChallengeMethod || 'S256',
    });

    const separator = oauth2.authorizationEndpoint.includes('?') ? '&' : '?';
    return `${oauth2.authorizationEndpoint}${separator}${params.toString()}`;
  }

  async startLogin(returnUrl: string = '/home'): Promise<void> {
    const url = await this.buildAuthorizationUrl(returnUrl);
    window.location.assign(url);
  }

  async exchangeAuthorizationCode(
    code: string,
    receivedState: string,
  ): Promise<{ tokens: OAuth2TokenResponse; returnUrl: string }> {
    const raw = sessionStorage.getItem(PKCE_STATE_STORAGE_KEY);
    sessionStorage.removeItem(PKCE_STATE_STORAGE_KEY);

    if (!raw) {
      throw new Error('Session de connexion OAuth2 expirée. Veuillez recommencer.');
    }

    const stored = JSON.parse(raw) as StoredPkceState;
    if (!receivedState || stored.state !== receivedState) {
      throw new Error('Paramètre de sécurité state invalide (protection CSRF).');
    }

    const oauth2 = this.authConfig.getSnapshot().oauth2;
    if (!oauth2?.tokenEndpoint) {
      throw new Error("Point de terminaison token OAuth2 introuvable.");
    }

    const body = new HttpParams()
      .set('grant_type', 'authorization_code')
      .set('client_id', oauth2.clientId)
      .set('code', code)
      .set('redirect_uri', stored.redirectUri)
      .set('code_verifier', stored.codeVerifier);

    const tokens = await firstValueFrom(
      this.http.post<OAuth2TokenResponse>(oauth2.tokenEndpoint, body.toString(), {
        headers: new HttpHeaders({
          'Content-Type': 'application/x-www-form-urlencoded',
        }),
      }),
    );

    if (!tokens?.access_token) {
      throw new Error('Aucun access_token retourné par le serveur OAuth2.');
    }

    return { tokens, returnUrl: stored.returnUrl || '/home' };
  }

  async refreshWithOAuth2(refreshToken: string): Promise<OAuth2TokenResponse> {
    const oauth2 = this.authConfig.getSnapshot().oauth2;
    if (!oauth2?.tokenEndpoint) {
      throw new Error("Point de terminaison token OAuth2 introuvable.");
    }

    const body = new HttpParams()
      .set('grant_type', 'refresh_token')
      .set('client_id', oauth2.clientId)
      .set('refresh_token', refreshToken);

    return firstValueFrom(
      this.http.post<OAuth2TokenResponse>(oauth2.tokenEndpoint, body.toString(), {
        headers: new HttpHeaders({
          'Content-Type': 'application/x-www-form-urlencoded',
        }),
      }),
    );
  }

  resolveRedirectUri(): string {
    return `${window.location.origin}/auth/callback`;
  }

  resolvePostLogoutRedirectUri(): string {
    return `${window.location.origin}/login`;
  }

  generateRandomUrlSafeString(byteLength: number): string {
    const bytes = new Uint8Array(byteLength);
    crypto.getRandomValues(bytes);
    return this.toBase64Url(bytes);
  }

  async sha256Base64Url(input: string): Promise<string> {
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
