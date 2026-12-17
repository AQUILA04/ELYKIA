import { Component, Input, OnChanges } from '@angular/core';
import { ChartConfiguration, ChartData } from 'chart.js';
import { getBiChartPalette } from '@features/bi/utils/bi-theme-palette.util';
import { DashboardV2StockKpi } from '../../dashboard-v2.service';

@Component({
  selector: 'app-stock-status-chart',
  templateUrl: './stock-status-chart.component.html',
  styleUrls: ['./stock-status-chart.component.scss'],
  standalone: false
})
export class StockStatusChartComponent implements OnChanges {
  @Input() stock!: DashboardV2StockKpi | null;
  @Input() loading = false;

  chartData: ChartData<'doughnut'> = { labels: [], datasets: [] };
  chartOptions: ChartConfiguration<'doughnut'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    cutout: '68%',
    plugins: {
      legend: { position: 'right' }
    }
  };

  ngOnChanges(): void {
    // Chart.js dessine sur un canvas : les variables CSS doivent être résolues avant.
    const palette = getBiChartPalette();
    const donut = this.stock?.donut ?? { inStock: 0, lowStock: 0, outOfStock: 0 };
    this.chartData = {
      labels: ['En stock', 'Faible stock', 'Rupture'],
      datasets: [{
        data: [donut.inStock, donut.lowStock, donut.outOfStock],
        backgroundColor: [palette.primary, palette.accent, palette.late],
        borderWidth: 0
      }]
    };
  }
}
