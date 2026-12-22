import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { RouterTestingModule } from '@angular/router/testing';
import { IonicModule } from '@ionic/angular';
import { HomePage } from './home.page';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerDashboard, CustomerTontineContributionSummary } from '../../shared/models/customer.model';

describe('HomePage', () => {
  let fixture: ComponentFixture<HomePage>;
  let api: jasmine.SpyObj<CustomerApiService>;

  const dashboard = {
    clientId: '1',
    fullName: 'Jean K.',
    activeCreditCount: 1,
    totalCreditAmount: 350_000,
    totalPaidAmount: 120_000,
    totalRemainingAmount: 230_000,
    nextPaymentAmount: 35_000,
    nextPaymentDate: '2026-06-20',
    nextPaymentCreditId: '101',
    nextInstallmentNumber: 3,
    progressPercent: 34,
    recentActivities: [],
    activationStatus: 'ACTIVE',
  } as CustomerDashboard;

  const tontine = {
    memberId: '77',
    sessionYear: 2026,
    deliveryStatus: 'SESSION_INPROGRESS',
    dailyStake: 1000,
    totalContribution: 120_000,
    societyShare: 8_000,
    availableContribution: 112_000,
    validatedMonths: 4,
    currentMonthDays: 10,
    registrationDate: '2026-01-10',
    sessionStartDate: '2026-01-01',
    sessionEndDate: '2026-12-31',
    sessionStatus: 'ACTIVE',
  } as CustomerTontineContributionSummary;

  beforeEach(async () => {
    api = jasmine.createSpyObj('CustomerApiService', ['getDashboard', 'getTontineContributions', 'getUnreadNotificationCount']);
    api.getUnreadNotificationCount.and.returnValue(of({ count: 0 }));
    api.getDashboard.and.returnValue(of(dashboard));
    api.getTontineContributions.and.returnValue(of([tontine]));

    await TestBed.configureTestingModule({
      imports: [HomePage, RouterTestingModule, IonicModule.forRoot()],
      providers: [
        { provide: CustomerApiService, useValue: api },
        { provide: LayoutService, useValue: { isDesktop: () => true, refresh: () => undefined } },
        CustomerSessionService,
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(HomePage);
  });

  it('loads dashboard and tontine amounts from the API', () => {
    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();
    expect(fixture.componentInstance.dashboard?.totalRemainingAmount).toBe(230_000);
    expect(fixture.componentInstance.tontine?.totalContribution).toBe(120_000);
    expect(fixture.componentInstance.canPayNext).toBeTrue();
  });

  it('hides pay when the next credit id is missing', () => {
    api.getDashboard.and.returnValue(of({
      ...dashboard,
      nextPaymentCreditId: undefined,
      nextInstallmentNumber: 0,
    }));
    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();
    expect(fixture.componentInstance.canPayNext).toBeFalse();
    expect(fixture.componentInstance.paymentQueryParams).toBeNull();
  });

  it('sets loadError when the home payload fails', () => {
    api.getDashboard.and.returnValue(throwError(() => new Error('fail')));
    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();
    expect(fixture.componentInstance.loadError).toBeTrue();
  });

  it('keeps the dashboard when tontine contributions fail', () => {
    api.getTontineContributions.and.returnValue(throwError(() => new Error('fail')));
    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();
    expect(fixture.componentInstance.loadError).toBeFalse();
    expect(fixture.componentInstance.dashboard?.totalRemainingAmount).toBe(230_000);
    expect(fixture.componentInstance.tontine).toBeNull();
  });
});
