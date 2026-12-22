import { Component, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { CustomerPurchase } from '../../../shared/models/customer.model';
import { ElykDesktopPageComponent, ElykKpiCardComponent } from '../../../shared/ui';

@Component({
  selector: 'app-purchases-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, ElykDesktopPageComponent, ElykKpiCardComponent],
  templateUrl: './purchases-desktop.component.html',
  styleUrls: ['./purchases-desktop.component.scss'],
})
export class PurchasesDesktopComponent {
  readonly filtered = input<CustomerPurchase[]>([]);
  readonly isLoading = input(false);
  readonly statusFilter = input('ALL');
  readonly filters = input<{ value: string; label: string }[]>([]);
  readonly remainingTotal = input(0);
  readonly nextPaymentDate = input('');
  readonly nextPaymentAmount = input(0);
  readonly nextPaymentCreditId = input('');
  readonly nextInstallmentNumber = input(0);
  readonly setFilter = output<any>();
  readonly statusLabel = input<(s: string) => string>((s) => s);
  readonly statusChipClass = input<(s: string) => string>(() => '');
  readonly progressPercent = input<(p: CustomerPurchase) => number>(() => 0);

  fmt(n: number): string {
    return n.toLocaleString('fr-FR') + ' FCFA';
  }

  nextDateLabel(): string {
    const raw = this.nextPaymentDate();
    if (!raw) {
      return '—';
    }
    const d = new Date(raw);
    return Number.isNaN(d.getTime())
      ? raw
      : d.toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', year: 'numeric' });
  }

  canPay(p: CustomerPurchase): boolean {
    return p.remainingAmount > 0 && p.dailyPayment > 0;
  }

  payLink(p: CustomerPurchase): string[] {
    return ['/payment', p.id];
  }

  payQuery(p: CustomerPurchase): Record<string, number> | null {
    if (this.nextPaymentCreditId() === p.id && this.nextInstallmentNumber() > 0) {
      return {
        amount: this.nextPaymentAmount(),
        installment: this.nextInstallmentNumber(),
      };
    }
    if (p.dailyPayment > 0) {
      return {
        amount: p.dailyPayment,
        installment: Math.max(1, (p.paidInstallmentCount || 0) + 1),
      };
    }
    return null;
  }

  purchaseTitle(p: CustomerPurchase): string {
    const names = (p.items || []).map((item) => item.articleName).filter(Boolean);
    if (names.length) {
      return names.join(', ');
    }
    const count = p.articleCount || 0;
    return `${count} article${count > 1 ? 's' : ''}`;
  }
}
