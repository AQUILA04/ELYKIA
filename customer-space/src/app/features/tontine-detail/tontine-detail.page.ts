import { Component, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerTontineContributionDetail } from '../../shared/models/customer.model';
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

  constructor(
    private route: ActivatedRoute,
    private api: CustomerApiService,
    private router: Router,
  ) {}

  ngOnInit(): void {
    this.memberId = this.route.snapshot.params['id'];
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
