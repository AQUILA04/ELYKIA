import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it, beforeEach, afterEach } from 'vitest';
import { RecoveryHubApiService } from './recovery-hub-api.service';

describe('RecoveryHubApiService', () => {
  let service: RecoveryHubApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), RecoveryHubApiService],
    });
    service = TestBed.inject(RecoveryHubApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('fetches aging summary from /v2/recovery/analytics/aging', () => {
    let result: unknown;
    service.getAging('COM001').subscribe((r) => (result = r));

    const req = httpMock.expectOne((r) => r.url.endsWith('/v2/recovery/analytics/aging'));
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('commercialUsername')).toBe('COM001');
    req.flush({ data: { totalCreditsCount: 2, totalRemainingAmount: 50000, buckets: [] } });

    expect(result).toEqual({ totalCreditsCount: 2, totalRemainingAmount: 50000, buckets: [] });
  });

  it('submits RM cash remittance to /v2/recovery/remittances', () => {
    let result: unknown;
    service.submitRemittance(25000, 'Fin de journée').subscribe((r) => (result = r));

    const req = httpMock.expectOne((r) => r.url.endsWith('/v2/recovery/remittances'));
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ declaredAmount: 25000, note: 'Fin de journée' });
    req.flush({ data: { id: 1, reference: 'REM-RM-20261230-0001', status: 'SUBMITTED' } });

    expect(result).toEqual({ id: 1, reference: 'REM-RM-20261230-0001', status: 'SUBMITTED' });
  });
});
