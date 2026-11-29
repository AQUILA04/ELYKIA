import type { Mock } from "vitest";
import { of, throwError } from 'rxjs';
import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { provideMockStore, MockStore } from '@ngrx/store/testing';
import { Preferences } from '@capacitor/preferences';
import { AuthService } from './auth.service';
import { DatabaseService } from './database.service';
import { LoggerService } from './logger.service';
import { HealthCheckService } from './health-check.service';
import { Storage } from '@ionic/storage-angular';
import { MemoryManagementService } from './memory-management.service';
import { InitializationValidationService } from './initialization-validation.service';
import { DailyConsentStateService } from '../daily-consent/daily-consent-state.service';
import { DeviceIdentityService } from './device-identity.service';
import { FeatureFlagService } from './feature-flag.service';
import * as AuthActions from '../../store/auth/auth.actions';

vi.mock('@capacitor/preferences', () => ({
    Preferences: {
        get: vi.fn(),
        set: vi.fn(),
        remove: vi.fn(),
    },
}));

describe('AuthService session expiry', () => {
  let service: AuthService;
  let store: MockStore;
  let http: { post: Mock };
  let featureFlags: { isFeatureEnabled: Mock };

  // Les spies sur Preferences ne tiennent pas toujours (proxy Capacitor) : on isole le stockage web.
  beforeEach(() => localStorage.clear());
  afterEach(() => localStorage.clear());

  beforeEach(() => {
    vi.mocked(Preferences.get).mockResolvedValue({ value: null });
    vi.mocked(Preferences.remove).mockResolvedValue(undefined);
    vi.mocked(Preferences.set).mockResolvedValue(undefined);

    http = { post: vi.fn() };
    featureFlags = { isFeatureEnabled: vi.fn().mockReturnValue(false) };

    TestBed.configureTestingModule({
      providers: [
        AuthService,
        provideMockStore(),
        { provide: HttpClient, useFactory: () => http },
        { provide: DatabaseService, useValue: {} },
        { provide: LoggerService, useValue: { log: () => Promise.resolve() } },
        { provide: HealthCheckService, useValue: {} },
        { provide: Storage, useValue: {} },
        { provide: MemoryManagementService, useValue: {} },
        { provide: InitializationValidationService, useValue: {} },
        { provide: DailyConsentStateService, useValue: {} },
        { provide: DeviceIdentityService, useValue: {} },
        { provide: FeatureFlagService, useFactory: () => featureFlags },
      ],
    });

    store = TestBed.inject(MockStore);
    vi.spyOn(store, 'dispatch');
    service = TestBed.inject(AuthService);
  });

  function markAuthenticated(): void {
    (service as unknown as { openSession(): void }).openSession();
  }

  it('does nothing when nobody is signed in', () => {
    expect(service.handleUnauthorized()).toBe(false);
    expect(store.dispatch).not.toHaveBeenCalled();
    expect(service.consumeSessionExpiredNotice()).toBe(false);
  });

  it('dispatches logout once and keeps a notice for the login screen', () => {
    markAuthenticated();

    expect(service.handleUnauthorized()).toBe(true);
    expect(service.handleUnauthorized()).toBe(true);

    expect(store.dispatch).toHaveBeenCalledTimes(1);
    expect(store.dispatch).toHaveBeenCalledWith(AuthActions.logout());
    expect(service.consumeSessionExpiredNotice()).toBe(true);
    expect(service.consumeSessionExpiredNotice()).toBe(false);
  });

  it('can expire again after a new session', () => {
    markAuthenticated();
    service.handleUnauthorized();
    (store.dispatch as Mock).mockClear();

    markAuthenticated();
    expect(service.handleUnauthorized()).toBe(true);
    expect(store.dispatch).toHaveBeenCalledTimes(1);
  });

  it('announces an expired session once, without logging out, when entries are kept', () => {
    markAuthenticated();
    let emitted = 0;
    service.sessionExpiredKeptData$.subscribe(() => emitted++);

    service.notifySessionExpiredKeepingData();
    service.notifySessionExpiredKeepingData();

    expect(emitted).toBe(1);
    expect(store.dispatch).not.toHaveBeenCalled();
  });

  it('stays silent when nobody is signed in', () => {
    let emitted = 0;
    service.sessionExpiredKeptData$.subscribe(() => emitted++);
    service.notifySessionExpiredKeepingData();
    expect(emitted).toBe(0);
  });

  describe('refreshAccessToken', () => {
    const signIn = () => {
      (service as unknown as { _user: unknown })._user = {
        id: '1', username: 'rm', email: '', roles: [], accessToken: 'old', refreshToken: 'r1',
      };
      markAuthenticated();
    };

    it('stores the new access token and keeps the refresh token', async () => {
      signIn();
      http.post.mockReturnValue(of({ accessToken: 'new', refreshToken: 'r1' }));

      expect(await service.refreshAccessToken()).toBe(true);
      expect(service.currentUser?.accessToken).toBe('new');
    });

    it('shares a single call between concurrent requests', async () => {
      signIn();
      http.post.mockReturnValue(of({ accessToken: 'new', refreshToken: 'r1' }));

      const results = await Promise.all([service.refreshAccessToken(), service.refreshAccessToken()]);

      expect(results).toEqual([true, true]);
      expect(http.post).toHaveBeenCalledTimes(1);
    });

    it('reports failure and leaves the session untouched when the server refuses', async () => {
      signIn();
      http.post.mockReturnValue(throwError(() => new Error('refused')));

      expect(await service.refreshAccessToken()).toBe(false);
      expect(service.currentUser?.accessToken).toBe('old');
      expect(store.dispatch).not.toHaveBeenCalled();
    });

    it('does nothing without an open session', async () => {
      expect(await service.refreshAccessToken()).toBe(false);
      expect(http.post).not.toHaveBeenCalled();
    });
  });
});
