import { Component, computed, inject, input, output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import {
  CustomerDashboard,
  CustomerTontineContributionSummary,
} from '../../../shared/models/customer.model';
import { CompanyPackCard, CompanyPackSlide, CustomerCompanyPackService } from '../../../shared/services/customer-company-pack.service';

@Component({
  selector: 'app-home-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule],
  templateUrl: './home-desktop.component.html',
  styleUrls: ['./home-desktop.component.scss'],
})
export class HomeDesktopComponent {
  private readonly pack = inject(CustomerCompanyPackService);

  readonly dashboard = input<CustomerDashboard | null>(null);
  readonly tontine = input<CustomerTontineContributionSummary | null>(null);
  readonly isLoading = input(false);
  readonly loadError = input(false);
  readonly canPayNext = input(false);
  readonly paymentQueryParams = input<Record<string, number> | null>(null);
  readonly retry = output<void>();

  readonly slideIndex = signal(0);

  readonly slides = computed(() => this.pack.manifest().heroSlides);
  readonly cards = computed(() => this.pack.manifest().marketingCards);

  currentSlide(): CompanyPackSlide | null {
    const slides = this.slides();
    if (!slides.length) {
      return null;
    }
    return slides[this.slideIndex() % slides.length];
  }

  offerCards(): CompanyPackCard[] {
    return this.cards();
  }

  selectSlide(index: number): void {
    this.slideIndex.set(index);
  }

  fmt(n: number | undefined): string {
    return (n ?? 0).toLocaleString('fr-FR') + ' FCFA';
  }

  nextDate(): string {
    const raw = this.dashboard()?.nextPaymentDate;
    if (!raw) {
      return '';
    }
    const d = new Date(raw);
    return Number.isNaN(d.getTime())
      ? raw
      : d.toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', year: 'numeric' });
  }
}
