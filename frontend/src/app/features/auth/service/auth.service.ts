import { Injectable, Optional } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject, firstValueFrom, throwError } from 'rxjs';
import { catchError, tap } from 'rxjs/operators';
import { environment } from '@env/environment';
import { NgxPermissionsService } from 'ngx-permissions';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AlertService } from '@shared/service/alert.service';
import { SessionExpiryState } from '@shared/service/session-expiry.state';
import { OidcPkceService } from '@core/auth/oidc-pkce.service';
import { LogoutApiResponse } from '@core/auth/auth-config.model';
import { Router } from '@angular/router';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private apiUrlLogin = `${environment.apiUrl}/api/auth/signin`;
  private apiUrlRefresh = `${environment.apiUrl}/api/auth/refreshtoken`;
  private apiUrlLogout = `${environment.apiUrl}/api/auth/logout`;
  private currentUserSubject: BehaviorSubject<any> = new BehaviorSubject<any>(null);
  public currentUser: Observable<any> = this.currentUserSubject.asObservable();
  private refreshInFlight: Promise<boolean> | null = null;

  constructor(
    private tokenStorageService: TokenStorageService,
    private http: HttpClient,
    private permissionsService: NgxPermissionsService,
    private alertService: AlertService,
    private sessionExpiry: SessionExpiryState,
    private router: Router,
    @Optional() private oidcPkceService?: OidcPkceService
  ) {
    this.initializeSessionManagement();
  }

  /**
   * Initialise la vérification de session via localStorage
   */
  private initializeSessionManagement(): void {
    const user = this.tokenStorageService.getUser();
    if (user && Object.keys(user).length > 0) {
      this.currentUserSubject.next(user);
    }

    window.addEventListener('storage', (event) => {
      if (event.key === environment.config.authtoken || event.key === environment.config.authuser) {
        this.syncSessionState();
      }
    });
  }

  private syncSessionState(): void {
    const token = this.tokenStorageService.getToken();
    const user = this.tokenStorageService.getUser();

    if (!token || !user || Object.keys(user).length === 0) {
      this.currentUserSubject.next(null);
      this.permissionsService.flushPermissions();
      if (this.router.url !== '/login') {
        this.router.navigate(['/login']);
      }
    } else {
      const currentUser = this.currentUserSubject.value;
      if (!currentUser || currentUser.username !== user.username) {
        this.currentUserSubject.next(user);
        this.setPermissions(user.roles || []);

        if (this.router.url === '/login') {
          if (user.mustChangePassword) {
            this.router.navigate(['/user/change-password'], { queryParams: { forced: 'true' } });
          } else {
            const returnUrl = this.router.routerState.snapshot.root.queryParams['returnUrl'] || '/home';
            this.router.navigateByUrl(returnUrl);
          }
        }
      }
    }
  }

  setPermissions(roles: string[] | null | undefined): void {
    this.permissionsService.loadPermissions(Array.isArray(roles) ? roles : []);
  }

  /** Hydrate session after mobile SSO or OAuth2 callback (token already saved). */
  hydrateSession(user: any): void {
    this.sessionExpiry.end();
    this.currentUserSubject.next(user);
    this.setPermissions(user?.roles);
  }

  loadPermissionsFromCurrentUser(): void {
    const user = this.getCurrentUser();
    this.setPermissions(user?.roles);
  }

  hasPermission(permission: string): Promise<boolean> {
    return this.permissionsService.hasPermission(permission);
  }

  hasRole(role: string): boolean {
    const user = this.getCurrentUser();
    return user && user.roles && user.roles.includes(role);
  }

  login(username: string, password: string): Observable<any> {
    this.sessionExpiry.end();
    return this.http.post<any>(this.apiUrlLogin, { username, password }).pipe(
      tap(response => {
        if (response?.refreshToken) {
          this.tokenStorageService.saveRefreshToken(response.refreshToken);
        }
        this.tokenStorageService.saveAuthMode('JWT');
        this.currentUserSubject.next(response);
      }),
      catchError(error => {
        console.error('Erreur de connexion', error);
        return throwError(() => error);
      })
    );
  }

  async loginWithOAuth2(returnUrl: string = '/home'): Promise<void> {
    if (!this.oidcPkceService) {
      throw new Error('OidcPkceService non disponible');
    }
    this.sessionExpiry.end();
    await this.oidcPkceService.startLogin(returnUrl);
  }

  /**
   * Renouvelle silencieusement l'access token (JWT legacy ou OAuth2 PKCE) avec verrou anti-concurrence.
   */
  refreshAccessToken(): Promise<boolean> {
    const refreshToken = this.tokenStorageService.getRefreshToken?.();
    if (!refreshToken) {
      return Promise.resolve(false);
    }
    this.refreshInFlight ??= this.doRefreshAccessToken(refreshToken).finally(() => {
      this.refreshInFlight = null;
    });
    return this.refreshInFlight;
  }

  private async doRefreshAccessToken(refreshToken: string): Promise<boolean> {
    const authMode = this.tokenStorageService.getAuthMode?.() ?? 'JWT';
    try {
      if (authMode === 'OAUTH2' && this.oidcPkceService) {
        const tokens = await this.oidcPkceService.refreshWithOAuth2(refreshToken);
        if (!tokens?.access_token) {
          return false;
        }
        this.tokenStorageService.saveToken(tokens.access_token);
        if (tokens.refresh_token) {
          this.tokenStorageService.saveRefreshToken(tokens.refresh_token);
        }
        if (tokens.id_token) {
          this.tokenStorageService.saveIdToken(tokens.id_token);
        }
        return true;
      }

      const response = await firstValueFrom(
        this.http.post<{ accessToken?: string; refreshToken?: string }>(
          this.apiUrlRefresh,
          { refreshToken }
        )
      );
      if (!response?.accessToken) {
        return false;
      }
      this.tokenStorageService.saveToken(response.accessToken);
      if (response.refreshToken) {
        this.tokenStorageService.saveRefreshToken(response.refreshToken);
      }
      return true;
    } catch {
      return false;
    }
  }

  logout(): void {
    const authMode = this.tokenStorageService.getAuthMode?.() ?? 'JWT';
    const refreshToken = this.tokenStorageService.getRefreshToken?.() ?? null;
    const idToken = this.tokenStorageService.getIdToken?.() ?? null;
    const hasToken = !!this.tokenStorageService.getToken();

    if (hasToken && (refreshToken || authMode === 'OAUTH2')) {
      const postLogoutRedirectUri = this.oidcPkceService?.resolvePostLogoutRedirectUri();
      this.http.post<LogoutApiResponse>(this.apiUrlLogout, {
        refreshToken,
        idTokenHint: idToken,
        postLogoutRedirectUri,
      }).subscribe({
        next: (res) => {
          this.clearLocalSession();
          if (authMode === 'OAUTH2' && res?.endSessionUrl) {
            window.location.assign(res.endSessionUrl);
          } else {
            this.router.navigate(['/login']);
          }
        },
        error: () => {
          this.clearLocalSession();
          this.router.navigate(['/login']);
        }
      });
      return;
    }

    this.clearLocalSession();
    this.router.navigate(['/login']);
  }

  private clearLocalSession(): void {
    this.tokenStorageService.signOut();
    localStorage.setItem('logout-event', Date.now().toString());
    this.currentUserSubject.next(null);
    this.permissionsService.flushPermissions();
  }

  isLoggedIn(): boolean {
    const token = this.tokenStorageService.getToken();
    if (token && this.isTokenExpired(token)) {
      if (this.tokenStorageService.getRefreshToken?.()) {
        return true;
      }
      this.tokenStorageService.signOut();
      this.currentUserSubject.next(null);
      this.permissionsService.flushPermissions();
      return false;
    }
    return !!token;
  }

  private isTokenExpired(token: string): boolean {
    try {
      const base64Url = token.split('.')[1];
      const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
      const jsonPayload = decodeURIComponent(atob(base64).split('').map(function(c) {
          return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
      }).join(''));

      const payload = JSON.parse(jsonPayload);

      if (!payload.exp) {
        return false;
      }

      return Math.floor((new Date).getTime() / 1000) >= payload.exp;
    } catch (e) {
      return true;
    }
  }

  getCurrentUser(): any {
    return this.currentUserSubject.value || this.tokenStorageService.getUser();
  }

  getUsername(): string | null {
    const user = this.getCurrentUser();
    return user ? user.username : null;
  }

  mustChangePassword(): boolean {
    const user = this.getCurrentUser();
    return user?.mustChangePassword === true;
  }

  clearMustChangePasswordFlag(): void {
    const user = this.getCurrentUser();
    if (!user) {
      return;
    }
    const updated = { ...user, mustChangePassword: false };
    this.tokenStorageService.saveUser(updated);
    this.currentUserSubject.next(updated);
  }
}
