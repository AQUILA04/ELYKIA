import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MobileOAuth2PkceService } from './mobile-oauth2-pkce.service';
import { DeviceIdentityService } from './device-identity.service';
import { FeatureFlagService } from './feature-flag.service';

describe('MobileOAuth2PkceService', () => {
  let service: MobileOAuth2PkceService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: DeviceIdentityService,
          useValue: {
            getDeviceIdentity: vi.fn().mockResolvedValue({
              deviceId: 'dev-1',
              deviceLabel: 'Pixel',
              platform: 'android',
              model: 'Pixel 8',
              appVersion: '3.6.0',
            }),
          },
        },
        {
          provide: FeatureFlagService,
          useValue: {
            isFeatureEnabled: vi.fn().mockReturnValue(true),
          },
        },
      ],
    });
    service = TestBed.inject(MobileOAuth2PkceService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('loads discovery config for mobile channel and builds PKCE S256 request', async () => {
    const discoveryPromise = service.loadDiscovery();
    const req = httpMock.expectOne((r) => r.url.includes('/api/auth/config') && r.params.get('channel') === 'mobile');
    req.flush({
      mode: 'HYBRID',
      provider: 'EMBEDDED',
      legacyPasswordLoginEnabled: true,
      oauth2Enabled: true,
      oauth2: {
        issuer: 'https://elykia.example.com/api',
        authorizationEndpoint: 'https://elykia.example.com/api/oauth2/authorize',
        tokenEndpoint: 'https://elykia.example.com/api/oauth2/token',
        clientId: 'elykia-mobile',
        scopes: 'openid profile email',
        pkceRequired: true,
        codeChallengeMethod: 'S256',
        responseType: 'code',
      },
    });
    const discovery = await discoveryPromise;
    expect(discovery.mode).toBe('HYBRID');

    const authReq = await service.buildAuthorizationRequest(discovery);
    const url = new URL(authReq.authorizationUrl);
    expect(url.searchParams.get('client_id')).toBe('elykia-mobile');
    expect(url.searchParams.get('code_challenge_method')).toBe('S256');
    expect(url.searchParams.get('code_challenge')).toBeTruthy();
    expect(authReq.codeVerifier.length).toBeGreaterThanOrEqual(43);
  });

  it('hydrates /api/auth/me with X-Device-Id headers', async () => {
    const promise = service.hydrateMobileProfile({
      access_token: 'rs256-tok',
      refresh_token: 'rt-1',
      id_token: 'id-1',
      token_type: 'Bearer',
    });

    await Promise.resolve();
    const req = httpMock.expectOne((r) => r.url.includes('/api/auth/me'));
    expect(req.request.headers.get('Authorization')).toBe('Bearer rs256-tok');
    expect(req.request.headers.get('X-Device-Id')).toBe('dev-1');
    req.flush({
      id: 7,
      username: 'com001',
      email: 'com001@elykia.tg',
      roles: ['ROLE_PROMOTER'],
      profil: 'PROMOTER',
      agencyId: 2,
      deviceRestrictionActive: true,
      mustChangePassword: false,
    });

    const authResponse = await promise;
    expect(authResponse.username).toBe('com001');
    expect(authResponse.authMode).toBe('OAUTH2');
    expect(authResponse.agencyId).toBe(2);
    expect(authResponse.deviceRestrictionActive).toBe(true);
  });
});
