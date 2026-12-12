import { Component, Input, OnInit } from '@angular/core';
import { AlertService } from 'src/app/shared/service/alert.service';
import { TokenStorageService } from 'src/app/shared/service/token-storage.service';
import {
  StockGapQuery,
  StockGapReport,
  TontineStockGapService
} from '../../services/tontine-stock-gap.service';

@Component({
  selector: 'app-tontine-stock-gap',
  templateUrl: './tontine-stock-gap.component.html',
  styleUrls: ['./tontine-stock-gap.component.scss'],
  standalone: false
})
export class TontineStockGapComponent implements OnInit {
  @Input() embedded = true;

  date = '';
  unplanned = false;
  commercial: string | null = null;
  pending = true;
  validated = true;
  lockedCommercial: string | null = null;

  report: StockGapReport | null = null;
  loading = false;
  failed = false;
  saving = false;
  confirming = false;
  exporting: 'pdf' | 'excel' | null = null;

  constructor(
    private readonly gapService: TontineStockGapService,
    private readonly alerts: AlertService,
    private readonly tokenStorage: TokenStorageService
  ) { }

  ngOnInit(): void {
    const user = this.tokenStorage.getUser();
    if (user?.profil === 'PROMOTER' && user.username) {
      this.lockedCommercial = user.username;
      this.commercial = user.username;
    }
    this.date = this.today();
    this.load();
  }

  onCommercial(username: string | null): void {
    this.commercial = username;
    this.confirming = false;
    this.load();
  }

  onUnplanned(checked: boolean): void {
    this.unplanned = checked;
    this.confirming = false;
    this.load();
  }

  onDate(value: string): void {
    this.date = value;
    this.confirming = false;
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
    this.confirming = false;
    this.load();
  }

  load(): void {
    const query = this.query();
    if (!query) {
      return;
    }
    this.loading = true;
    this.failed = false;
    this.gapService.gap(query).subscribe({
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

  askCreate(): void {
    if (this.saving || !this.report || this.report.totalGap <= 0) {
      return;
    }
    this.confirming = true;
  }

  cancelCreate(): void {
    if (!this.saving) {
      this.confirming = false;
    }
  }

  create(): void {
    if (this.saving) {
      return;
    }
    const query = this.query();
    if (!query) {
      return;
    }
    this.saving = true;
    this.gapService.create(query).subscribe({
      next: created => {
        this.saving = false;
        this.confirming = false;
        const refs = created.map(row => row.reference).join(', ');
        this.alerts.toastSuccess(
          created.length
            ? `Demande créée : ${refs}. Elle suit le circuit habituel : validation, puis sortie magasin.`
            : 'Aucune demande créée.',
          'Demande de sortie');
        this.load();
      },
      error: (err) => {
        this.saving = false;
        const message = err?.error?.message || 'La demande n\'a pas pu être créée. Actualisez le tableau.';
        this.alerts.toastError(message, 'Demande de sortie');
      }
    });
  }

  download(kind: 'pdf' | 'excel'): void {
    if (this.exporting) {
      return;
    }
    const query = this.query();
    if (!query) {
      return;
    }
    this.exporting = kind;
    this.gapService.downloadGap(kind, query).subscribe({
      next: blob => {
        this.exporting = null;
        this.saveBlob(blob, `manque-tontine.${kind === 'pdf' ? 'pdf' : 'xlsx'}`);
      },
      error: () => {
        this.exporting = null;
        this.alerts.toastError('Le document n\'a pas pu être téléchargé.', 'Export');
      }
    });
  }

  private query(): StockGapQuery | null {
    if (!this.unplanned && !this.date) {
      return null;
    }
    const statuses: string[] = [];
    if (this.pending) {
      statuses.push('PENDING');
    }
    if (this.validated) {
      statuses.push('VALIDATED');
    }
    return {
      date: this.unplanned ? null : this.date,
      unplanned: this.unplanned,
      commercial: this.lockedCommercial || this.commercial,
      statuses
    };
  }

  private today(): string {
    const now = new Date();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    return `${now.getFullYear()}-${month}-${day}`;
  }

  private saveBlob(blob: Blob, name: string): void {
    const url = window.URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = name;
    anchor.click();
    window.URL.revokeObjectURL(url);
  }
}
