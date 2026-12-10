import { TestBed } from '@angular/core/testing';
import {
  HTTP_INTERCEPTORS,
  HttpClient,
  provideHttpClient,
  withInterceptorsFromDi,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { CustomerAuthInterceptor } from './customer-auth.interceptor';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { CustomerAuthConfigService } from '../services/customer-auth-config.service';

describe('CustomerAuthInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let sessionMock: { currentSession: { token: string; refreshToken?: string } | null };
  let authConfigSpy: jasmine.SpyObj<CustomerAuthConfigService>;

  beforeEach(() => {
    sessionMock = {
      currentSession: { token: 'expired-token', refreshToken: 'refresh-1' },
    };
    authConfigSpy = jasmine.createSpyObj<CustomerAuthConfigService>(
      'CustomerAuthConfigService',
      ['refreshSession'],
    );

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        { provide: CustomerSessionService, useValue: sessionMock },
        { provide: CustomerAuthConfigService, useValue: authConfigSpy },
        { provide: HTTP_INTERCEPTORS, useClass: CustomerAuthInterceptor, multi: true },
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should attach Bearer token to protected API calls', () => {
    http.get('/api/customer/dashboard').subscribe();

    const req = httpMock.expectOne('/api/customer/dashboard');
    expect(req.request.headers.get('Authorization')).toBe('Bearer expired-token');
    req.flush({ ok: true });
  });

  it('should not attach Bearer token to public auth endpoints', () => {
    http.get('/api/auth/config?channel=customer').subscribe();

    const req = httpMock.expectOne('/api/auth/config?channel=customer');
    expect(req.request.headers.has('Authorization')).toBeFalse();
    req.flush({ mode: 'JWT' });
  });

  it('should silently refresh and replay once on 401 when refreshToken is present', async () => {
    authConfigSpy.refreshSession.and.callFake(async () => {
      sessionMock.currentSession = { token: 'fresh-token', refreshToken: 'refresh-2' };
      return true;
    });

    let responseData: unknown;
    http.get('/api/customer/dashboard').subscribe((data) => {
      responseData = data;
    });

    const initial = httpMock.expectOne('/api/customer/dashboard');
    expect(initial.request.headers.get('Authorization')).toBe('Bearer expired-token');
    initial.flush({ message: 'Unauthorized' }, { status: 401, statusText: 'Unauthorized' });

    await Promise.resolve();
    await Promise.resolve();

    const retried = httpMock.expectOne('/api/customer/dashboard');
    expect(retried.request.headers.get('Authorization')).toBe('Bearer fresh-token');
    retried.flush({ balance: 15000 });

    expect(authConfigSpy.refreshSession).toHaveBeenCalledTimes(1);
    expect(responseData).toEqual({ balance: 15000 });
  });
});
