import { Component, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  ApexAxisChartSeries,
  ApexChart,
  ChartComponent,
  ApexDataLabels,
  ApexPlotOptions,
  ApexYAxis,
  ApexTitleSubtitle,
  ApexXAxis,
  ApexFill,
  ApexStroke,
  NgApexchartsModule
} from 'ng-apexcharts';
import { getBiChartPalette } from '@features/bi/utils/bi-theme-palette.util';
import { TokenStorageService } from '@shared/service/token-storage.service';

export type ChartOptions = {
  series: ApexAxisChartSeries;
  chart: ApexChart;
  dataLabels: ApexDataLabels;
  plotOptions?: ApexPlotOptions;
  yaxis: ApexYAxis;
  xaxis: ApexXAxis;
  fill: ApexFill;
  title: ApexTitleSubtitle;
  stroke?: ApexStroke;
};

@Component({
  selector: 'app-dashboard-chart',
  imports: [CommonModule, NgApexchartsModule],
  templateUrl: './dashboard-chart.component.html',
  styleUrls: ['./dashboard-chart.component.scss'],
})
export class DashboardChartComponent implements OnInit {
  @ViewChild('chart') chart!: ChartComponent;
  public chartOptions: ChartOptions;  
  public lineChartOptions: ChartOptions; 

  constructor(
    private tokenStorage : TokenStorageService
  ) {
    this.tokenStorage.checkConnectedUser();
    // ApexCharts convertit les couleurs en hexadécimal : il lui faut des valeurs résolues.
    const palette = getBiChartPalette();
    this.chartOptions = {
      series: [
        {
          name: 'Inflation',
          data: [100, 200, 500, 1000, 2000, 5000, 10000, 25, 50]
        }
      ],
      chart: {
        height: 400,
        width: 500,
        type: 'bar'
      },
      plotOptions: {
        bar: {
          dataLabels: {
            position: 'top'
          }
        }
      },
      dataLabels: {
        enabled: true,
        formatter: function (val: number) {
          return val + '%';
        },
        offsetY: -20,
        style: {
          fontSize: '12px',
          colors: [palette.primary]
        }
      },
      xaxis: {
        categories: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep'],
        position: 'bottom', // Ajuste la position des catégories en bas du graphique
        labels: {
          offsetY: 0 // Réajuste l'espacement des étiquettes si nécessaire
        },
        axisBorder: {
          show: true
        },
        axisTicks: {
          show: true
        },
        crosshairs: {
          fill: {
            type: 'gradient',
            gradient: {
              colorFrom: palette.primarySubtle,
              colorTo: palette.accent,
              stops: [0, 100],
              opacityFrom: 0.4,
              opacityTo: 0.5
            }
          }
        },
        tooltip: {
          enabled: true,
          offsetY: 0
        }
      },
      fill: {
        type: 'gradient',
        gradient: {
          shade: 'light',
          type: 'horizontal',
          shadeIntensity: 0.25,
          gradientToColors: undefined,
          inverseColors: true,
          opacityFrom: 1,
          opacityTo: 1,
          stops: [50, 0, 100, 100]
        }
      },
      yaxis: {
        axisBorder: {
          show: false
        },
        axisTicks: {
          show: false
        },
        labels: {
          show: false,
          formatter: function (val: number) {
            return val + '%';
          }
        }
      },
      title: {
        text: '',
        align: 'center',
        style: {
          color: palette.muted
        }
      },
      stroke: {
        show: true,
        curve: 'smooth',
        width: 2,
        colors: [palette.accent]
      }
    };
    

    // Line Chart Options
    this.lineChartOptions = {
      series: [
        {
          name: 'Revenue',
          data: [10, 41, 35, 51, 49, 62, 69, 91, 148]
        }
      ],
      chart: {
        height: 400,
        width: 500,
        type: 'line'
      },
      stroke: {
        show: true,
        curve: 'smooth',
        lineCap: 'butt',
        colors: [palette.late],
        width: 3,
        dashArray: 0
      },
      dataLabels: {
        enabled: false
      },
      xaxis: {
        categories: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep']
      },
      yaxis: {
        title: {
          text:''
        }
      },
      fill: {
        type: 'gradient',
        gradient: {
          shade: 'dark',
          type: 'horizontal',
          shadeIntensity: 0.25,
          gradientToColors: undefined,
          inverseColors: true,
          opacityFrom: 0.7,
          opacityTo: 0.9,
          stops: [0, 100]
        }
      },
      title: {
        text: '',
        align: 'center'
      }
    };
  }

  ngOnInit(): void {}
}
