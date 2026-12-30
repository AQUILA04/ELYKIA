import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { PayrollDispute } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { PayrollDisputesComponent } from './payroll-disputes.component';

describe('PayrollDisputesComponent', () => {
  const dispute: PayrollDispute = {
    id: 5,
    dailyEarningId: 30,
    staffMemberId: 1,
    staffFullName: 'Ama Koffi',
    netVariable: 4000,
    expectedAmount: 6000,
    reason: 'Collecte oubliée',
    status: 'OPEN',
    createdAt: '2026-12-01T08:00:00',
  };
  let api: any;
  let alert: any;

  function create(): PayrollDisputesComponent {
    const fixture = TestBed.createComponent(PayrollDisputesComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    api = { listDisputes: vi.fn(), resolveDispute: vi.fn() };
    api.listDisputes.mockReturnValue(of([dispute]));
    api.resolveDispute.mockReturnValue(of(dispute));
    alert = { showConfirmation: vi.fn(), showSuccess: vi.fn(), showError: vi.fn() };
    TestBed.configureTestingModule({
      imports: [PayrollDisputesComponent],
      providers: [
        { provide: StaffPayrollApiService, useValue: api },
        { provide: AlertService, useValue: alert },
      ],
    });
  });

  it('loads the open queue and proposes the gap as adjustment', async () => {
    alert.showConfirmation.mockResolvedValue(true);
    const component = create();
    expect(api.listDisputes).toHaveBeenCalledWith('OPEN');

    component.select(dispute);
    expect(component.amount).toBe(2000);
    await component.decide(true);

    expect(api.resolveDispute).toHaveBeenCalledWith(5, { approved: true, resolutionNote: '', adjustmentAmount: 2000 });
  });

  it('sends nothing when the decision is not confirmed', async () => {
    alert.showConfirmation.mockResolvedValue(false);
    const component = create();
    component.select(dispute);
    await component.decide(false);
    expect(api.resolveDispute).not.toHaveBeenCalled();
  });
});
