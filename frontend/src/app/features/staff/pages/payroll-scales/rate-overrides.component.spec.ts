import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { PayrollRateOverride } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { RateOverridesComponent } from './rate-overrides.component';

describe('RateOverridesComponent', () => {
  let api: any;

  beforeEach(() => {
    api = { listStaff: vi.fn(), listContracts: vi.fn(), listRateOverrides: vi.fn(), createRateOverride: vi.fn() };
    api.listStaff.mockReturnValue(of([]));
    api.listContracts.mockReturnValue(of([]));
    api.listRateOverrides.mockReturnValue(of([]));
    api.createRateOverride.mockReturnValue(of({} as PayrollRateOverride));
    TestBed.configureTestingModule({
      imports: [RateOverridesComponent],
      providers: [
        { provide: StaffPayrollApiService, useValue: api },
        { provide: AlertService, useValue: { showSuccess: vi.fn(), showError: vi.fn() } },
      ],
    });
  });

  it('sends either a rate or a flat amount', () => {
    const fixture = TestBed.createComponent(RateOverridesComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    component.contractId = 9;
    component.kind = 'flat';
    component.value = 250;
    component.from = '2026-07-01';
    component.reason = 'Accord';
    component.create();

    expect(api.createRateOverride).toHaveBeenCalledWith(
      expect.objectContaining({ staffContractId: 9, overrideFlat: 250, overrideRate: null }),
    );
  });
});
