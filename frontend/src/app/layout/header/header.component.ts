import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Router, RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatBadgeModule } from '@angular/material/badge';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AuthService } from "@features/auth/service/auth.service";
import { LayoutService } from '@shared/service/layout.service';
import { environment } from '@env/environment';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { AiPermissions } from '@shared/constants/ai-permission.constant';
import { NgxPermissionsService } from 'ngx-permissions';
import { UserService } from '@features/user/service/user.service';
import { StockAgencyScopeService } from '@features/stock/services/stock-agency-scope.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import {
  AppNotificationGroup,
  AppNotificationItem,
  AppNotificationService
} from '@shared/service/app-notification.service';
import { PendingOpsToastService } from '@shared/service/pending-ops-toast.service';
import { Subscription, interval } from 'rxjs';
import { NavigationService } from '@core/navigation/navigation.service';
import { AppFeatureLink, AppModule } from '@core/navigation/app-modules.registry';

@Component({
  selector: 'app-header',
  imports: [CommonModule, RouterLink, MatIconModule, MatBadgeModule],
  templateUrl: './header.component.html',
  styleUrls: ['./header.component.scss'],
})
export class HeaderComponent implements OnInit, OnDestroy {
  username: string | null = '';
  showElykiaAi = false;
  showNotifications = false;
  unreadCount = 0;
  notificationGroups: AppNotificationGroup[] = [];
  notificationsLoading = false;
  quickSearchQuery = '';
  agencies: Array<{ id: number; name?: string; code?: string }> = [];
  selectedAgencyId = '';
  showAgencySelector = false;
  private pollSub?: Subscription;

  constructor(private router: Router,
    private tokenStorage: TokenStorageService,
    private authService: AuthService,
    private alertService: AlertService,
    private layoutService: LayoutService,
    private featureFlagService: FeatureFlagService,
    private permissionsService: NgxPermissionsService,
    private userService: UserService,
    private appNotificationService: AppNotificationService,
    private pendingOpsToastService: PendingOpsToastService,
    public readonly nav: NavigationService,
    private http: HttpClient,
    private stockAgencyScope: StockAgencyScopeService
  ) {
  }

  get quickSearchResults(): Array<{ module: AppModule; feature: AppFeatureLink }> {
    const q = this.quickSearchQuery.trim().toLowerCase();
    if (q.length < 2) {
      return [];
    }
    const matches: Array<{ module: AppModule; feature: AppFeatureLink }> = [];
    for (const mod of this.nav.visibleModules()) {
      for (const section of mod.sections) {
        for (const feature of section.items) {
          if (
            feature.label.toLowerCase().includes(q) ||
            mod.label.toLowerCase().includes(q) ||
            section.title.toLowerCase().includes(q)
          ) {
            matches.push({ module: mod, feature });
          }
        }
      }
    }
    return matches.slice(0, 8);
  }

  onQuickSearchInput(event: Event): void {
    this.quickSearchQuery = (event.target as HTMLInputElement)?.value ?? '';
  }

  navigateFromSearch(route: string): void {
    this.quickSearchQuery = '';
    void this.router.navigateByUrl(route);
  }

  toggleSidebar() {
    this.layoutService.toggleSidebar();
  }

  ngOnInit(): void {
    this.username = this.authService.getUsername();
    this.loadAgencySelector();
    this.refreshElykiaAiVisibility();
    this.featureFlagService.flags$.subscribe(() => this.refreshElykiaAiVisibility());

    this.showNotifications =
      this.userService.hasProfile(UserProfile.SECRETARY)
      || this.userService.hasProfile(UserProfile.GESTIONNAIRE)
      || this.userService.hasProfile(UserProfile.ADMIN)
      || this.userService.hasProfile(UserProfile.PROMOTER);

    if (this.showNotifications) {
      this.refreshUnreadCount();
      this.pollSub = interval(60_000).subscribe(() => this.refreshUnreadCount());
      this.pendingOpsToastService.maybeShowAfterLogin();
    }
  }

  ngOnDestroy(): void {
    this.pollSub?.unsubscribe();
  }

  private refreshElykiaAiVisibility(): void {
    const featureEnabled =
      environment.aiChatEnabled ||
      this.featureFlagService.isFeatureEnabled(FeatureFlags.ElykiaAi);
    if (!featureEnabled) {
      this.showElykiaAi = false;
      return;
    }
    void this.permissionsService.hasPermission(AiPermissions.Chat).then((hasRole) => {
      this.showElykiaAi = hasRole;
    });
  }

