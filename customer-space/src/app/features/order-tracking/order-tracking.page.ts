import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { IonicModule, ViewWillEnter } from '@ionic/angular';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerOrder } from '../../shared/models/customer.model';
import { LayoutService } from '../../shared/layout/layout.service';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { ElykDesktopPageComponent } from '../../shared/ui';
import { IfUnitPriceDirective } from '../../shared/directives/if-unit-price.directive';
import { orderStatusText } from '../../shared/utils/order-status';
import { refusalMessage } from '../../shared/utils/refusal-message';

/** Suivi d'une commande : où elle en est, ce qu'elle contient. */
@Component({
  selector: 'app-order-tracking',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, MobileHeaderComponent, ElykDesktopPageComponent, IfUnitPriceDirective],
  templateUrl: './order-tracking.page.html',
  styleUrls: ['../orders/orders.scss'],
})
export class OrderTrackingPage implements ViewWillEnter {
  readonly layout = inject(LayoutService);
  private readonly api = inject(CustomerApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly status = orderStatusText;
  order: CustomerOrder | null = null;
  isLoading = true;
  errorMessage = '';

  ionViewWillEnter(): void {
    this.load();
  }

  load(): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.api.getOrder(this.route.snapshot.paramMap.get('id') ?? '').subscribe({
      next: (order) => {
        this.order = order;
        this.isLoading = false;
      },
      error: (error: unknown) => {
        this.errorMessage = refusalMessage(error) || 'Impossible de charger la commande. Vérifiez votre connexion.';
        this.isLoading = false;
      },
    });
  }

  goBack(): void {
    void this.router.navigate(['/orders']);
  }
}
