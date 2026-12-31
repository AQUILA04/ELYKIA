
import { Component, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import {
  CustomerPackChoice,
  CustomerTontineContributionDetail,
  CustomerTontineMemberPack,
} from '../../../shared/models/customer.model';
import { PackChoicesComponent } from '../../../shared/components/pack-choices/pack-choices.component';
import { TontineMonthlyPillsComponent } from '../../../shared/components/tontine-monthly-pills/tontine-monthly-pills.component';
import { ElykDesktopPageComponent, ElykKpiCardComponent } from '../../../shared/ui';

@Component({
  selector: 'app-tontine-detail-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, TontineMonthlyPillsComponent, ElykDesktopPageComponent, ElykKpiCardComponent, PackChoicesComponent],
  templateUrl: './tontine-detail-desktop.component.html',
  styleUrls: ['./tontine-detail-desktop.component.scss'],
})
export class TontineDetailDesktopComponent {
  readonly memberId = input('');
  readonly detail = input<CustomerTontineContributionDetail | null>(null);
  readonly isLoading = input(false);
  readonly progressPercent = input(0);
  readonly memberMonths = input(0);
  readonly gaugeCaption = input('');
  readonly statusLabel = input('');
  readonly memberPacks = input<CustomerTontineMemberPack[]>([]);
  readonly packError = input('');
  readonly choicesSaved = output<{ packId: number; choices: CustomerPackChoice[] }>();
  readonly back = output<void>();

  fmt(n: number | undefined): string {
    return (n ?? 0).toLocaleString('fr-FR') + ' FCFA';
  }
}
