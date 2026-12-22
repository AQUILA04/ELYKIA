import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SupportPage } from './support.page';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';
import { CustomerCompanyPackService } from '../../shared/services/customer-company-pack.service';
import { signal } from '@angular/core';
import { RouterTestingModule } from '@angular/router/testing';
import { IonicModule } from '@ionic/angular';
import { of } from 'rxjs';
import { CustomerApiService } from '../../shared/services/customer-api.service';

describe('SupportPage', () => {
  let fixture: ComponentFixture<SupportPage>;

  const branding = {
    displayName: () => 'Entreprise',
    shortName: () => 'Entreprise',
    customLogoUrl: () => null,
    supportPhone: () => '+228 90 00 00 00',
    supportEmail: () => 'aide@example.com',
    address: () => 'Lomé',
  };

  async function setup(isDesktop: boolean): Promise<void> {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [SupportPage, RouterTestingModule, IonicModule.forRoot()],
      providers: [
        { provide: LayoutService, useValue: { isDesktop: () => isDesktop, refresh: () => undefined } },
        { provide: CustomerBrandingService, useValue: branding },
        {
          provide: CustomerCompanyPackService,
          useValue: { manifest: signal({ slug: null, supportHours: 'Lun - Sam', heroSlides: [], marketingCards: [] }) },
        },
        {
          provide: CustomerApiService,
          useValue: { getUnreadNotificationCount: () => of({ count: 0 }) },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(SupportPage);
    fixture.detectChanges();
  }

  it('builds a mailto link from the typed message', async () => {
    await setup(true);
    fixture.componentInstance.subject = 'Question sur un achat à crédit';
    fixture.componentInstance.message = 'Besoin d aide';
    expect(fixture.componentInstance.mailtoHref()).toContain('mailto:aide@example.com');
    expect(fixture.componentInstance.mailtoHref()).toContain('Besoin');
  });

  it('shows branding contact details on desktop', async () => {
    await setup(true);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[data-testid="e2e-support-desktop"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-support-phone"]')?.textContent).toContain('+228 90 00 00 00');
    expect(el.querySelector('[data-testid="e2e-support-faq"]')?.textContent).toContain('Questions fréquentes');
    expect(el.querySelector('[data-testid="e2e-support-send"]')?.textContent).toContain('Envoyer la demande');
  });

  it('shows the mockup contact stack on mobile', async () => {
    await setup(false);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[data-testid="e2e-support-page"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-support-phone-mobile"]')?.textContent).toContain('Service Client Direct');
    expect(el.querySelector('[data-testid="e2e-support-agency-mobile"]')?.textContent).toContain('Agence · Lomé');
    expect(el.querySelector('[data-testid="e2e-support-agency-mobile"]')?.textContent).toContain('Retrait des lots');
    expect(el.querySelector('[data-testid="e2e-support-faq-mobile"]')).toBeTruthy();
    expect(el.querySelector('[data-testid="e2e-support-send-mobile"]')?.textContent).toContain('Envoyer la demande');
  });
});
