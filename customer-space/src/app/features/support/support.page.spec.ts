import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SupportPage } from './support.page';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';
import { CustomerCompanyPackService } from '../../shared/services/customer-company-pack.service';
import { signal } from '@angular/core';
import { RouterTestingModule } from '@angular/router/testing';
import { IonicModule } from '@ionic/angular';

describe('SupportPage', () => {
  let fixture: ComponentFixture<SupportPage>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SupportPage, RouterTestingModule, IonicModule.forRoot()],
      providers: [
        { provide: LayoutService, useValue: { isDesktop: () => true, refresh: () => undefined } },
        {
          provide: CustomerBrandingService,
          useValue: {
            displayName: () => 'Entreprise',
            supportPhone: () => '+228 90 00 00 00',
            supportEmail: () => 'aide@example.com',
            address: () => 'Lomé',
          },
        },
        {
          provide: CustomerCompanyPackService,
          useValue: { manifest: signal({ slug: null, supportHours: 'Lun - Sam', heroSlides: [], marketingCards: [] }) },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(SupportPage);
    fixture.detectChanges();
  });

  it('builds a mailto link from the typed message', () => {
    fixture.componentInstance.subject = 'Question sur un achat à crédit';
    fixture.componentInstance.message = 'Besoin d aide';
    expect(fixture.componentInstance.mailtoHref()).toContain('mailto:aide@example.com');
    expect(fixture.componentInstance.mailtoHref()).toContain('Besoin');
  });

  it('shows branding contact details on desktop', () => {
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[data-testid="e2e-support-desktop"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-support-phone"]')?.textContent).toContain('+228 90 00 00 00');
  });
});
