import { Component, Input, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AlertService } from 'src/app/shared/service/alert.service';
import { TokenStorageService } from 'src/app/shared/service/token-storage.service';
import {
  ShortMemberPage,
  StockGapQuery,
  StockGapReport,
  TontineStockGapService,
  WarehouseGapReport
} from '../../services/tontine-stock-gap.service';

type GapMode = 'prepare' | 'warehouse';

@Component({
  selector: 'app-tontine-stock-gap',
  templateUrl: './tontine-stock-gap.component.html',
  styleUrls: ['./tontine-stock-gap.component.scss'],
  standalone: false
})
export class TontineStockGapComponent implements OnInit {
  @Input() embedded = false;
  @Input() mode: GapMode = 'prepare';

  date = '';
  unplanned = false;
  commercial: string | null = null;
  pending = true;
  validated = true;
  lockedCommercial: string | null = null;

  report: StockGapReport | null = null;
  warehouse: WarehouseGapReport | null = null;
  members: ShortMemberPage | null = null;
  memberPage = 0;
  openMemberId: number | null = null;
  loading = false;
  failed = false;
  saving = false;
  confirming = false;
  exporting: 'pdf' | 'excel' | null = null;

  constructor(
    private readonly gapService: TontineStockGapService,
    private readonly alerts: AlertService,
    private readonly tokenStorage: TokenStorageService,
    private readonly route: ActivatedRoute
  ) { }

  ngOnInit(): void {
    const fromRoute = this.route.snapshot.data['gapMode'];
    if (fromRoute === 'warehouse' || fromRoute === 'prepare') {
      this.mode = fromRoute;
    }
    if (this.mode === 'prepare') {
      const user = this.tokenStorage.getUser();
      if (user?.profil === 'PROMOTER' && user.username) {
        this.lockedCommercial = user.username;
        this.commercial = user.username;
      }
    }
    this.date = todayIso();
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
    this.memberPage = 0;
    this.openMemberId = null;
    this.loadMembers(query, 0);
    const done = () => this.loading = false;
    const fail = () => {
      this.loading = false;
      this.failed = true;
      this.report = null;
      this.warehouse = null;
    };
    if (this.mode === 'warehouse') {
      this.gapService.warehouse(query).subscribe({
        next: report => {
          this.warehouse = report;
          done();
        },
        error: fail
      });
      return;
    }
    this.gapService.gap(query).subscribe({
      next: report => {
        this.report = report;
        done();
      },
      error: fail
    });
  }

  changeMemberPage(page: number): void {
    const query = this.query();
    if (!query || page < 0) {
      return;
    }
    this.memberPage = page;
    this.openMemberId = null;
    this.loadMembers(query, page);
  }

  toggleMember(deliveryId: number): void {
    this.openMemberId = this.openMemberId === deliveryId ? null : deliveryId;
  }

  downloadMembers(kind: 'pdf' | 'excel'): void {
    if (this.exporting) {
      return;
    }
    const query = this.query();
    if (!query) {
      return;
    }
    this.exporting = kind;
    this.gapService.downloadMembers(kind, query, this.mode === 'warehouse').subscribe({
      next: blob => {
        this.exporting = null;
        saveBlob(blob, `membres-manque.${kind === 'pdf' ? 'pdf' : 'xlsx'}`);
      },
      error: () => {
        this.exporting = null;
        this.alerts.toastError('La liste des membres n\'a pas pu être téléchargée.', 'Export');
      }
    });
  }

  private loadMembers(query: StockGapQuery, page: number): void {
    this.gapService.shortMembers(query, page, 20, this.mode === 'warehouse').subscribe({
      next: pageResult => this.members = pageResult,
      error: () => this.members = null
    });
  }

  askCreate(): void {
    if (this.saving || !this.report || this.report.totalRequestable <= 0) {
      return;
    }
    this.confirming = true;
  }

  get linesToAsk() {
    return (this.report?.lines || []).filter(line => line.gap > 0 || line.pending > 0 || line.validated > 0);
  }

  openStatus(status: string): string {
    if (status === 'CREATED') {
      return 'En attente';
    }
    if (status === 'VALIDATED') {
      return 'Validée';
    }
    return status;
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
    const file = this.mode === 'warehouse' ? 'manques-magasin' : 'manque-tontine';
    const call = this.mode === 'warehouse'
      ? this.gapService.downloadWarehouse(kind, query)
      : this.gapService.downloadGap(kind, query);
    call.subscribe({
      next: blob => {
        this.exporting = null;
        saveBlob(blob, `${file}.${kind === 'pdf' ? 'pdf' : 'xlsx'}`);
      },
      error: () => {
        this.exporting = null;
        this.alerts.toastError('Le document n\'a pas pu être téléchargé.', 'Export');
      }
    });
  }

  get membersPageCount(): number {
    if (!this.members || this.members.size <= 0) {
      return 1;
    }
    return Math.max(1, Math.ceil(this.members.total / this.members.size));
  }

  get availableLabel(): string {
    return (this.members?.available || [])
      .map(row => `${row.articleName} (${row.availableQuantity})`)
      .join(', ');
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
}

function todayIso(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

function saveBlob(blob: Blob, name: string): void {
  const url = window.URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = name;
  anchor.click();
  window.URL.revokeObjectURL(url);
}
