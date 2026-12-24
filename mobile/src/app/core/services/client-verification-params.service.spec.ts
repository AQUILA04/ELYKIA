import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from 'src/environments/environment';
import { ClientVerificationParamsService } from './client-verification-params.service';

describe('ClientVerificationParamsService', () => {
  let service: ClientVerificationParamsService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    localStorage.removeItem('elykia_client_verification_params_v1');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        ClientVerificationParamsService,
      ],
    });
    service = TestBed.inject(ClientVerificationParamsService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.removeItem('elykia_client_verification_params_v1');
  });

  it('reads secretary verification flags on /api/parameters/enabled as raw booleans', async () => {
    const pending = service.refresh(true);
    httpMock.expectOne(
      `${environment.apiUrl}/api/parameters/enabled/CLIENT_SECRETARY_VERIFICATION_REQUIRED`,
    ).flush(false);
    httpMock.expectOne(
      `${environment.apiUrl}/api/parameters/enabled/CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION`,
    ).flush(true);
    await pending;
    expect(service.verificationRequired).toBe(false);
    expect(service.canDeliverOrSellOffline('PENDING')).toBe(true);
  });

  it('does not treat an empty page payload as verification required', async () => {
    const pending = service.refresh(true);
    const emptyPage = { data: { content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } } };
    httpMock.expectOne(
      `${environment.apiUrl}/api/parameters/enabled/CLIENT_SECRETARY_VERIFICATION_REQUIRED`,
    ).flush(emptyPage);
    httpMock.expectOne(
      `${environment.apiUrl}/api/parameters/enabled/CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION`,
    ).flush(emptyPage);
    await pending;
    expect(service.verificationRequired).toBe(false);
    expect(service.canDeliverOrSellOffline('PENDING')).toBe(true);
  });
});
