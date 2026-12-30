import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { StaffContract, StaffContractAmendment } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { ContractAmendmentsComponent } from './contract-amendments.component';

describe('ContractAmendmentsComponent', () => {
  const contract = { id: 9, contractNumber: 'CTR-1', status: 'ACTIVE' } as StaffContract;
  let api: any;

  beforeEach(() => {
    api = { listAmendments: vi.fn(), createAmendment: vi.fn() };
    api.listAmendments.mockReturnValue(of([]));
    api.createAmendment.mockReturnValue(of({} as StaffContractAmendment));
    TestBed.configureTestingModule({
      imports: [ContractAmendmentsComponent],
      providers: [
        { provide: StaffPayrollApiService, useValue: api },
        { provide: AlertService, useValue: { showSuccess: vi.fn(), showError: vi.fn() } },
      ],
    });
  });

  it('sends only the fields that change', () => {
    const fixture = TestBed.createComponent(ContractAmendmentsComponent);
    fixture.componentRef.setInput('contract', contract);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    expect(api.listAmendments).toHaveBeenCalledWith(9);

    component.effectiveDate = '2026-07-01';
    component.reason = 'Augmentation';
    expect(component.canSubmit()).toBe(false);
    component.salary = 120000;
    component.submit();

    expect(api.createAmendment).toHaveBeenCalledWith(9, {
      effectiveDate: '2026-07-01',
      reason: 'Augmentation',
      newBaseSalary: 120000,
      newJobRoleCode: null,
      newRemunerationMode: null,
      newEndDate: null,
    });
  });
});
