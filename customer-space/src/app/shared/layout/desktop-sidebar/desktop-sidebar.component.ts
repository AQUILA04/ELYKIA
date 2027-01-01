import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { CommonModule } from '@angular/common';
import { Subscription, filter } from 'rxjs';
import { CartService } from '../../services/cart.service';
import { CustomerSessionService } from '../../services/customer-session.service';
import { CustomerNotificationInboxService } from '../../services/customer-notification-inbox.service';
import { FeatureFlagService, FeatureFlags } from '../../services/feature-flag.service';
import { CustomerBrandingService } from '../../services/customer-branding.service';

interface NavItem {
  label: string;
  path: string;
  icon: string;
  testId: string;
  badge?: 'cart' | 'notifications';
}

@Component({
  selector: 'app-desktop-sidebar',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule],
  templateUrl: './desktop-sidebar.component.html',
  styleUrls: ['./desktop-sidebar.component.scss'],
})
export class DesktopSidebarComponent implements OnInit, OnDestroy {
  private readonly router = inject(Router);
  private readonly sessionService = inject(CustomerSessionService);
  private readonly cartService = inject(CartService);
  private readonly notificationInbox = inject(CustomerNotificationInboxService);
  private readonly featureFlags = inject(FeatureFlagService);
  readonly branding = inject(CustomerBrandingService);

  brandLogoFailed = false;
  readonly cartCount = signal(0);
  readonly unreadCount = signal(0);
  readonly activePath = signal('');

  private readonly allNavItems: NavItem[] = [
    { label: 'Accueil', path: '/home', icon: 'home-outline', testId: 'e2e-nav-home' },
    { label: 'Tableau de bord', path: '/dashboard', icon: 'grid-outline', testId: 'e2e-nav-dashboard' },
    { label: 'Tontine', path: '/tontines', icon: 'albums-outline', testId: 'e2e-nav-tontines' },
    { label: 'Mes commandes', path: '/orders', icon: 'receipt-outline', testId: 'e2e-nav-orders' },
    { label: 'Mes achats à crédit', path: '/purchases', icon: 'cart-outline', testId: 'e2e-nav-purchases' },
    { label: 'Catalogue & Commander', path: '/catalog', icon: 'bag-add-outline', testId: 'e2e-nav-catalog' },
    { label: 'Panier', path: '/cart', icon: 'basket-outline', testId: 'e2e-nav-cart', badge: 'cart' },
    { label: 'Adhésions', path: '/adhesions', icon: 'card-outline', testId: 'e2e-nav-adhesions' },
    { label: 'Mon profil', path: '/profile', icon: 'person-outline', testId: 'e2e-nav-profile' },
    { label: 'Aide & Support', path: '/support', icon: 'headset-outline', testId: 'e2e-nav-support' },
  ];

  private subs = new Subscription();

  get navItems(): NavItem[] {
    if (this.featureFlags.isFeatureEnabled(FeatureFlags.DualCreditAuthorization)) {
      return this.allNavItems;
    }
    return this.allNavItems.filter((item) => item.path !== '/adhesions');
  }

  ngOnInit(): void {
    this.activePath.set(this.router.url);
    this.cartCount.set(this.cartService.totalItems);

    this.subs.add(
      this.cartService.cart$.subscribe(() => this.cartCount.set(this.cartService.totalItems)),
    );
    this.subs.add(
      this.notificationInbox.unreadCount$.subscribe((count) => this.unreadCount.set(count)),
    );
    this.subs.add(
      this.router.events
        .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
        .subscribe((e) => this.activePath.set(e.urlAfterRedirects)),
    );
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  isActive(path: string): boolean {
    const url = this.activePath().split('?')[0];
    if (path === '/home') {
      return url === '/home' || url.startsWith('/home/');
    }
    if (path === '/dashboard') {
      return url === '/dashboard' || url.startsWith('/dashboard/');
    }
    if (path === '/catalog') {
      return url === '/catalog' || url.startsWith('/catalog/');
    }
    if (path === '/cart') {
      return url === '/cart' || url.startsWith('/cart/') || url.startsWith('/order-confirmation');
    }
    return url === path || url.startsWith(path + '/');
  }

  brandInitial(): string {
    const name = this.branding.displayName() || this.branding.shortName();
    return (name.trim().charAt(0) || 'E').toUpperCase();
  }
}