  refreshUnreadCount(retries = 3): void {
    if (!this.showNotifications) {
      return;
    }
    if (!this.tokenStorage.getToken()) {
      if (retries > 0) {
        setTimeout(() => this.refreshUnreadCount(retries - 1), 300);
      }
      return;
    }
    this.appNotificationService.unreadCount().subscribe({
      next: (count) => this.unreadCount = count,
      error: () => { /* ignore for badge */ }
    });
  }

  onNotificationsOpen(): void {
    if (!this.showNotifications) {
      return;
    }
    this.notificationsLoading = true;
    this.appNotificationService.listGrouped().subscribe({
      next: (groups) => {
        this.notificationGroups = groups;
        this.notificationsLoading = false;
        this.refreshUnreadCount();
      },
      error: () => {
        this.notificationsLoading = false;
        this.alertService.toastError('Impossible de charger les notifications.');
      }
    });
  }

  openNotification(item: AppNotificationItem): void {
    this.appNotificationService.markRead(item.id).subscribe({
      next: () => {
        item.read = true;
        this.refreshUnreadCount();
      }
    });
    const path = item.linkPath || '/notifications';
    const queryParams = this.parseQuery(item.linkQuery);
    void this.router.navigate([path], { queryParams });
  }

  markAllRead(): void {
    this.appNotificationService.markAllRead().subscribe({
      next: () => {
        this.notificationGroups = this.notificationGroups.map((g) => ({
          ...g,
          items: g.items.map((i) => ({ ...i, read: true }))
        }));
        this.unreadCount = 0;
      }
    });
  }

  typeLabel(type: string): string {
    switch (type) {
      case 'PAYMENT_DECLARATION':
        return 'Paiement';
      case 'CUSTOMER_ORDER':
        return 'Commande';
      case 'TONTINE_CATCHUP':
        return 'Rattrapage';
      case 'TONTINE_PAYMENT_DECLARATION':
        return 'Cotisation tontine';
      case 'CARNET_ECART':
        return 'Écart de carnet';
      case 'TONTINE_ENROLMENT':
        return 'Prise en charge';
      case 'TONTINE_PACK':
        return 'Packs tontine';
      case 'STAFF_ALERT':
        return 'Personnel';
      default:
        return 'Notification';
    }
  }

  onAgencyChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    if (!value || value === this.selectedAgencyId) {
      return;
    }
    this.selectedAgencyId = value;
    this.tokenStorage.saveAgencyId(value);
    this.stockAgencyScope.clearCache();
    this.reloadCurrentView();
  }

  /** Recharge la vue pour que les listes stock et tontine relisent l'agence choisie. */
  reloadCurrentView(): void {
    window.location.reload();
  }

  private loadAgencySelector(): void {
    this.showAgencySelector =
      this.userService.hasProfile(UserProfile.GESTIONNAIRE)
      || this.userService.hasProfile(UserProfile.ADMIN)
      || this.userService.hasProfile(UserProfile.SUPER_ADMIN)
      || this.userService.hasProfile(UserProfile.STOREKEEPER_MANAGER);
    this.selectedAgencyId = this.tokenStorage.getAgencyId() ?? '';
    if (!this.showAgencySelector) {
      return;
    }
    this.http.get<{ data?: Array<{ id: number; name?: string; code?: string }> }>(
      `${environment.apiUrl}/api/v1/agencies/all`
    ).subscribe({
      next: (response) => {
        this.agencies = response?.data ?? [];
        const selectedStillListed = this.agencies.some(
          (agency) => String(agency.id) === this.selectedAgencyId
        );
        if (this.selectedAgencyId && !selectedStillListed) {
          this.selectedAgencyId = '';
          this.tokenStorage.saveAgencyId('');
        }
        if (!this.selectedAgencyId && this.agencies.length === 1) {
          this.selectedAgencyId = String(this.agencies[0].id);
          this.tokenStorage.saveAgencyId(this.selectedAgencyId);
        }
      },
      error: () => {
        this.agencies = [];
        this.alertService.toastError('Impossible de charger les agences de travail.');
      }
    });
  }

  confirmLogout(): void {
    this.alertService.showConfirmation('Confirmation de deconnexion', 'Voulez-vous vraiment vous déconnecter?', 'Oui', 'Non')
      .then((result) => {
        if (result) {
          this.logout();
        }
      });
  }

  logout(): void {
    this.pendingOpsToastService.clearSessionFlag();
    this.authService.logout();
    localStorage.setItem('logout-event', Date.now().toString());
  }

  private parseQuery(linkQuery?: string | null): Record<string, string> {
    if (!linkQuery) {
      return {};
    }
    const params: Record<string, string> = {};
    linkQuery.split('&').forEach((part) => {
      const [key, value] = part.split('=');
      if (key) {
        params[key] = value ?? '';
      }
    });
    return params;
  }
}
