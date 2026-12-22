import { Component, inject, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { CustomerDashboard } from '../../../shared/models/customer.model';
import { CreditProgressCardComponent } from '../../../shared/components/credit-progress-card/credit-progress-card.component';
import { ElykDesktopPageComponent, ElykKpiCardComponent } from '../../../shared/ui';
import { CompanyPackCard, CompanyPackSlide, CustomerCompanyPackService } from '../../../shared/services/customer-company-pack.service';

@Component({
  selector: 'app-dashboard-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, CreditProgressCardComponent, ElykDesktopPageComponent, ElykKpiCardComponent],
  templateUrl: './dashboard-desktop.component.html',
  styleUrls: ['./dashboard-desktop.component.scss'],
})
export class DashboardDesktopComponent {
  private readonly pack = inject(CustomerCompanyPackService);

  readonly displayName = input('');
  readonly dashboard = input<CustomerDashboard | null>(null);
  readonly isLoading = input(false);
  readonly loadError = input(false);
  readonly canPayNext = input(false);
  readonly paymentQueryParams = input<Record<string, number> | null>(null);
  readonly creditReference = input('');
  readonly formattedNextDate = input('');
  readonly retry = output<void>();
  readonly showAdhesions = input(false);

  fmt(n: number | undefined): string {
    return (n ?? 0).toLocaleString('fr-FR') + ' F';
  }

  promoSlide(): CompanyPackSlide | null {
    return this.pack.manifest().heroSlides[0] ?? null;
  }

  offerCards(): CompanyPackCard[] {
    return this.pack.manifest().marketingCards;
  }

  lastActivityLabel(): string {
    const last = this.dashboard()?.recentActivities?.[0];
    return last?.label || 'Aucune';
  }

  lastActivityHint(): string {
    const last = this.dashboard()?.recentActivities?.[0];
    if (!last?.date) {
      return '';
    }
    return new Date(last.date).toLocaleDateString('fr-FR');
  }
}
