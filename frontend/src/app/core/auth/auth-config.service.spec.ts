import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthConfigService } from './auth-config.service';

describe('AuthConfigService', () => {
  let service: AuthConfigService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthConfigService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('loads OAuth2 discovery config from /api/auth/config', async () => {
    const promise = service.init();
    const req = httpMock.expectOne((r) => r.url.includes('/api/auth/config') && r.params.get('channel') === 'web');
    req.flush({
      mode: 'HYBRID',
      provider: 'EMBEDDED',
      legacyPasswordLoginEnabled: true,
      oauth2Enabled: true,
      oauth2: {
        issuer: 'http://localhost:8081',
        authorizationEndpoint: 'http://localhost:8081/oauth2/authorize',
        tokenEndpoint: 'http://localhost:8081/oauth2/token',
        clientId: 'elykia-web',
        scopes: 'openid profile email',
        pkceRequired: true,
        codeChallengeMethod: 'S256',
        responseType: 'code',
      },
    });
    await promise;

    expect(service.isOAuth2Enabled()).toBe(true);
    expect(service.isLegacyPasswordEnabled()).toBe(true);
    expect(service.getSnapshot().mode).toBe('HYBRID');
  });

  it('falls back to JWT mode if /api/auth/config fails', async () => {
    const promise = service.init();
    const req = httpMock.expectOne((r) => r.url.includes('/api/auth/config'));
    req.flush({ message: 'Not found' }, { status: 404, statusText: 'Not Found' });
    await promise;

    expect(service.isOAuth2Enabled()).toBe(false);
    expect(service.isLegacyPasswordEnabled()).toBe(true);
    expect(service.getSnapshot().mode).toBe('JWT');
  });
});
