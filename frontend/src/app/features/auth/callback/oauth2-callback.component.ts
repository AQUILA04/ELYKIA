import { accountAgencyId } from '../../../shared/models/account-agency';
import { Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '@env/environment';
import { AuthConfigService } from '@core/auth/auth-config.service';
import { OidcPkceService } from '@core/auth/oidc-pkce.service';
import { SessionProfileResponse } from '@core/auth/auth-config.model';
import { AuthService } from '@features/auth/service/auth.service';
import { TokenStorageService } from '@shared/service/token-storage.service';

@Component({
  selector: 'app-oauth2-callback',
  standalone: true,
  template: `
    <div class="oauth-callback-page">
      <div class="oauth-callback-card">
        @if (!errorMessage) {
          <div class="oauth-spinner" aria-hidden="true"></div>
          <h2>Connexion sécurisée en cours…</h2>
          <p>Validation de votre identité et chargement de vos droits ELYKIA.</p>
        } @else {
          <h2>Échec de l'authentification</h2>
          <p class="oauth-error">{{ errorMessage }}</p>
          <button type="button" class="oauth-retry-btn" (click)="backToLogin()">
            Retour à la connexion
          </button>
        }
      </div>
    </div>
  `,
  styles: [`
    .oauth-callback-page {
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      background: var(--ely-bg, var(--ely-surface-subtle));
      color: var(--ely-text, var(--ely-ink));
      padding: 24px;
    }
    .oauth-callback-card {
      max-width: 420px;
      width: 100%;
      background: var(--ely-surface);
      border: 1px solid var(--ely-border);
      border-radius: var(--ely-radius-lg, 12px);
      padding: 32px 24px;
      text-align: center;
      box-shadow: var(--ely-shadow-md);
    }
    .oauth-spinner {
      width: 36px;
      height: 36px;
      margin: 0 auto 16px;
      border-radius: 50%;
      border: 3px solid var(--ely-border);
      border-top-color: var(--ely-primary);
      animation: elySpin 0.8s linear infinite;
    }
    @keyframes elySpin {
      to { transform: rotate(360deg); }
    }
    .oauth-error {
      color: var(--ely-danger);
      margin: 12px 0 20px;
    }
    .oauth-retry-btn {
      padding: 10px 20px;
      border: none;
      border-radius: var(--ely-radius-md, 8px);
      background: var(--ely-primary);
      color: var(--ely-on-primary, var(--ely-surface));
      font-weight: 600;
      cursor: pointer;
    }
  `],
})
export class OAuth2CallbackComponent implements OnInit {
  errorMessage: string | null = null;

  constructor(
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly http: HttpClient,
    private readonly authConfig: AuthConfigService,
    private readonly oidcPkce: OidcPkceService,
    private readonly tokenStorage: TokenStorageService,
    private readonly authService: AuthService,
  ) {}

  async ngOnInit(): Promise<void> {
    await this.authConfig.init();

    const params = this.route.snapshot.queryParamMap;
    const error = params.get('error');
    if (error) {
      this.errorMessage = params.get('error_description') || `Erreur OAuth2 (${error})`;
      return;
    }

    const code = params.get('code');
    const state = params.get('state') || '';
    if (!code) {
      this.errorMessage = "Code d'autorisation manquant dans le retour OAuth2.";
      return;
    }

    try {
      const { tokens, returnUrl } = await this.oidcPkce.exchangeAuthorizationCode(code, state);

      const profile = await firstValueFrom(
        this.http.get<SessionProfileResponse>(`${environment.apiUrl}/api/auth/me`, {
          headers: new HttpHeaders({
            Authorization: `Bearer ${tokens.access_token}`,
          }),
        }),
      );

      const userSession = {
        accessToken: tokens.access_token,
        refreshToken: tokens.refresh_token ?? null,
        idToken: tokens.id_token ?? null,
        authMode: 'OAUTH2',
        id: profile.id,
        username: profile.username,
        email: profile.email,
        roles: profile.roles || [],
        profil: profile.profil,
        agencyId: profile.agencyId ?? null,
        deviceRestrictionActive: profile.deviceRestrictionActive,
        mustChangePassword: profile.mustChangePassword,
      };

      this.tokenStorage.saveToken(tokens.access_token);
      if (tokens.refresh_token) {
        this.tokenStorage.saveRefreshToken(tokens.refresh_token);
      }
      if (tokens.id_token) {
        this.tokenStorage.saveIdToken(tokens.id_token);
      }
      this.tokenStorage.saveAuthMode('OAUTH2');
      this.tokenStorage.saveUser(userSession);
      this.tokenStorage.saveAgencyId(accountAgencyId(profile));

      this.authService.hydrateSession(userSession);

      if (profile.mustChangePassword) {
        await this.router.navigate(['/user/change-password'], { queryParams: { forced: 'true' } });
      } else {
        await this.router.navigateByUrl(returnUrl || '/home');
      }
    } catch (err: any) {
      this.errorMessage = err?.error?.message || err?.message || 'Impossible de finaliser la connexion SSO.';
    }
  }

  backToLogin(): void {
    void this.router.navigate(['/login']);
  }
}
