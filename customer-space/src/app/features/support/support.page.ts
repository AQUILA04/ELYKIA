import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { IonicModule } from '@ionic/angular';
import { RouterModule } from '@angular/router';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerBrandingService } from '../../shared/services/customer-branding.service';
import { CustomerCompanyPackService } from '../../shared/services/customer-company-pack.service';
import { CustomerTabBarComponent } from '../../shared/layout/customer-tab-bar/customer-tab-bar.component';
import { ElykPageHeaderComponent, ElykDesktopPageComponent } from '../../shared/ui';

@Component({
  selector: 'app-support',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonicModule,
    RouterModule,
    CustomerTabBarComponent,
    ElykPageHeaderComponent,
    ElykDesktopPageComponent,
  ],
  templateUrl: './support.page.html',
  styleUrls: ['./support.page.scss'],
})
export class SupportPage {
  readonly layout = inject(LayoutService);
  readonly branding = inject(CustomerBrandingService);
  readonly pack = inject(CustomerCompanyPackService);

  subject = 'Question sur ma tontine';
  message = '';

  readonly subjects = [
    'Question sur ma tontine',
    'Question sur un achat à crédit',
    'Question sur une commande',
    'Autre demande',
  ];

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
