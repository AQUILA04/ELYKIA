import { Component, Input, OnInit } from '@angular/core';
import { AlertService } from 'src/app/shared/service/alert.service';
import { TontineStockGapService, WarehouseGapReport } from '../../services/tontine-stock-gap.service';

@Component({
  selector: 'app-tontine-warehouse-gap',
  templateUrl: './tontine-warehouse-gap.component.html',
  styleUrls: ['./tontine-stock-gap.component.scss'],
  standalone: false
})
export class TontineWarehouseGapComponent implements OnInit {
  @Input() embedded = false;

  date = '';
  unplanned = false;
  pending = true;
  validated = true;
  report: WarehouseGapReport | null = null;
  loading = false;
  failed = false;
  exporting: 'pdf' | 'excel' | null = null;

  constructor(
    private readonly gapService: TontineStockGapService,
    private readonly alerts: AlertService
  ) { }

  ngOnInit(): void {
    const now = new Date();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    this.date = `${now.getFullYear()}-${month}-${day}`;
    this.load();
  }

  onUnplanned(checked: boolean): void {
    this.unplanned = checked;
    this.load();
  }

  onDate(value: string): void {
    this.date = value;
    if (value) {
      this.load();
    }
  }

  toggleStatus(which: 'pending' | 'validated', checked: boolean): void {
    if (which === 'pending') {
      this.pending = checked;
    } else {
      this.validated = checked;
    }
    if (!this.pending && !this.validated) {
      if (which === 'pending') {
        this.validated = true;
      } else {
        this.pending = true;
      }
    }
    this.load();
  }

  load(): void {
    if (!this.unplanned && !this.date) {
      return;
    }
    this.loading = true;
    this.failed = false;
    this.gapService.warehouse({
      date: this.unplanned ? null : this.date,
      unplanned: this.unplanned,
      statuses: this.statuses()
    }).subscribe({
      next: report => {
        this.report = report;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.failed = true;
        this.report = null;
      }
    });
  }

  download(kind: 'pdf' | 'excel'): void {
    if (this.exporting) {
      return;
    }
    this.exporting = kind;
    this.gapService.downloadWarehouse(kind, {
      date: this.unplanned ? null : this.date,
      unplanned: this.unplanned,
      statuses: this.statuses()
    }).subscribe({
      next: blob => {
        this.exporting = null;
        const url = window.URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = `manques-magasin.${kind === 'pdf' ? 'pdf' : 'xlsx'}`;
        anchor.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        this.exporting = null;
        this.alerts.toastError('Le document n\'a pas pu être téléchargé.', 'Export');
      }
    });
  }

  private statuses(): string[] {
    const statuses: string[] = [];
    if (this.pending) {
      statuses.push('PENDING');
    }
    if (this.validated) {
      statuses.push('VALIDATED');
    }
    return statuses;
  }
}
