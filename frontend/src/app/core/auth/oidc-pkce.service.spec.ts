import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthConfigService } from './auth-config.service';
import { OidcPkceService } from './oidc-pkce.service';

describe('OidcPkceService', () => {
  let service: OidcPkceService;
  let httpMock: HttpTestingController;
  let authConfigMock: Pick<AuthConfigService, 'getSnapshot'>;

  beforeEach(() => {
    sessionStorage.clear();
    authConfigMock = {
      getSnapshot: () => ({
        mode: 'OAUTH2',
        provider: 'EMBEDDED',
        legacyPasswordLoginEnabled: false,
        oauth2Enabled: true,
        oauth2: {
          issuer: 'http://localhost:8081',
          authorizationEndpoint: 'http://localhost:8081/oauth2/authorize',
          tokenEndpoint: 'http://localhost:8081/oauth2/token',
          endSessionEndpoint: 'http://localhost:8081/connect/logout',
          clientId: 'elykia-web',
          scopes: 'openid profile email',
          pkceRequired: true,
          codeChallengeMethod: 'S256',
          responseType: 'code',
        },
      }),
    };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthConfigService, useValue: authConfigMock },
      ],
    });
    service = TestBed.inject(OidcPkceService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    sessionStorage.clear();
  });

  it('builds PKCE S256 authorization URL and exchanges authorization code validating CSRF state', async () => {
    const authUrl = await service.buildAuthorizationUrl('/modules');
    const parsed = new URL(authUrl);

    expect(parsed.origin + parsed.pathname).toBe('http://localhost:8081/oauth2/authorize');
    expect(parsed.searchParams.get('client_id')).toBe('elykia-web');
    expect(parsed.searchParams.get('code_challenge_method')).toBe('S256');
    expect(parsed.searchParams.get('code_challenge')).toBeTruthy();

    const state = parsed.searchParams.get('state')!;
    const exchangePromise = service.exchangeAuthorizationCode('auth-code-xyz', state);

    const tokenReq = httpMock.expectOne('http://localhost:8081/oauth2/token');
    expect(tokenReq.request.method).toBe('POST');
    expect(tokenReq.request.body).toContain('grant_type=authorization_code');
    expect(tokenReq.request.body).toContain('code=auth-code-xyz');
    expect(tokenReq.request.body).toContain('code_verifier=');
    tokenReq.flush({
      access_token: 'eyJ-access',
      refresh_token: 'rt-1',
      id_token: 'eyJ-id',
      token_type: 'Bearer',
    });

    const result = await exchangePromise;
    expect(result.tokens.access_token).toBe('eyJ-access');
    expect(result.returnUrl).toBe('/modules');
  });

  it('rejects code exchange when CSRF state mismatches', async () => {
    await service.buildAuthorizationUrl('/home');
    await expect(service.exchangeAuthorizationCode('code-1', 'wrong-state')).rejects.toThrow(/state/i);
  });
});
