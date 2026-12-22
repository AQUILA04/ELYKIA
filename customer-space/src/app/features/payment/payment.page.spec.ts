import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { of } from 'rxjs';
import { ActivatedRoute } from '@angular/router';
import { PaymentPage } from './payment.page';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerNotificationInboxService } from '../../shared/services/customer-notification-inbox.service';
import { IonicModule } from '@ionic/angular';
import { RouterTestingModule } from '@angular/router/testing';

describe('PaymentPage', () => {
  let fixture: ComponentFixture<PaymentPage>;
  let api: jasmine.SpyObj<CustomerApiService>;

  beforeEach(async () => {
    api = jasmine.createSpyObj('CustomerApiService', [
      'submitMobileMoneyPayment',
      'getMobileMoneyRecipients',
      'getPaymentCollectionOptions',
    ]);
    api.getPaymentCollectionOptions.and.returnValue(of({ mode: 'MANUAL', networks: [] }));
    api.submitMobileMoneyPayment.and.returnValue(of({ id: '1' } as any));
    api.getMobileMoneyRecipients.and.returnValue(of({
      collector: 'COM001',
      collectorName: 'Jean Commercial',
      mixxNumber: '90123456',
      moovNumber: '97654321',
      mixxUsesGlobalDefault: false,
      moovUsesGlobalDefault: true,
    }));

    await TestBed.configureTestingModule({
      imports: [PaymentPage, ReactiveFormsModule, IonicModule.forRoot(), RouterTestingModule],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              params: { id: '101' },
              queryParamMap: { get: (k: string) => (k === 'amount' ? '35000' : '3') },
            },
          },
        },
        { provide: CustomerApiService, useValue: api },
        { provide: CustomerNotificationInboxService, useValue: { unreadCount$: of(0) } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(PaymentPage);
  });

  it('prefills amount from query params', () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.expectedAmount).toBe(35000);
    expect(fixture.componentInstance.form.value.mobileMoneyAmount).toBe(35000);
  });

  it('loads mobile money recipient numbers', async () => {
    fixture.detectChanges();
    await fixture.whenStable();
    expect(api.getMobileMoneyRecipients).toHaveBeenCalledWith('101');
    expect(fixture.componentInstance.recipients?.mixxNumber).toBe('90123456');
  });

  it('submits mobile money payment', async () => {
    fixture.detectChanges();
    fixture.componentInstance.form.patchValue({
      mobileMoneyPhone: '90123456',
      mobileMoneyAmount: 35000,
      mobileMoneyReference: 'TXN-123',
      paymentProofId: 42,
    });
    await fixture.componentInstance.submit();
    expect(api.submitMobileMoneyPayment).toHaveBeenCalled();
    expect(fixture.componentInstance.isSubmitted).toBeTrue();
  });

  it('requires payment proof before submit', () => {
    fixture.detectChanges();
    fixture.componentInstance.form.patchValue({
      mobileMoneyPhone: '90123456',
      mobileMoneyAmount: 35000,
      mobileMoneyReference: 'TXN-123',
      paymentProofId: null,
    });
    expect(fixture.componentInstance.form.invalid).toBeTrue();
  });
});
