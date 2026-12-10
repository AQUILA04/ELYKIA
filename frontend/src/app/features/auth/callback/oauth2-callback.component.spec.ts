import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { OAuth2CallbackComponent } from './oauth2-callback.component';
import { AuthConfigService } from '@core/auth/auth-config.service';
import { OidcPkceService } from '@core/auth/oidc-pkce.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AuthService } from '@features/auth/service/auth.service';
import { environment } from '@env/environment';

describe('OAuth2CallbackComponent', () => {
  let httpMock: HttpTestingController;
  let routerMock: { navigate: ReturnType<typeof vi.fn>; navigateByUrl: ReturnType<typeof vi.fn> };
  let authConfigMock: { init: ReturnType<typeof vi.fn> };
  let oidcPkceMock: { exchangeAuthorizationCode: ReturnType<typeof vi.fn> };
  let tokenStorageMock: Record<string, ReturnType<typeof vi.fn>>;
  let authServiceMock: { hydrateSession: ReturnType<typeof vi.fn> };

  const setup = (queryParams: Record<string, string>) => {
    routerMock = {
      navigate: vi.fn().mockResolvedValue(true),
      navigateByUrl: vi.fn().mockResolvedValue(true),
    };
    authConfigMock = {
      init: vi.fn().mockResolvedValue({ mode: 'OAUTH2' }),
    };
    oidcPkceMock = {
      exchangeAuthorizationCode: vi.fn().mockResolvedValue({
        tokens: {
          access_token: 'oauth2-access-token',
          refresh_token: 'oauth2-refresh-token',
          id_token: 'oauth2-id-token',
          token_type: 'Bearer',
        },
        returnUrl: '/home',
      }),
    };
    tokenStorageMock = {
      saveToken: vi.fn(),
      saveRefreshToken: vi.fn(),
      saveIdToken: vi.fn(),
      saveAuthMode: vi.fn(),
      saveUser: vi.fn(),
      saveAgencyId: vi.fn(),
    };
    authServiceMock = {
      hydrateSession: vi.fn(),
    };

    TestBed.configureTestingModule({
      imports: [OAuth2CallbackComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(queryParams) } } },
        { provide: Router, useValue: routerMock },
        { provide: AuthConfigService, useValue: authConfigMock },
        { provide: OidcPkceService, useValue: oidcPkceMock },
        { provide: TokenStorageService, useValue: tokenStorageMock },
        { provide: AuthService, useValue: authServiceMock },
      ],
    });

    httpMock = TestBed.inject(HttpTestingController);
    return TestBed.createComponent(OAuth2CallbackComponent);
  };

  afterEach(() => {
    httpMock.verify();
  });

  it('shows error message when OAuth2 provider returns an error param', async () => {
    const fixture = setup({ error: 'access_denied', error_description: 'Utilisateur refusé' });
    await fixture.componentInstance.ngOnInit();

    expect(fixture.componentInstance.errorMessage).toBe('Utilisateur refusé');
    expect(oidcPkceMock.exchangeAuthorizationCode).not.toHaveBeenCalled();
  });

  it('exchanges code, loads /api/auth/me, hydrates session and navigates to returnUrl', async () => {
    const fixture = setup({ code: 'auth-code-123', state: 'state-xyz' });
    const initPromise = fixture.componentInstance.ngOnInit();

    await Promise.resolve();
    await Promise.resolve();

    const meReq = httpMock.expectOne(`${environment.apiUrl}/api/auth/me`);
    expect(meReq.request.headers.get('Authorization')).toBe('Bearer oauth2-access-token');
    meReq.flush({
      id: 42,
      username: 'manager1',
      email: 'manager1@elykia.local',
      roles: ['ROLE_MANAGER'],
      profil: 'GESTIONNAIRE',
      agencyId: 7,
      deviceRestrictionActive: false,
      mustChangePassword: false,
      authSource: 'OAUTH2_EMBEDDED',
    });

    await initPromise;

    expect(tokenStorageMock['saveToken']).toHaveBeenCalledWith('oauth2-access-token');
    expect(tokenStorageMock['saveRefreshToken']).toHaveBeenCalledWith('oauth2-refresh-token');
    expect(tokenStorageMock['saveAuthMode']).toHaveBeenCalledWith('OAUTH2');
    expect(tokenStorageMock['saveAgencyId']).toHaveBeenCalledWith('7');
    expect(authServiceMock.hydrateSession).toHaveBeenCalledTimes(1);
    expect(routerMock.navigateByUrl).toHaveBeenCalledWith('/home');
  });
});
