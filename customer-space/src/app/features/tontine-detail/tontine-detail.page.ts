import { Component, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import {
  CustomerPackChoice,
  CustomerTontineContributionDetail,
  CustomerTontineMemberPack,
} from '../../shared/models/customer.model';
import { PackChoicesComponent } from '../../shared/components/pack-choices/pack-choices.component';
import {
  inclusiveMonthCount,
  tontineDeliveryStatusLabel,
  tontineGaugeCaption,
  tontineGaugePercent,
} from '../../shared/utils/tontine-progress.util';
import { TontineMonthlyPillsComponent } from '../../shared/components/tontine-monthly-pills/tontine-monthly-pills.component';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';

import { LayoutService } from '../../shared/layout/layout.service';
import { TontineDetailDesktopComponent } from './desktop/tontine-detail-desktop.component';
@Component({
  selector: 'app-tontine-detail',
  standalone: true,
  imports: [
    TontineDetailDesktopComponent,
    PackChoicesComponent,
    CommonModule,
    IonicModule,
    RouterModule,
    TontineMonthlyPillsComponent,
    MobileHeaderComponent,
  ],
  templateUrl: './tontine-detail.page.html',
  styleUrls: ['./tontine-detail.page.scss'],
})
export class TontineDetailPage implements OnInit {
  readonly layout = inject(LayoutService);
  memberId = '';
  detail: CustomerTontineContributionDetail | null = null;
  isLoading = true;
  memberPacks: CustomerTontineMemberPack[] = [];
  packError = '';

  constructor(
    private route: ActivatedRoute,
    private api: CustomerApiService,
    private router: Router,
  ) {}

  ngOnInit(): void {
    this.memberId = this.route.snapshot.params['id'];
    this.loadPacks();
    this.api.getTontineContributionById(this.memberId).subscribe({
      next: (data) => {
        this.detail = data;
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
      },
    });
  }

  private loadPacks(): void {
    if (typeof this.api.getTontineMemberPacks !== 'function') {
      return;
    }
    this.api.getTontineMemberPacks(this.memberId).subscribe({
      next: (packs) => (this.memberPacks = packs ?? []),
      error: () => (this.packError = 'Impossible de charger les articles de votre pack.'),
    });
  }

  saveChoices(packId: number, choices: CustomerPackChoice[]): void {
    this.packError = '';
    this.api.updateTontinePackChoices(this.memberId, packId, choices).subscribe({
      next: () => this.loadPacks(),
      error: (err) => {
        this.packError = err?.error?.message || 'Impossible d’enregistrer vos choix.';
      },
    });
  }

  hasCustomizablePack(): boolean {
    return this.memberPacks.some((pack) => pack.slots.some((slot) => slot.variants.length > 1));
  }

  progressPercent(): number {
    return tontineGaugePercent(this.detail);
  }

  desktopProgressPercent(): number {
    return this.progressPercent();
  }

  gaugeCaption(): string {
    return tontineGaugeCaption(this.detail);
  }

  statusLabel(): string {
    return tontineDeliveryStatusLabel(this.detail?.deliveryStatus, this.detail?.deliveryStatusLabel);
  }

  /** Nombre de mois de la session (durée réelle, plus de plafond à 10). */
  get memberMonths(): number {
    if (typeof this.detail?.sessionMonthCount === 'number' && this.detail.sessionMonthCount > 0) {
      return this.detail.sessionMonthCount;
    }
    const fromDates = inclusiveMonthCount(this.detail?.sessionStartDate, this.detail?.sessionEndDate);
    if (fromDates > 0) {
      return fromDates;
    }
    return this.detail?.monthlySummaries?.length ?? 0;
  }

  goBack(): void {
    void this.router.navigate(['/tontines']);
  }
}
