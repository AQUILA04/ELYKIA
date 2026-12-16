import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { PilotageInsightsApiService } from './pilotage-insights.service';
import { environment } from '@env/environment';

describe('PilotageInsightsApiService', () => {
  let service: PilotageInsightsApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), PilotageInsightsApiService],
    });
    service = TestBed.inject(PilotageInsightsApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('fetches client status insights', () => {
    let result: unknown;
    service.getClientStatusInsights(5).subscribe((r) => (result = r));

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/pilotage/insights/clients?agencyId=5`);
    expect(req.request.method).toBe('GET');
    req.flush({ data: { global: { active: 10 }, perCommercial: [] } });
    expect(result).toEqual({ global: { active: 10 }, perCommercial: [] });
  });

  it('fetches agent profitability ranking', () => {
    let result: unknown;
    service.getAgentProfitability('2026-12-01', '2026-12-15').subscribe((r) => (result = r));

    const req = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/bi/agents/profitability?startDate=2026-12-01&endDate=2026-12-15`,
    );
    expect(req.request.method).toBe('GET');
    req.flush({ data: [{ rank: 1, commercialUsername: 'kofi', netContribution: 120000 }] });
    expect(result).toEqual([{ rank: 1, commercialUsername: 'kofi', netContribution: 120000 }]);
  });

  it('fetches payroll ledger and outstanding', () => {
    service.getPayrollLedger('2026-12').subscribe();
    const ledgerReq = httpMock.expectOne(`${environment.apiUrl}/api/v1/pilotage/insights/payroll/ledger?month=2026-12`);
    expect(ledgerReq.request.method).toBe('GET');
    ledgerReq.flush({ data: { payrollMonth: '2026-12', runCount: 1 } });

    service.getPayrollOutstanding().subscribe();
    const outReq = httpMock.expectOne(`${environment.apiUrl}/api/v1/pilotage/insights/payroll/outstanding`);
    expect(outReq.request.method).toBe('GET');
    outReq.flush({ data: { totalOutstanding: 50000 } });
  });
});
