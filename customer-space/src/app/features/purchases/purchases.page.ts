import { Component, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { RouterModule } from '@angular/router';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerDashboard, CustomerPurchase, OrderStatus } from '../../shared/models/customer.model';
import { CustomerTabBarComponent } from '../../shared/layout/customer-tab-bar/customer-tab-bar.component';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { creditStatusChipClass, creditStatusLabel } from '../../shared/utils/credit-status-label';

type StatusFilter = 'ALL' | OrderStatus;

/** Page Historique Achats — Type C. */
import { LayoutService } from '../../shared/layout/layout.service';
import { PurchasesDesktopComponent } from './desktop/purchases-desktop.component';
@Component({
  selector: 'app-purchases',
  standalone: true,
  imports: [
    PurchasesDesktopComponent,CommonModule, IonicModule, RouterModule, CustomerTabBarComponent, MobileHeaderComponent],
  templateUrl: './purchases.page.html',
  styleUrls: ['./purchases.page.scss'],
})
export class PurchasesPage implements OnInit {
  readonly layout = inject(LayoutService);
  purchases: CustomerPurchase[] = [];
  filtered: CustomerPurchase[] = [];
  dashboard: CustomerDashboard | null = null;
  isLoading = true;
  statusFilter: StatusFilter = 'ALL';

  readonly filters: { value: StatusFilter; label: string }[] = [
    { value: 'ALL', label: 'Tous' },
    { value: 'INPROGRESS', label: 'En cours' },
    { value: 'LIVRE', label: 'Terminés' },
    { value: 'INITIE', label: 'Initiés' },
  ];

  constructor(private api: CustomerApiService) {}

  ngOnInit(): void {
    this.api.getPurchases().subscribe({
      next: (d) => {
        this.purchases = d;
        this.applyFilter();
        this.isLoading = false;
      },
      error: () => { this.isLoading = false; },
    });
    this.api.getDashboard().subscribe({
      next: (dashboard) => { this.dashboard = dashboard; },
      error: () => { this.dashboard = null; },
    });
  }

  remainingTotal(): number {
    if (this.dashboard) {
      return Math.max(0, this.dashboard.totalRemainingAmount || 0);
    }
    return this.purchases.reduce((sum, p) => sum + Math.max(0, p.remainingAmount || 0), 0);
  }

  setFilter(value: StatusFilter): void {
    this.statusFilter = value;
    this.applyFilter();
  }

  statusLabel(s: string): string {
    return creditStatusLabel(s);
  }

  statusChipClass(s: string): string {
    return creditStatusChipClass(s);
  }

  progressPercent(p: CustomerPurchase): number {
    return p.totalAmount > 0 ? (p.paidAmount / p.totalAmount) * 100 : 0;
  }

  progressLabel(p: CustomerPurchase): string {
    const pct = Math.round(this.progressPercent(p));
    return `${pct}% remboursé · Restant ${p.remainingAmount.toLocaleString('fr-FR')} FCFA`;
  }

  private applyFilter(): void {
    this.filtered = this.statusFilter === 'ALL'
      ? this.purchases
      : this.purchases.filter((p) => p.status === this.statusFilter);
  }
}
