import { Component, EventEmitter, Input, Output, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { CustomerBrandingService } from '../../services/customer-branding.service';
import { CustomerSessionService } from '../../services/customer-session.service';
import { NotificationBellComponent } from '../../components/notification-bell/notification-bell.component';

/** En-tête mobile navy : marque, salut, cloche, profil. */
@Component({
  selector: 'app-mobile-header',
  standalone: true,
  imports: [CommonModule, RouterModule, IonicModule, NotificationBellComponent],
  templateUrl: './mobile-header.component.html',
  styleUrls: ['./mobile-header.component.scss'],
})
export class MobileHeaderComponent {
  readonly branding = inject(CustomerBrandingService);
  private readonly session = inject(CustomerSessionService);

  @Input() showSearch = true;
  @Input() showBack = false;
  @Input() title = '';
  @Output() back = new EventEmitter<void>();

  get showSessionActions(): boolean {
    return this.session.isAuthenticated;
  }

  logoFailed = false;

  get greeting(): string {
    const full = this.session.currentSession?.fullName?.trim() || '';
    const first = full.split(/\s+/)[0] || '';
    const member = this.session.currentSession?.clientId?.trim();
    if (first && member) {
      return `Bonjour, ${first} · #${member}`;
    }
    return first ? `Bonjour, ${first}` : 'Bonjour';
  }

  get memberHint(): string {
    const phone = this.session.currentSession?.phone?.trim();
    return phone ? `+228 ${phone}` : '';
  }

  brandInitial(): string {
    const name = this.branding.displayName() || this.branding.shortName();
    return (name.trim().charAt(0) || 'E').toUpperCase();
  }
}
