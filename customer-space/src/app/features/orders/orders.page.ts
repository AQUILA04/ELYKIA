import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterModule } from '@angular/router';
import { IonicModule, ViewWillEnter } from '@ionic/angular';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerOrder } from '../../shared/models/customer.model';
import { LayoutService } from '../../shared/layout/layout.service';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { CustomerTabBarComponent } from '../../shared/layout/customer-tab-bar/customer-tab-bar.component';
import { ElykDesktopPageComponent } from '../../shared/ui';
import { orderStatusText } from '../../shared/utils/order-status';
import { refusalMessage } from '../../shared/utils/refusal-message';

/** Les commandes du client, de l'envoi jusqu'à la livraison. */
@Component({
  selector: 'app-orders',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, MobileHeaderComponent, CustomerTabBarComponent, ElykDesktopPageComponent],
  templateUrl: './orders.page.html',
  styleUrls: ['./orders.scss'],
})
export class OrdersPage implements ViewWillEnter {
  readonly layout = inject(LayoutService);
  private readonly api = inject(CustomerApiService);
  private readonly router = inject(Router);

  readonly status = orderStatusText;
  orders: CustomerOrder[] = [];
  isLoading = true;
  errorMessage = '';

  /** Le statut change côté agence : relu à chaque entrée sur la page. */
  ionViewWillEnter(): void {
    this.load();
  }

  goBack(): void {
    void this.router.navigate(['/purchases']);
  }

  load(): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.api.getOrders().subscribe({
      next: (orders) => {
        this.orders = orders;
        this.isLoading = false;
      },
      error: (error: unknown) => {
        this.errorMessage = refusalMessage(error) || 'Impossible de charger vos commandes. Vérifiez votre connexion.';
        this.isLoading = false;
      },
    });
  }
}
