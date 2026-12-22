import { Component, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { Router, RouterModule, ActivatedRoute } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerPurchase, CustomerRecovery } from '../../shared/models/customer.model';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { creditStatusChipClass, creditStatusLabel } from '../../shared/utils/credit-status-label';

/** Page Détail Achat — Type C. */
import { LayoutService } from '../../shared/layout/layout.service';
import { PurchaseDetailDesktopComponent } from './desktop/purchase-detail-desktop.component';
import { IfUnitPriceDirective } from '../../shared/directives/if-unit-price.directive';
import { IfNoUnitPriceDirective } from '../../shared/directives/if-no-unit-price.directive';
@Component({
  selector: 'app-purchase-detail',
  standalone: true,
  imports: [
    PurchaseDetailDesktopComponent, CommonModule, IonicModule, RouterModule, MobileHeaderComponent, IfUnitPriceDirective, IfNoUnitPriceDirective],
  templateUrl: './purchase-detail.page.html',
  styleUrls: ['./purchase-detail.page.scss'],
})
export class PurchaseDetailPage implements OnInit {
  readonly layout = inject(LayoutService);
  purchase: CustomerPurchase | null = null;
  recoveries: CustomerRecovery[] = [];
  isLoading = true;

  constructor(
    private route: ActivatedRoute,
    private api: CustomerApiService,
    private router: Router,
  ) {}

  get progressPercent(): number {
    if (!this.purchase || this.purchase.totalAmount <= 0) return 0;
    return (this.purchase.paidAmount / this.purchase.totalAmount) * 100;
  }

  get statusLabel(): string {
    return creditStatusLabel(this.purchase?.status);
  }

  get statusChipClass(): string {
    return creditStatusChipClass(this.purchase?.status);
  }

  /** Solde restant + mise journalière connue → on peut déclarer une mise. */
  get canPay(): boolean {
    return !!this.purchase
      && this.purchase.remainingAmount > 0
      && this.purchase.dailyPayment > 0;
  }

  get paymentQueryParams(): Record<string, number> {
    if (!this.purchase) return {};
    return {
      amount: this.purchase.dailyPayment,
      installment: Math.max(1, (this.purchase.paidInstallmentCount || 0) + 1),
    };
  }

  installmentCells(): { n: number; status: string }[] {
    const total = this.purchase?.installmentCount || 0;
    return Array.from({ length: total }, (_, i) => {
      const n = i + 1;
      const rec = this.recoveries.find((r) => r.installmentNumber === n)
        ?? this.purchase?.recoveries?.find((r) => r.installmentNumber === n);
      return { n, status: rec?.status || 'RESTANT' };
    });
  }

  payAmount(multiples: number): number {
    if (!this.purchase) return 0;
    return Math.min(this.purchase.dailyPayment * multiples, this.purchase.remainingAmount);
  }

  payQuery(multiples: number): Record<string, number> {
    return {
      amount: this.payAmount(multiples),
      installment: Math.max(1, (this.purchase?.paidInstallmentCount || 0) + 1),
    };
  }

  settleQuery(): Record<string, number> {
    return {
      amount: this.purchase?.remainingAmount || 0,
      installment: Math.max(1, (this.purchase?.paidInstallmentCount || 0) + 1),
    };
  }

  ngOnInit(): void {
    const id = this.route.snapshot.params['id'];
    forkJoin({
      purchase: this.api.getPurchaseById(id),
      recoveries: this.api.getRecoveries(id).pipe(catchError(() => of([] as CustomerRecovery[]))),
    }).subscribe({
      next: ({ purchase, recoveries }) => {
        this.purchase = purchase;
        this.recoveries = recoveries.length ? recoveries : (purchase.recoveries ?? []);
        this.isLoading = false;
      },
      error: () => { this.isLoading = false; },
    });
  }

  goBack(): void {
    void this.router.navigate(['/purchases']);
  }
}
