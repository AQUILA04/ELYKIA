import { Component, EventEmitter, Input, OnChanges, Output } from '@angular/core';
import { ChartConfiguration, ChartData } from 'chart.js';
import { getBiChartPalette } from '@features/bi/utils/bi-theme-palette.util';
import { ChartTrendPoint } from '../../dashboard-v2.service';

@Component({
  selector: 'app-sales-evolution-chart',
  templateUrl: './sales-evolution-chart.component.html',
  styleUrls: ['./sales-evolution-chart.component.scss'],
  standalone: false
})
export class SalesEvolutionChartComponent implements OnChanges {
  @Input() points: ChartTrendPoint[] = [];
  @Input() loading = false;
  @Input() granularity: 'month' | 'quarter' | 'year' = 'month';
  @Output() granularityChange = new EventEmitter<'month' | 'quarter' | 'year'>();

  chartData: ChartData<'line'> = { labels: [], datasets: [] };
  chartOptions: ChartConfiguration<'line'>['options'] = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
      legend: { position: 'top' }
    },
    scales: {
      y: {
        beginAtZero: true,
        ticks: {
          callback: (value) => new Intl.NumberFormat('fr-FR', { notation: 'compact' }).format(Number(value))
        }
      }
    }
  };

  setGranularity(value: 'month' | 'quarter' | 'year'): void {
    this.granularityChange.emit(value);
  }

  ngOnChanges(): void {
    // Chart.js dessine sur un canvas : les variables CSS doivent être résolues avant.
    const palette = getBiChartPalette();
    this.chartData = {
      labels: this.points.map(p => p.label),
      datasets: [
        {
          label: 'Crédits',
          data: this.points.map(p => p.sales),
          borderColor: palette.primary,
          backgroundColor: 'rgba(0, 51, 102, 0.08)',
          tension: 0.35,
          fill: true
        },
        {
          label: 'Recouvrements',
          data: this.points.map(p => p.collections),
          borderColor: palette.accent,
          backgroundColor: 'rgba(0, 149, 200, 0.08)',
          tension: 0.35,
          fill: true
        }
      ]
    };
  }
}
