import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthDesktopComponent } from './auth-desktop.component';
import { CustomerShowcaseService } from '../../../shared/services/customer-showcase.service';
import { CustomerCompanyPackService } from '../../../shared/services/customer-company-pack.service';
import { signal } from '@angular/core';

describe('AuthDesktopComponent', () => {
  let fixture: ComponentFixture<AuthDesktopComponent>;

  const phoneForm = new FormGroup({
    phone: new FormControl('', Validators.required),
  });
  const emptyForm = new FormGroup({});

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AuthDesktopComponent],
      providers: [
        provideRouter([]),
        {
          provide: CustomerShowcaseService,
          useValue: { listPublishedPacks: () => of([]) },
        },
        {
          provide: CustomerCompanyPackService,
          useValue: {
            manifest: signal({
              slug: 'amenouveve-yaveh',
              supportHours: 'Lomé · Togo',
              heroSlides: [{ title: 'Vivres', text: 'Lots', image: null }],
              marketingCards: [{ title: 'Nos Vivres', subtitle: 'Qualité', image: null }],
            }).asReadonly(),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AuthDesktopComponent);
    fixture.componentRef.setInput('step', 'phone');
    fixture.componentRef.setInput('title', 'Bienvenue');
    fixture.componentRef.setInput('subtitle', 'Saisissez votre numéro');
    fixture.componentRef.setInput('phoneForm', phoneForm);
    fixture.componentRef.setInput('pinForm', emptyForm);
    fixture.componentRef.setInput('otpForm', emptyForm);
    fixture.componentRef.setInput('setupPinForm', emptyForm);
    fixture.componentRef.setInput('registerForm', emptyForm);
    fixture.componentRef.setInput('registerPinForm', emptyForm);
    fixture.detectChanges();
  });

  it('renders the showcase carousel, marketing cards and phone field', () => {
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[data-testid="e2e-auth-desktop"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-auth-carousel"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-auth-packs"]')?.textContent).toContain('Nos Vivres');
    expect(el.querySelector('[data-testid="e2e-auth-phone-input"]')).toBeTruthy();
    expect(el.textContent).toContain('+228');
    expect(el.textContent).toContain('Espace Client');
    expect(el.querySelector('[data-testid="e2e-auth-help"]')).toBeTruthy();
    expect(el.querySelector('.auth-carousel__copy h1')?.textContent).toContain('Vivres');
  });

  it('replaces marketing cards with published packs', () => {
    const showcase = TestBed.inject(CustomerShowcaseService) as { listPublishedPacks: () => unknown };
    spyOn(showcase, 'listPublishedPacks').and.returnValue(of([{ id: 7, name: 'Pack Prestige', description: 'Premium' }]));
    fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Pack Prestige');
  });
});
