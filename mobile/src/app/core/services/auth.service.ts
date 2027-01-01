import { Injectable, Optional } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';

import { Preferences } from '@capacitor/preferences';
import { Observable, Subject, from, throwError, firstValueFrom } from 'rxjs';
import { switchMap, tap, catchError } from 'rxjs/operators';
import { AuthResponse, User, LoginRequest } from '../../models/auth.model';
import { environment } from '../../../environments/environment';
import { DatabaseService } from './database.service';
import { LoggerService } from './logger.service';
import { HealthCheckService } from './health-check.service';
import { Store } from '@ngrx/store';
import { AppState } from '../../store/app.state';
import * as AuthActions from '../../store/auth/auth.actions';
import { Storage } from '@ionic/storage-angular';
import { MemoryManagementService } from './memory-management.service';
import { InitializationValidationService } from './initialization-validation.service';
import { DailyConsentStateService } from '../daily-consent/daily-consent-state.service';
import { DeviceIdentityService } from './device-identity.service';
import { FeatureFlagService, FeatureFlags } from './feature-flag.service';
import { DEVICE_NOT_AUTHORIZED_CODE } from '../interceptors/device-auth.interceptor';
import { MobileOAuth2PkceService } from './mobile-oauth2-pkce.service';
import { MobileActivityJournalService } from '../telemetry/mobile-activity-journal.service';

