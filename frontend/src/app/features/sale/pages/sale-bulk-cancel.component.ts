import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { CancellationPreview, CancellationRun, SaleOperationsService } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

/**
 * Annulation en masse des ventes d'un commercial sur une période (outil d'administration,
 * régularisations de fin de mois). Les ventes déjà encaissées sont exclues.
 */
@Component({
  selector: 'app-sales-bulk-cancel',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, CommonModule, FormsModule, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent, ElyPaginatorComponent],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="ADMINISTRATION" title="Annulation en masse" subtitle="Ventes d’un commercial sur une période. Les ventes déjà encaissées sont exclues ; le stock revient au commercial." icon="cancel" />
      <section class="sale-card">
        <div class="sale-form">
          <label>Commercial <input class="sale-input" [(ngModel)]="commercial" /></label>
          <label>Du <input class="sale-input" type="date" [(ngModel)]="startDate" /></label>
          <label>Au <input class="sale-input" type="date" [(ngModel)]="endDate" /></label>
        </div>
        <div class="sale-actions">
          <button type="button" class="sale-btn" [disabled]="busy()" (click)="previewRun()">Prévisualiser</button>
        </div>
      </section>

      @if (preview(); as p) {
        <section class="sale-card">
          <p><strong>{{ p.eligibleCount }}</strong> vente(s) annulable(s) pour {{ p.eligibleAmount | number: '1.0-0' }} F ·
            {{ p.excludedCount }} exclue(s) pour {{ p.excludedAmount | number: '1.0-0' }} F.</p>
          @for (sale of p.eligibleSales; track sale.creditId) {
            <div class="sale-row"><span>{{ sale.reference }} · {{ sale.clientName }} · {{ sale.articlesSummary }}</span><span class="sale-num">{{ sale.totalAmount | number: '1.0-0' }}</span></div>
          }
          @for (sale of p.excludedSales; track sale.creditId) {
            <div class="sale-row sale-muted"><span>Exclue · {{ sale.reference }} · {{ sale.reason }}</span><span>{{ sale.paidAmount | number: '1.0-0' }} payé</span></div>
          }
          <label class="sale-field">Motif (obligatoire) <input class="sale-input" [(ngModel)]="reason" /></label>
          <div class="sale-actions">
            <button type="button" class="sale-btn sale-btn--primary" [disabled]="busy() || p.eligibleCount === 0" (click)="execute(p)">Annuler {{ p.eligibleCount }} vente(s)</button>
          </div>
        </section>
      }

      <ely-data-table title="Historique" [subtitle]="runs().page.totalElements + ' annulation(s)'">
        @if (runs().content.length === 0) {
          <ely-empty-state icon="history" title="Aucune annulation en masse" />
        } @else {
          <table class="ely-table">
            <thead><tr><th>Date</th><th>Commercial</th><th>Période</th><th>Statut</th><th class="sale-num">Annulées</th><th>Motif</th><th>Fichiers</th></tr></thead>
            <tbody>
              @for (run of runs().content; track run.id) {
                <tr>
                  <td>{{ run.createdDate | date: 'dd/MM/yyyy HH:mm' }}</td>
                  <td>{{ run.commercialUsername }}</td>
                  <td>{{ run.startDate }} → {{ run.endDate }}</td>
                  <td>{{ run.status | statusFr }}</td>
                  <td class="sale-num">{{ run.cancelledSalesCount }} · {{ run.cancelledSalesAmount | number: '1.0-0' }} F</td>
                  <td>{{ run.cancellationReason }}</td>
                  <td><button type="button" class="sale-btn" (click)="openFiles(run)">Fichiers</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="runs().page.number" [pageSize]="runs().page.size"
          [totalElements]="runs().page.totalElements" [totalPages]="runs().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>

      @if (files(); as run) {
        <section class="sale-card">
          <h2>Fichiers de l’annulation du {{ run.createdDate | date: 'dd/MM/yyyy' }}</h2>
          @for (file of run.files ?? []; track file.id) {
            <div class="sale-row"><span>{{ file.fileName }}</span><button type="button" class="sale-btn" (click)="download(file.id, file.fileName)">Télécharger</button></div>
          }
          @if (!(run.files ?? []).length) {
            <p class="sale-muted">Aucun fichier.</p>
          }
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesBulkCancelComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  private readonly alerts = inject(AlertService);
  commercial = '';
  startDate = '';
  endDate = '';
  reason = '';
  readonly busy = signal(false);
  readonly preview = signal<CancellationPreview | null>(null);
  readonly runs = signal<ElyPage<CancellationRun>>(emptyElyPage(10));
  readonly files = signal<CancellationRun | null>(null);

  ngOnInit(): void {
    this.loadRuns(0);
  }

  previewRun(): void {
    if (!this.commercial.trim() || !this.startDate || !this.endDate) {
      this.alerts.showError('Indiquez le commercial et la période.');
      return;
    }
    this.busy.set(true);
    this.ops.cancellationPreview(this.filter()).subscribe({
      next: (value) => {
        this.preview.set(value);
        this.busy.set(false);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(err?.error?.message || 'La prévisualisation a échoué.');
      },
    });
  }

  execute(preview: CancellationPreview): void {
    if (!this.reason.trim()) {
      this.alerts.showError('Indiquez le motif de l’annulation.');
      return;
    }
    this.busy.set(true);
    this.ops.executeCancellation(this.filter(), this.reason.trim(), preview.eligibleSales.map((sale) => sale.creditId)).subscribe({
      next: () => {
        this.busy.set(false);
        this.preview.set(null);
        this.reason = '';
        this.alerts.showSuccess('Annulation lancée.');
        this.loadRuns(0);
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(err?.error?.message || 'L’annulation a échoué.');
      },
    });
  }

  onPage(event: ElyPageChangeEvent): void {
    this.loadRuns(event.page, event.size);
  }

  openFiles(run: CancellationRun): void {
    this.ops.cancellationRun(run.id).subscribe({ next: (detail) => this.files.set(detail) });
  }

  download(fileId: number, name: string): void {
    this.ops.cancellationFile(fileId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = name;
        link.click();
        URL.revokeObjectURL(url);
      },
    });
  }

  private loadRuns(page: number, size = this.runs().page.size || 10): void {
    this.ops.cancellationRuns(page, size).subscribe({ next: (result) => this.runs.set(result) });
  }

  private filter() {
    return { commercialUsername: this.commercial.trim(), startDate: this.startDate, endDate: this.endDate };
  }
}
