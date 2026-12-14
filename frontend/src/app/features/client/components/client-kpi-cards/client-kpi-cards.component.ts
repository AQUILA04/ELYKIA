import { CommonModule } from '@angular/common';
import { Component, Input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-client-kpi-cards',
  templateUrl: './client-kpi-cards.component.html',
  styleUrls: ['./client-kpi-cards.component.scss'],
  standalone: true,
  imports: [CommonModule, MatIconModule],
})
export class ClientKpiCardsComponent {
  @Input() clientDetails: any = {};
}
