import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CartPage } from './cart.page';
import { CartService } from '../../shared/services/cart.service';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { FeatureFlagService } from '../../shared/services/feature-flag.service';
import { IonicModule } from '@ionic/angular';
import { Router } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';

describe('CartPage', () => {
  let fixture: ComponentFixture<CartPage>;
  let cart: CartService;
  const article = { id: 'art-1', name: 'TV', category: 'X', creditSalePrice: 10000, available: true };

  beforeEach(async () => {
    sessionStorage.clear();
    await TestBed.configureTestingModule({
      imports: [CartPage, IonicModule.forRoot(), RouterTestingModule],
      providers: [
        CartService,
        {
          provide: CustomerApiService,
          useValue: {
            submitOrder: () => of({ reference: 'CMD-1', totalAmount: 10000 }),
            getAdhesions: () => of({ adhesions: [], submissions: [] }),
            getDashboard: () => of({ activationStatus: 'ACTIVE' }),
            getSubstitutes: () => of([]),
          },
        },
        {
          provide: FeatureFlagService,
          useValue: { isFeatureEnabled: () => false },
        },
      ],
    }).compileComponents();
    cart = TestBed.inject(CartService);
    cart.add(article);
    fixture = TestBed.createComponent(CartPage);
  });

  afterEach(() => sessionStorage.clear());

  it('shows cart lines and submits order', async () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.lines.length).toBe(1);
    const router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.returnValue(Promise.resolve(true));
    await fixture.componentInstance.submitOrder();
    expect(router.navigate).toHaveBeenCalled();
    expect(cart.totalItems).toBe(0);
  });

  it('keeps a single personal credit when multi-adhesion is off', () => {
    fixture.componentInstance.adhesions = [
      { adhesionType: 'PERSONAL', status: 'ACTIVE', creditCeiling: 35000 } as never,
      { adhesionType: 'BUSINESS', status: 'ACTIVE', creditCeiling: 12000 } as never,
    ];
    expect(fixture.componentInstance.purposeChoices.length).toBe(0);
  });

  it('removes a line and clears the cart', () => {
    fixture.detectChanges();
    const line = fixture.componentInstance.lines[0];
    fixture.componentInstance.removeLine(line);
    expect(cart.totalItems).toBe(0);
    cart.add(article);
    fixture.componentInstance.clearCart();
    expect(cart.totalItems).toBe(0);
  });

  it('blocks order submission when customer dossier requires renewal (DORMANT)', async () => {
    const session = TestBed.inject(CustomerSessionService);
    spyOnProperty(session, 'requiresRenewal', 'get').and.returnValue(true);
    const api = TestBed.inject(CustomerApiService);
    const submitSpy = spyOn(api, 'submitOrder');
    fixture.detectChanges();
    expect(fixture.componentInstance.isRenewalRequired).toBeTrue();
    await fixture.componentInstance.submitOrder();
    expect(submitSpy).not.toHaveBeenCalled();
    expect(fixture.componentInstance.error).toContain('2027');
  });
});
