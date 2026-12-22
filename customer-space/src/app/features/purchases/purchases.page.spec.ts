import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { PurchasesPage } from './purchases.page';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { IonicModule } from '@ionic/angular';
import { RouterTestingModule } from '@angular/router/testing';
import { LayoutService } from '../../shared/layout/layout.service';

describe('PurchasesPage', () => {
  let fixture: ComponentFixture<PurchasesPage>;
  const mockPurchases = [
    { id: '1', reference: 'CRD-1', totalAmount: 100, paidAmount: 50, remainingAmount: 50, status: 'LIVRE', articleCount: 1, paidInstallmentCount: 1, installmentCount: 10 },
    { id: '2', reference: 'CRD-2', totalAmount: 200, paidAmount: 0, remainingAmount: 200, status: 'INITIE', articleCount: 1, paidInstallmentCount: 0, installmentCount: 10 },
  ] as any[];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PurchasesPage, IonicModule.forRoot(), RouterTestingModule],
      providers: [
        {
          provide: CustomerApiService,
          useValue: {
            getPurchases: () => of(mockPurchases),
            getDashboard: () => of({ totalRemainingAmount: 250, nextPaymentAmount: 50, nextPaymentDate: '2026-06-20' }),
            getUnreadNotificationCount: () => of({ count: 0 }),
          },
        },
        { provide: LayoutService, useValue: { isDesktop: () => false, refresh: () => undefined } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(PurchasesPage);
  });

  it('loads and filters purchases', () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.purchases.length).toBe(2);
    fixture.componentInstance.setFilter('LIVRE');
    expect(fixture.componentInstance.filtered.length).toBe(1);
  });

  it('builds a progress label', () => {
    fixture.detectChanges();
    const label = fixture.componentInstance.progressLabel(mockPurchases[0]);
    expect(label).toContain('50% remboursé');
    expect(label).toContain('Restant');
  });

  it('shows the dashboard remaining amount as the credit still due', () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.remainingTotal()).toBe(250);
  });

  it('sums listed remaining amounts when the dashboard remaining is unavailable', () => {
    fixture.componentInstance.dashboard = null;
    fixture.componentInstance.purchases = [
      { ...mockPurchases[0], remainingAmount: 40 },
      { ...mockPurchases[1], remainingAmount: 60 },
    ];
    expect(fixture.componentInstance.remainingTotal()).toBe(100);
  });
});
