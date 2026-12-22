import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { ViewWillEnter } from '@ionic/angular';
import { forkJoin } from 'rxjs';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import {
  CustomerDashboard,
  CustomerTontineContributionSummary,
} from '../../shared/models/customer.model';
import { HomeDesktopComponent } from './desktop/home-desktop.component';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [CommonModule, HomeDesktopComponent],
  templateUrl: './home.page.html',
})
export class HomePage implements ViewWillEnter {
  readonly layout = inject(LayoutService);
  private readonly api = inject(CustomerApiService);
  private readonly session = inject(CustomerSessionService);
  private readonly router = inject(Router);

  dashboard: CustomerDashboard | null = null;
  tontine: CustomerTontineContributionSummary | null = null;
  isLoading = true;
  loadError = false;
  canPayNext = false;
  paymentQueryParams: Record<string, number> | null = null;

  ionViewWillEnter(): void {
    if (!this.layout.isDesktop()) {
      void this.router.navigate(['/dashboard'], { replaceUrl: true });
      return;
    }
    this.load();
  }

  load(): void {
    this.isLoading = true;
    this.loadError = false;
    forkJoin({
      dashboard: this.api.getDashboard(),
      tontines: this.api.getTontineContributions(),
    }).subscribe({
      next: ({ dashboard, tontines }) => {
        this.dashboard = dashboard;
        this.tontine = tontines[0] ?? null;
        this.session.updateActivationStatus(dashboard.activationStatus);
        this.applyPaymentState(dashboard);
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        this.loadError = true;
      },
    });
  }

  private applyPaymentState(dashboard: CustomerDashboard): void {
    const canPay = !!(
      dashboard.nextPaymentCreditId
      && dashboard.nextPaymentAmount > 0
      && (dashboard.nextInstallmentNumber ?? 0) > 0
    );
    this.canPayNext = canPay;
    this.paymentQueryParams = canPay
      ? {
          amount: dashboard.nextPaymentAmount,
          installment: dashboard.nextInstallmentNumber ?? 0,
        }
      : null;
  }
}
