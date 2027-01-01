import { Component, inject, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import {
  CustomerTontineContributionSummary,
  CustomerTontinePack,
  CustomerTontineSession,
} from '../../../shared/models/customer.model';
import { CustomerCompanyPackService } from '../../../shared/services/customer-company-pack.service';
import { packCardImage } from '../../../shared/utils/pack-card-image';
import { ElykDesktopPageComponent } from '../../../shared/ui';

@Component({
  selector: 'app-tontines-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, ElykDesktopPageComponent],
  templateUrl: './tontines-desktop.component.html',
  styleUrls: ['./tontines-desktop.component.scss'],
})
export class TontinesDesktopComponent {
  private readonly companyPack = inject(CustomerCompanyPackService);
  readonly tontines = input<CustomerTontineContributionSummary[]>([]);
  readonly session = input<CustomerTontineSession | null>(null);
  readonly packs = input<CustomerTontinePack[]>([]);
  readonly isLoading = input(false);
  readonly hasError = input(false);
  readonly errorMessage = input('');
  readonly showJoinHero = input(false);
  readonly showMemberBanner = input(false);
  readonly showNoSession = input(false);
  readonly showClosedSession = input(false);
  readonly progressPercent = input(0);
  readonly daysRemaining = input<number | null>(null);
  readonly retry = output<void>();
  readonly formatFrDate = input<(iso?: string) => string>((s) => s || '—');
  readonly statusLabel = input<(s: string, serverLabel?: string) => string>((s) => s);

  pageTitle(): string {
    const session = this.session();
    return session?.name || (session?.year ? `Tontine ${session.year}` : 'Tontine');
  }

  member(): CustomerTontineContributionSummary | null {
    return this.tontines()[0] ?? null;
  }

  packImage(name: string): string | null {
    return packCardImage(name, this.companyPack.manifest().marketingCards);
  }
}
