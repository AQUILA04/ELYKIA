import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { Subscription } from 'rxjs';
import { CustomerSessionService } from '../../services/customer-session.service';
import { CustomerNotificationInboxService } from '../../services/customer-notification-inbox.service';

@Component({
  selector: 'app-desktop-topbar',
  standalone: true,
  imports: [CommonModule, FormsModule, IonicModule, RouterModule],
  templateUrl: './desktop-topbar.component.html',
  styleUrls: ['./desktop-topbar.component.scss'],
})
export class DesktopTopbarComponent implements OnInit, OnDestroy {
  private readonly router = inject(Router);
  private readonly session = inject(CustomerSessionService);
  private readonly inbox = inject(CustomerNotificationInboxService);

  search = '';
  readonly displayName = signal('Client');
  readonly clientId = signal('');
  readonly unreadCount = signal(0);
  private subs = new Subscription();

  ngOnInit(): void {
    this.syncSession();
    this.subs.add(this.session.session$.subscribe(() => this.syncSession()));
    this.subs.add(this.inbox.unreadCount$.subscribe((count) => this.unreadCount.set(count)));
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  userInitial(): string {
    return (this.displayName().trim().charAt(0) || 'C').toUpperCase();
  }

  firstName(): string {
    const raw = this.displayName().trim();
    return raw.split(/\s+/)[0] || 'Client';
  }

  memberLabel(): string {
    const id = this.clientId().trim();
    return id ? `Membre #${id}` : '';
  }

  submitSearch(): void {
    const q = this.search.trim();
    void this.router.navigate(['/catalog'], q ? { queryParams: { q } } : {});
  }

  private syncSession(): void {
    this.displayName.set(this.session.currentSession?.fullName?.trim() || 'Client');
    this.clientId.set(this.session.currentSession?.clientId?.trim() || '');
  }
}
