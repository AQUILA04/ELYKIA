import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CustomerAuthConfigService } from './customer-auth-config.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';

describe('CustomerAuthConfigService', () => {
  let service: CustomerAuthConfigService;
  let session: CustomerSessionService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CustomerAuthConfigService);
    session = TestBed.inject(CustomerSessionService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('loads customer channel discovery from /api/auth/config', async () => {
    const promise = service.loadDiscovery();
    const req = httpMock.expectOne((r) => r.url.includes('/api/auth/config') && r.params.get('channel') === 'customer');
    req.flush({
      mode: 'HYBRID',
      provider: 'EMBEDDED',
      legacyPasswordLoginEnabled: true,
      oauth2Enabled: true,
      customerOAuth2Policy: 'EMBEDDED_TOKEN_EXCHANGE',
    });
    const result = await promise;
    expect(result.mode).toBe('HYBRID');
    expect(result.customerOAuth2Policy).toBe('EMBEDDED_TOKEN_EXCHANGE');
  });

  it('refreshes customer session via /auth/refresh when refreshToken is present', async () => {
    session.saveSession({
      token: 'old-tok',
      refreshToken: 'rt-1',
      clientId: '10',
      fullName: 'Kofi Mensah',
      phone: '90123456',
      expiresAt: new Date(Date.now() - 1000).toISOString(),
      isAuthenticated: true,
    });

    const promise = service.refreshSession();
    const req = httpMock.expectOne((r) => r.url.endsWith('/auth/refresh'));
    expect(req.request.body).toEqual({ refreshToken: 'rt-1' });
    req.flush({
      token: 'new-rs256-tok',
      refreshToken: 'rt-2',
      authMode: 'OAUTH2_EMBEDDED',
      clientId: '10',
      fullName: 'Kofi Mensah',
      phone: '90123456',
      expiresAt: new Date(Date.now() + 900_000).toISOString(),
      activationStatus: 'ACTIVE',
    });

    const renewed = await promise;
    expect(renewed).toBeTrue();
    expect(session.currentSession?.token).toBe('new-rs256-tok');
    expect(session.currentSession?.refreshToken).toBe('rt-2');
  });
});
