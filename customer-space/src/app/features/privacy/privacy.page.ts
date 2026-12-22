import { Component, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';

/** Règles de confidentialité — page publique (Play Console et navigateur). */
@Component({
  selector: 'app-privacy',
  standalone: true,
  imports: [IonicModule, MobileHeaderComponent, RouterLink],
  templateUrl: './privacy.page.html',
  styleUrls: ['./privacy.page.scss'],
})
export class PrivacyPage {
  readonly branding = inject(CustomerBrandingService);
  private readonly router = inject(Router);

  get companyName(): string {
    return this.branding.displayName();
  }

  get supportEmail(): string {
    return this.branding.supportEmail();
  }

  goBack(): void {
    void this.router.navigate(['/auth']);
  }
}
