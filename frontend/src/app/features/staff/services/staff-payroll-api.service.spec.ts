import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { StaffPayrollApiService } from './staff-payroll-api.service';
import { environment } from '@env/environment';

describe('StaffPayrollApiService', () => {
  let service: StaffPayrollApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(StaffPayrollApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('calls GET /v2/staff with query filters', () => {
    service.listStaff({ status: 'ACTIVE', search: 'Koffi' }).subscribe();
    const req = httpMock.expectOne(
      `${environment.apiUrl}/api/v2/staff?status=ACTIVE&search=Koffi`,
    );
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('calls POST /v2/payroll/runs/prepare and validate', () => {
    service.prepareRun('2026-06', 'Paie juin').subscribe();
    const prep = httpMock.expectOne(`${environment.apiUrl}/api/v2/payroll/runs/prepare`);
    expect(prep.request.method).toBe('POST');
    expect(prep.request.body).toEqual({ payrollMonth: '2026-06', notes: 'Paie juin' });
    prep.flush({ id: 1, reference: 'PAY-202606-ALL' });

    service.validateRun(1).subscribe();
    const val = httpMock.expectOne(`${environment.apiUrl}/api/v2/payroll/runs/1/validate`);
    expect(val.request.method).toBe('POST');
    val.flush({ id: 1, status: 'VALIDATED' });
  });

  it('calls GET /v2/payroll/my-remuneration for self-service', () => {
    service.getMyRemuneration('2026-06').subscribe();
    const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/payroll/my-remuneration?month=2026-06`);
    expect(req.request.method).toBe('GET');
    req.flush({ staffMemberId: 1, payrollMonth: '2026-06', payslips: [] });
  });

  it('calls GET /v2/staff/my-profile for the personal file', () => {
    service.getMyProfile().subscribe();
    const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/staff/my-profile`);
    expect(req.request.method).toBe('GET');
    req.flush({ member: { id: 1 }, activeContract: null });
  });
});