/** La déconnexion n'attend jamais plus longtemps l'envoi du journal d'activité. */
const LOGOUT_FLUSH_MAX_WAIT_MS = 3_000;

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private _userValue: User | null = null;

  /** Tient aussi le journal à jour : chaque ligne de log porte l'utilisateur courant. */
  private get _user(): User | null {
    return this._userValue;
  }
  private set _user(user: User | null) {
    this._userValue = user;
    LoggerService.setCurrentUsername(user?.username ?? null);
  }
  private _isAuthenticated = false;
  private sessionExpiryHandled = false;
  private sessionExpiredNotice = false;
  private keptDataNoticeSent = false;
  private readonly keptDataExpiry = new Subject<void>();
  private refreshInFlight: Promise<boolean> | null = null;
  /** Émis une fois quand un 401 survient alors que des saisies attendent d'être envoyées. */
  readonly sessionExpiredKeptData$ = this.keptDataExpiry.asObservable();

  constructor(
    private http: HttpClient,
    private dbService: DatabaseService,
    private log: LoggerService,
    private healthCheckService: HealthCheckService,
    private store: Store<AppState>,
    private storage: Storage,
    private memoryManagementService: MemoryManagementService,
    private initValidationService: InitializationValidationService,
    private dailyConsentState: DailyConsentStateService,
    private deviceIdentityService: DeviceIdentityService,
    private featureFlagService: FeatureFlagService,
    @Optional() private mobileOAuth2Pkce?: MobileOAuth2PkceService,
    @Optional() private activityJournal?: MobileActivityJournalService
  ) {
    this.loadUserFromPreferences();
  }

  private async loadUserFromPreferences() {
    const { value } = await Preferences.get({ key: 'currentUser' });
    if (value) {
      const user = JSON.parse(value);
      this._user = user;
      this.openSession();
      this.store.dispatch(AuthActions.loginSuccess({ user }));
      await this.dailyConsentState.restoreFromPreferences(user.username);
    }
  }

  get isAuthenticated(): boolean {
    return this._isAuthenticated;
  }

  get currentUser(): User | null {
    return this._user;
  }

  mustChangePassword(): boolean {
    return this._user?.mustChangePassword === true;
  }

  /**
   * Ferme la session locale quand une API métier répond 401.
   * @returns true si une session était ouverte (la déconnexion est engagée ou déjà en cours).
   */
  handleUnauthorized(): boolean {
    if (!this._isAuthenticated) {
      return false;
    }
    if (!this.sessionExpiryHandled) {
      this.sessionExpiryHandled = true;
      this.sessionExpiredNotice = true;
      this.activityJournal?.track('SESSION_EXPIRED', 'AUTH', {
        message: 'Session refusée (401) : déconnexion automatique',
        httpStatus: 401,
      });
      void this.log.log('Session refusée (401) : déconnexion automatique.');
      this.store.dispatch(AuthActions.logout());
    }
    return true;
  }

  /**
   * 401 alors que des saisies non synchronisées existent : la session locale reste ouverte
   * (pas de déconnexion automatique), l'appelant continue en hors ligne et l'UI invite
   * l'utilisateur à se reconnecter. L'événement n'est émis qu'une fois par session.
   */
  notifySessionExpiredKeepingData(): void {
    if (!this._isAuthenticated || this.keptDataNoticeSent) {
      return;
    }
    this.keptDataNoticeSent = true;
    void this.log.log('Session refusée (401) : saisies non synchronisées conservées, déconnexion automatique évitée.');
    this.keptDataExpiry.next();
  }

  /**
   * Renouvelle silencieusement l'access token avec le refresh token (appel unique même si
   * plusieurs requêtes reçoivent un 401 en même temps).
   * @returns true si un nouveau jeton est actif ; false si la session ne peut pas être renouvelée.
   */
  refreshAccessToken(): Promise<boolean> {
    if (!this._isAuthenticated || !this._user?.refreshToken) {
      return Promise.resolve(false);
    }
    this.refreshInFlight ??= this.doRefreshAccessToken().finally(() => {
      this.refreshInFlight = null;
    });
    return this.refreshInFlight;
  }

  private async doRefreshAccessToken(): Promise<boolean> {
    const user = this._user;
    if (!user?.refreshToken) {
      return false;
    }
    try {
      if (user.authMode === 'OAUTH2' && this.mobileOAuth2Pkce) {
        const tokens = await this.mobileOAuth2Pkce.refreshToken(user.refreshToken);
        if (!tokens?.access_token || this._user?.username !== user.username) {
          return false;
        }
        const renewed: User = {
          ...user,
          accessToken: tokens.access_token,
          refreshToken: tokens.refresh_token || user.refreshToken,
          idToken: tokens.id_token || user.idToken,
          authMode: 'OAUTH2',
        };
        this._user = renewed;
        await this.saveUserLocally(renewed);
        this.keptDataNoticeSent = false;
        void this.log.log('Session OAuth2 renouvelée silencieusement (refresh token).');
        return true;
      }

      const request = await this.buildRefreshRequest(user.refreshToken);
      const response = await firstValueFrom(
        this.http.post<{ accessToken?: string; refreshToken?: string }>(
          `${environment.apiUrl}/api/auth/refreshtoken`, request)
      );
      if (!response?.accessToken || this._user?.username !== user.username) {
        return false;
      }
      const renewed: User = {
        ...user,
        accessToken: response.accessToken,
        refreshToken: response.refreshToken || user.refreshToken,
      };
      this._user = renewed;
      await this.saveUserLocally(renewed);
      this.keptDataNoticeSent = false;
      void this.log.log('Session renouvelée silencieusement (refresh token).');
      return true;
    } catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 'inconnu';
      void this.log.log(`Renouvellement de session impossible (statut ${status}).`);
      return false;
    }
  }

  private async buildRefreshRequest(refreshToken: string): Promise<Record<string, string | undefined>> {
    if (!this.featureFlagService.isFeatureEnabled(FeatureFlags.MobileDeviceRestriction)) {
      return { refreshToken };
    }
    const device = await this.deviceIdentityService.getDeviceIdentity();
    return {
      refreshToken,
      deviceId: device.deviceId,
      deviceLabel: device.deviceLabel,
      platform: device.platform,
      model: device.model,
      appVersion: device.appVersion,
    };
  }

  /** À lire une fois sur l'écran de connexion, après une déconnexion automatique. */
  consumeSessionExpiredNotice(): boolean {
    const pending = this.sessionExpiredNotice;
    this.sessionExpiredNotice = false;
    return pending;
  }

  private openSession(): void {
    this._isAuthenticated = true;
    this.sessionExpiryHandled = false;
    this.keptDataNoticeSent = false;
  }

  async changePassword(newPassword: string, forced = false, oldPassword?: string): Promise<void> {
    const user = this._user;
    if (!user?.id || !user.username) {
      throw new Error('Utilisateur non connecté.');
    }

    await firstValueFrom(this.http.patch(`${environment.apiUrl}/api/v1/users/change-password`, {
      id: Number(user.id),
      username: user.username,
      newPassword,
      oldPassword: forced ? undefined : oldPassword,
      forced,
    }));

    const updatedUser: User = {
      ...user,
      mustChangePassword: false,
      passwordHash: this.hashPassword(newPassword),
    };
    this._user = updatedUser;
    await this.saveUserLocally(updatedUser);
    this.store.dispatch(AuthActions.loginSuccess({ user: updatedUser }));
  }

  login(request: LoginRequest): Observable<boolean> {
    this.log.log('=== LOGIN PROCESS STARTED ===');
    this.log.log('Login attempt for: ' + request.username);
    this.log.log('Environment API URL: ' + environment.apiUrl);
    this.activityJournal?.track('LOGIN_ATTEMPT', 'AUTH', {
      attemptedUsername: request.username,
      message: `Tentative de connexion (${request.username})`,
    });

    return from(this.buildLoginRequest(request)).pipe(
      switchMap(enrichedRequest => this.healthCheckService.pingBackend().pipe(
      switchMap(isOnline => {
        this.log.log(`Health check result: ${isOnline ? 'ONLINE' : 'OFFLINE'}`);

        if (isOnline) {
          this.log.log('Backend is online, attempting API login.');
          return this.http.post<AuthResponse>(`${environment.apiUrl}/api/auth/signin`, enrichedRequest).pipe(
            switchMap(response => from(this.processAuthResponse(response, enrichedRequest.password))),
            tap(() => {
              this.openSession();
              this.log.log('Online login successful.');
              this.activityJournal?.track('LOGIN_SUCCESS', 'AUTH', {
                offline: false,
                message: 'Connexion en ligne réussie',
              });
            }),
            catchError(error => {
              this.log.log('=== API LOGIN FAILED ===');
              this.log.log('API login error: ' + JSON.stringify(error, null, 2));
              if (this.isDeviceNotAuthorizedError(error)) {
                this.activityJournal?.track('DEVICE_NOT_AUTHORIZED', 'AUTH', {
                  attemptedUsername: enrichedRequest.username,
                  httpStatus: 403,
                  message: this.getDeviceNotAuthorizedMessage(error),
                });
                void this.activityJournal?.flush(true);
                return throwError(() => new Error(this.getDeviceNotAuthorizedMessage(error)));
              }
              this.log.log('Falling back to offline authentication...');
              return from(this.authenticateOffline(enrichedRequest.username, enrichedRequest.password)).pipe(
                tap((ok) => {
                  if (ok) {
                    this.activityJournal?.track('LOGIN_SUCCESS', 'AUTH', {
                      offline: true,
                      message: 'Connexion hors ligne réussie (repli local)',
                    });
                  }
                })
              );
            })
          );
        } else {
          this.log.log('Backend is offline, attempting offline login.');
          return from(this.authenticateOffline(enrichedRequest.username, enrichedRequest.password)).pipe(
            tap((ok) => {
              if (ok) {
                this.activityJournal?.track('LOGIN_SUCCESS', 'AUTH', {
                  offline: true,
                  message: 'Connexion hors ligne réussie',
                });
              }
            })
          );
        }
      }),
      catchError(err => {
        this.log.log('=== LOGIN PROCESS FAILED ===');
        this.log.log('Complete login failure: ' + JSON.stringify(err, null, 2));
        this.activityJournal?.track('LOGIN_FAILED', 'AUTH', {
          attemptedUsername: request.username,
          message: err?.message || 'Échec de connexion',
        });
        void this.activityJournal?.flush(true);
        throw new Error(err.message || 'Une erreur est survenue lors de la connexion.');
      })
    )));
  }

  async handleDeviceNotAuthorized(): Promise<void> {
    await this.logout();
  }

  private async buildLoginRequest(request: LoginRequest): Promise<LoginRequest> {
    if (!this.featureFlagService.isFeatureEnabled(FeatureFlags.MobileDeviceRestriction)) {
      return request;
    }

    const device = await this.deviceIdentityService.getDeviceIdentity();
    return {
      ...request,
      deviceId: device.deviceId,
      deviceLabel: device.deviceLabel,
      platform: device.platform,
      model: device.model,
      appVersion: device.appVersion,
    };
  }

  private isDeviceNotAuthorizedError(error: unknown): boolean {
    if (!(error instanceof HttpErrorResponse) || error.status !== 403) {
      return false;
    }
    const body = error.error;
    if (!body) {
      return false;
    }
    if (typeof body === 'string') {
      return body.includes(DEVICE_NOT_AUTHORIZED_CODE);
    }
    return body.code === DEVICE_NOT_AUTHORIZED_CODE;
  }

  private getDeviceNotAuthorizedMessage(error: HttpErrorResponse): string {
    const body = error.error;
    if (body && typeof body === 'object' && body.message) {
      return body.message;
    }
    return 'Cet appareil n\'est pas autorisé pour ce compte. Contactez votre administrateur.';
  }

  private deviceRestrictionPreferenceKey(username: string): string {
    return `deviceRestrictionActive_${username}`;
  }

  async loginWithOAuth2(): Promise<boolean> {
    if (!this.mobileOAuth2Pkce) {
      throw new Error("Service OAuth2 mobile indisponible.");
    }
    const response = await this.mobileOAuth2Pkce.authenticate();
    const ok = await this.processAuthResponse(response, '');
    if (ok) {
      this.openSession();
      await this.log.log('Mobile OAuth2 PKCE login successful.');
    }
    return ok;
  }

  async logout(): Promise<void> {
    const current = this._user;
    const username = current?.username;
    if (username) {
      this.activityJournal?.track('LOGOUT', 'AUTH', {
        message: 'Déconnexion utilisateur',
      });
      await this.activityJournal?.flushWithin(LOGOUT_FLUSH_MAX_WAIT_MS);
    }
    if (current?.accessToken && current?.refreshToken) {
      try {
        await firstValueFrom(
          this.http.post(`${environment.apiUrl}/api/auth/logout`, {
            refreshToken: current.refreshToken,
            idTokenHint: current.idToken,
          })
        );
      } catch {
        // Hors ligne ou serveur indisponible : ne jamais bloquer la déconnexion locale
      }
    }
    this._user = null;
    this._isAuthenticated = false;
    await Preferences.remove({ key: 'currentUser' });
    await this.storage.remove('initialization_complete');
    await this.memoryManagementService.clearMemoryCache();
    if (username) {
      await this.dailyConsentState.clearConsent(username);
      await Preferences.remove({ key: this.deviceRestrictionPreferenceKey(username) });
    }
    this.log.log('User logged out and local state reset.');
  }

  private async processAuthResponse(response: AuthResponse, passwordPlain: string): Promise<boolean> {
    const user: User = {
      id: response.id,
      username: response.username,
      email: response.email,
      roles: response.roles,
      profil: response.profil,
      accessToken: response.accessToken,
      refreshToken: response.refreshToken,
      idToken: response.idToken,
      authMode: response.authMode ?? 'JWT',
      passwordHash: passwordPlain ? this.hashPassword(passwordPlain) : undefined,
      mustChangePassword: response.mustChangePassword === true,
      agencyId: response.agencyId,
      agencyName: response.agencyName,
    };
    this._user = user;
    await this.saveUserLocally(user);
    await Preferences.set({
      key: this.deviceRestrictionPreferenceKey(user.username),
      value: String(response.deviceRestrictionActive === true),
    });
    this.store.dispatch(AuthActions.loginSuccess({ user }));
    await this.dailyConsentState.restoreFromPreferences(user.username);
    return true;
  }

  private async authenticateOffline(username: string, passwordPlain: string): Promise<boolean> {
    if (this.featureFlagService.isFeatureEnabled(FeatureFlags.MobileDeviceRestriction)) {
      const { value } = await Preferences.get({ key: this.deviceRestrictionPreferenceKey(username) });
      if (value === 'true') {
        throw new Error(
          'Connexion internet requise pour vérifier l\'appareil autorisé.\n\n' +
          'Veuillez vous connecter au réseau de l\'entreprise pour vous authentifier.'
        );
      }
    }

    // Vérifier si l'initialisation est complète pour aujourd'hui
    const isInitComplete = await this.initValidationService.isInitializationCompleteForToday();

    if (!isInitComplete) {
      console.warn('Offline login blocked: Initialization not complete for today');
      await this.log.log('Offline login blocked: Initialization not complete for today');
      throw new Error(
        'Initialisation incomplète pour aujourd\'hui.\n\n' +
        'Veuillez vous connecter au réseau de l\'entreprise pour initialiser vos données avant de travailler en mode hors ligne.\n\n' +
        'Cela garantit que vous disposez de toutes les informations nécessaires pour votre journée de travail.'
      );
    }

    try {
      // Vérifier si les tables critiques sont vides
      const tablesEmpty = await this.dbService.areTablesEmpty();

      if (tablesEmpty) {
        console.log('Critical tables are empty, checking for backup file...');
        await this.log.log('Critical tables are empty, checking for backup file...');

        // Chercher le fichier de backup le plus récent
        const backupFilePath = await this.dbService.findLatestBackupFile();

        if (backupFilePath) {
          console.log('Backup file found, restoring database...');
          await this.log.log('Backup file found, restoring database...');

          // Restaurer la base de données depuis le backup
          const result = await this.dbService.restoreFromBackup(backupFilePath);
          const outcome = result.success
            ? 'Database restored successfully from backup'
            : `Database restore cancelled: ${result.errors[0]?.error}`;

          console.log(outcome);
          await this.log.log(outcome);
        } else {
          console.warn('No backup file found, continuing with empty database');
          await this.log.log('No backup file found, continuing with empty database');
        }
      }
    } catch (error) {
      console.error('Error during backup restoration:', error);
      const errorMessage = error instanceof Error ? error.message : String(error);
      await this.log.log('Error during backup restoration: ' + errorMessage);
      // Continuer avec l'authentification même si la restauration échoue
    }

    // Procéder avec l'authentification offline normale
    let storedUser = await this.getUserLocally();

    if (!storedUser) {
      // Si pas trouvé dans les préférences, chercher dans SQLite
      storedUser = await this.dbService.getUserByUsername(username);
      if (storedUser) {
        // Si trouvé dans SQLite, le sauvegarder dans les préférences pour la prochaine fois
        await this.saveUserLocally(storedUser);
      }
    }

    if (storedUser && storedUser.username === username && storedUser.passwordHash === this.hashPassword(passwordPlain)) {
      if (storedUser.mustChangePassword) {
        throw new Error(
          'Vous devez définir un nouveau mot de passe en ligne avant de continuer.\n\n' +
          'Connectez-vous au réseau de l\'entreprise pour finaliser le changement de mot de passe.'
        );
      }
      this._user = storedUser;
      this.openSession();
      console.log('Offline login successful');
      await this.log.log('Offline login successful');
      // Dispatch login success to update the store
      this.store.dispatch(AuthActions.loginSuccess({ user: storedUser }));
      await this.dailyConsentState.restoreFromPreferences(storedUser.username);
      return true;
    } else if (storedUser && storedUser.username === username && storedUser.passwordHash !== this.hashPassword(passwordPlain)) {
      console.warn('Offline login failed: Incorrect password');
      await this.log.log('Offline login failed: Incorrect password');
      throw new Error('Nom d\'utilisateur ou mot de passe incorrect');
    } else {
      console.warn('Offline login failed: User not configured');
      await this.log.log('Offline login failed: User not configured');
      throw new Error('Utilisateur non configuré pour cet appareil !');
    }
  }

  private async saveUserLocally(user: User): Promise<void> {
    await Preferences.set({ key: 'currentUser', value: JSON.stringify(user) });
    // Also save to SQLite if needed
    // Example: await this.dbService.saveUser(user);
  }

  private async getUserLocally(): Promise<User | null> {
    const { value } = await Preferences.get({ key: 'currentUser' });
    return value ? JSON.parse(value) : null;
  }

  /**
   * Vérifie le mot de passe saisi contre celui enregistré localement pour l'utilisateur courant.
   */
  async verifyCurrentUserPassword(passwordPlain: string): Promise<boolean> {
    const user = this._user ?? await this.getUserLocally();
    if (!user?.passwordHash) {
      return false;
    }
    return user.passwordHash === this.hashPassword(passwordPlain);
  }

  // Simple hash for demonstration. In production, use a robust crypto library.
  private hashPassword(password: string): string {
    return btoa(password); // Base64 encode for simplicity
  }
}
