import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { IonicModule } from '@ionic/angular';
import { Router, RouterModule } from '@angular/router';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';
import { CustomerCompanyPackService } from '../../shared/services/customer-company-pack.service';
import { CustomerTabBarComponent } from '../../shared/layout/customer-tab-bar/customer-tab-bar.component';
import { ElykDesktopPageComponent } from '../../shared/ui';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';

@Component({
  selector: 'app-support',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonicModule,
    RouterModule,
    CustomerTabBarComponent,
    MobileHeaderComponent,
    ElykDesktopPageComponent,
  ],
  templateUrl: './support.page.html',
  styleUrls: ['./support.page.scss'],
})
export class SupportPage {
  readonly layout = inject(LayoutService);
  readonly branding = inject(CustomerBrandingService);
  readonly pack = inject(CustomerCompanyPackService);
  private readonly router = inject(Router);

  subject = 'Question sur ma tontine';
  message = '';

  readonly subjects = [
    'Question sur ma tontine',
    'Question sur un achat à crédit',
    'Question sur une commande',
    'Autre demande',
  ];

  readonly faqs = [
    {
      q: 'Puis-je suivre plusieurs crédits en même temps\u00a0?',
      a: 'Oui. Chaque achat apparaît dans Mes achats à crédit, avec le reste à payer et les mises.',
    },
    {
      q: 'Comment déclarer un paiement Mobile Money\u00a0?',
      a: 'Ouvrez l\'achat ou la tontine, appuyez sur Payer, envoyez le transfert, puis joignez le justificatif.',
    },
    {
      q: 'Où retirer mes vivres de tontine\u00a0?',
      a: 'Le retrait se fait à l\'agence, selon le calendrier de votre session.',
    },
  ];

  agencyTitle(): string {
    const address = this.branding.address()?.trim();
    return address ? `Agence · ${address}` : `Agence ${this.branding.displayName()}`;
  }

  agencyText(): string {
    return 'Retrait des lots, paiements et règlements sur place.';
  }

  goBack(): void {
    void this.router.navigate(['/profile']);
  }

  phoneHref(): string | null {
    const phone = this.branding.supportPhone();
    if (!phone) {
      return null;
    }
    const digits = phone.replace(/[^\d+]/g, '');
    return digits ? `tel:${digits}` : null;
  }

  emailHref(): string {
    return `mailto:${this.branding.supportEmail()}`;
  }

  mailtoHref(): string {
    const email = this.branding.supportEmail();
    const body = this.message.trim();
    const params = new URLSearchParams({
      subject: this.subject,
      body,
    });
    return `mailto:${email}?${params.toString()}`;
  }
}
