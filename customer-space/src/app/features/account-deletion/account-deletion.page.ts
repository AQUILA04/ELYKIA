import { Component, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';

/** Demande de suppression de compte — page publique (Play Console et navigateur). */
@Component({
  selector: 'app-account-deletion',
  standalone: true,
  imports: [IonicModule, MobileHeaderComponent, RouterLink],
  templateUrl: './account-deletion.page.html',
  styleUrls: ['../privacy/privacy.page.scss'],
})
export class AccountDeletionPage {
  private readonly router = inject(Router);
  private readonly sessionService = inject(CustomerSessionService);
  readonly branding = inject(CustomerBrandingService);

  get companyName(): string {
    return this.branding.displayName();
  }

  get supportEmail(): string {
    return this.branding.supportEmail();
  }

  get mailtoHref(): string {
    const session = this.sessionService.currentSession;
    let body =
      `Bonjour,\n\nJe demande la suppression de mon compte Espace Client ${this.companyName} et des données associées.\n\nNuméro de téléphone du compte : \nNom : \n\nMerci.`;
    if (session?.phone) {
      body = body.replace('Numéro de téléphone du compte : ', `Numéro de téléphone du compte : ${session.phone}`);
    }
    if (session?.fullName) {
      body = body.replace('Nom : ', `Nom : ${session.fullName}`);
    }
    const subject = `Demande de suppression de compte ${this.companyName}`;
    return (
      `mailto:${this.supportEmail}` +
      `?subject=${encodeURIComponent(subject)}` +
      `&body=${encodeURIComponent(body)}`
    );
  }

  goBack(): void {
    if (this.sessionService.isAuthenticated) {
      void this.router.navigate(['/profile']);
      return;
    }
    void this.router.navigate(['/auth']);
  }
}
