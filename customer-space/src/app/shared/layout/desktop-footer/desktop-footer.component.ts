import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { CustomerBrandingService } from '../../services/customer-branding.service';

@Component({
  selector: 'app-desktop-footer',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './desktop-footer.component.html',
  styleUrls: ['./desktop-footer.component.scss'],
})
export class DesktopFooterComponent {
  readonly branding = inject(CustomerBrandingService);
  readonly year = new Date().getFullYear();
}
