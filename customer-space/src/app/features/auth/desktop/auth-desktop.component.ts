import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { IonicModule } from '@ionic/angular';
import { AuthStep, CustomerLocality } from '../../../shared/models/customer-auth.model';
import { ElykLocalityPickerComponent, ElykOutlinedFieldComponent, LegalLinksComponent } from '../../../shared/ui';
import { CustomerBrandingService } from '../../../shared/services/customer-branding.service';
import { CustomerCompanyPackService, CompanyPackCard, CompanyPackSlide } from '../../../shared/services/customer-company-pack.service';
import { CustomerShowcasePack, CustomerShowcaseService } from '../../../shared/services/customer-showcase.service';
import { AuthRegisterConsentComponent } from '../auth-register-consent.component';

@Component({
  selector: 'app-auth-desktop',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    IonicModule,
    ElykOutlinedFieldComponent,
    ElykLocalityPickerComponent,
    AuthRegisterConsentComponent,
    LegalLinksComponent,
  ],
  templateUrl: './auth-desktop.component.html',
  styleUrls: ['./auth-desktop.component.scss'],
})
export class AuthDesktopComponent implements OnInit {
  readonly branding = inject(CustomerBrandingService);
  private readonly pack = inject(CustomerCompanyPackService);
  private readonly showcase = inject(CustomerShowcaseService);

  brandLogoFailed = false;
  readonly slideIndex = signal(0);
  readonly selectedPackIndex = signal(0);
  readonly showcaseCards = signal<CompanyPackCard[]>([]);
  readonly year = new Date().getFullYear();

  readonly step = input.required<AuthStep>();
  readonly title = input.required<string>();
  readonly subtitle = input.required<string>();
  readonly error = input('');
  readonly appUnavailable = input(false);
  readonly appUnavailableMessage = input('');
  readonly isLoading = input(false);
  readonly appVersion = input('');
  readonly profilPhotoDataUrl = input('');
  readonly dateOfBirthError = input('');
  readonly phoneError = input('');
  readonly otpReference = input('');
  readonly resendCountdown = input(0);
  readonly resendLabel = input('Renvoyer le code');
  readonly canResendOtp = input(false);
  readonly phoneHint = input('');
  readonly localities = input<CustomerLocality[]>([]);
  readonly localitiesLoading = input(false);
  readonly localitiesError = input('');
  readonly termsAccepted = input(false);
  readonly termsOpen = input(false);

  readonly phoneForm = input.required<FormGroup>();
  readonly pinForm = input.required<FormGroup>();
  readonly otpForm = input.required<FormGroup>();
  readonly setupPinForm = input.required<FormGroup>();
  readonly registerForm = input.required<FormGroup>();
  readonly registerPinForm = input.required<FormGroup>();

  readonly submitPhone = output<void>();
  readonly submitPin = output<void>();
  readonly forgotPin = output<void>();
  readonly submitOtp = output<void>();
  readonly resendOtp = output<void>();
  readonly submitSetupPin = output<void>();
  readonly submitResetPin = output<void>();
  readonly submitRegisterForm = output<void>();
  readonly submitRegisterPin = output<void>();
  readonly profilPhotoSelected = output<Event>();
  readonly dateOfBirthChanged = output<void>();
  readonly retryLocalities = output<void>();
  readonly localityCustomChange = output<boolean>();
  readonly back = output<void>();
  readonly termsAcceptedChange = output<boolean>();
  readonly termsOpenChange = output<boolean>();
  readonly continueRegistration = output<void>();

  ngOnInit(): void {
    this.showcaseCards.set(this.pack.manifest().marketingCards);
    this.showcase.listPublishedPacks().subscribe((packs) => {
      if (packs.length > 0) {
        this.showcaseCards.set(this.toCards(packs));
      }
    });
  }

  slides(): CompanyPackSlide[] {
    return this.pack.manifest().heroSlides;
  }

  currentSlide(): CompanyPackSlide | null {
    const slides = this.slides();
    if (slides.length === 0) {
      return null;
    }
    return slides[this.slideIndex() % slides.length];
  }

  supportHours(): string | null {
    return this.pack.manifest().supportHours;
  }

  prevSlide(): void {
    const total = this.slides().length;
    if (total === 0) {
      return;
    }
    this.slideIndex.set((this.slideIndex() - 1 + total) % total);
  }

  nextSlide(): void {
    const total = this.slides().length;
    if (total === 0) {
      return;
    }
    this.slideIndex.set((this.slideIndex() + 1) % total);
  }

  goToSlide(index: number): void {
    this.slideIndex.set(index);
  }

  selectPack(index: number): void {
    this.selectedPackIndex.set(index);
  }

  brandInitial(): string {
    const name = this.branding.displayName() || this.branding.shortName();
    return (name.trim().charAt(0) || 'E').toUpperCase();
  }

  websiteHref(): string | null {
    const website = this.branding.websiteUrl();
    if (!website) {
      return null;
    }
    return /^https?:\/\//i.test(website) ? website : `https://${website}`;
  }

  private toCards(packs: CustomerShowcasePack[]): CompanyPackCard[] {
    const fallback = this.pack.manifest().marketingCards;
    return packs.map((pack, index) => ({
      title: pack.name,
      subtitle: pack.description?.trim() || fallback[index]?.subtitle || 'Pack tontine',
      image: pack.imageUrl || fallback[index]?.image || fallback[0]?.image || null,
    }));
  }
}
