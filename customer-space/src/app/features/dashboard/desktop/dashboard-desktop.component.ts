import { Component, OnInit, inject, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import {
  CustomerDashboard,
  CustomerTontineContributionSummary,
} from '../../../shared/models/customer.model';
import { ElykDesktopPageComponent, ElykKpiCardComponent } from '../../../shared/ui';
import { CompanyPackSlide, CustomerCompanyPackService } from '../../../shared/services/customer-company-pack.service';
import { CustomerApiService } from '../../../shared/services/customer-api.service';

@Component({
  selector: 'app-dashboard-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, ElykDesktopPageComponent, ElykKpiCardComponent],
  templateUrl: './dashboard-desktop.component.html',
  styleUrls: ['./dashboard-desktop.component.scss'],
})
export class DashboardDesktopComponent implements OnInit {
  private readonly pack = inject(CustomerCompanyPackService);
  private readonly api = inject(CustomerApiService);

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

  tontine: CustomerTontineContributionSummary | null = null;

  ngOnInit(): void {
    this.api.getTontineContributions().subscribe({
      next: (items) => {
        this.tontine = items[0] ?? null;
      },
      error: () => {
        this.tontine = null;
      },
    });
  }

  fmt(n: number | undefined): string {
    return (n ?? 0).toLocaleString('fr-FR') + ' FCFA';
  }

  promoSlide(): CompanyPackSlide | null {
    return this.pack.manifest().heroSlides[0] ?? null;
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

  purchaseHint(): string {
    const remaining = this.dashboard()?.totalRemainingAmount ?? 0;
    return `Reste : ${remaining.toLocaleString('fr-FR')} FCFA`;
  }

  tontineHint(): string {
    if (!this.tontine) {
      return 'Aucune cotisation';
    }
    return `Solde net : ${this.tontine.availableContribution.toLocaleString('fr-FR')} FCFA`;
  }

  activityType(type: string): string {
    if (type === 'RECOVERY') return 'Paiement';
    if (type === 'DELIVERY') return 'Livraison';
    return 'Commande';
  }
}
