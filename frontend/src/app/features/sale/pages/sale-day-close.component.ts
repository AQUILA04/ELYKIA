import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { SaleDayClosure, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-sales-day-close',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, CommonModule, ElyPageHeaderComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="Clôture du jour"
        subtitle="La clôture fige les ventes de cette date et arrête les caisses de l'agence qui ne l'ont pas été."
        icon="event_available"
      />

      <section class="sale-card">
        <label class="sale-field">Date
          <input class="sale-input" type="date" [value]="date()" (input)="onDate($any($event.target).value)" />
        </label>
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement de la journée…" [loading]="true" />
        } @else if (sheet(); as day) {
          <p class="sale-muted">État : {{ day.status === 'CLOSED' ? 'Close' : 'Ouverte' }}
            @if (day.closedBy) { · {{ day.closedBy }} }
          </p>
          @for (check of day.checks; track check.code) {
            <p [class.sale-muted]="check.ok">
              {{ check.ok ? 'OK' : (check.blocking ? 'Bloquant' : 'À voir') }} — {{ check.label }} — {{ check.detail }}
            </p>
          }
          <p><strong>Chiffre d'affaires marchandises (caisse, crédit, tontine) : {{ day.merchandiseRevenue | number: '1.0-0' }} F</strong>
            · dont remises caisse {{ day.discountAmount | number: '1.0-0' }} F</p>
          <p>Espèces {{ day.cashAmount | number: '1.0-0' }} F · Flooz {{ day.floozAmount | number: '1.0-0' }} F · Mixx by Yas {{ day.mixxByYasAmount | number: '1.0-0' }} F</p>
          <p class="sale-muted">Heure limite de clôture : {{ day.closeDeadline }}
            @if (day.pastDeadline) { · <strong>heure limite dépassée</strong> }
          </p>
          @for (row of day.salesByType; track row.type) {
            <p class="sale-row"><span>{{ row.type | statusFr }} · {{ row.count }}</span><strong class="sale-num">{{ row.amount | number: '1.0-0' }} F</strong></p>
          }
          @if (day.status !== 'CLOSED') {
            <label class="sale-field">Motif si un point bloque
              <input class="sale-input" [value]="note()" (input)="note.set($any($event.target).value)" />
            </label>
            <div class="sale-actions">
              <button type="button" class="sale-btn sale-btn--primary" (click)="close()">Clôturer la journée</button>
              <button type="button" class="sale-btn" (click)="pdf()">Télécharger le PDF</button>
            </div>
          } @else {
            <button type="button" class="sale-btn" (click)="pdf()">Télécharger le PDF</button>
          }
        }
      </section>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesDayCloseComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);
  readonly date = signal(new Date().toISOString().slice(0, 10));
  readonly note = signal('');
  readonly loading = signal(true);
  readonly sheet = signal<SaleDayClosure | null>(null);

  ngOnInit(): void {
    this.load();
  }

  onDate(value: string): void {
    this.date.set(value);
    this.load();
  }

  close(): void {
    this.sales.closeDay(this.date(), this.note()).subscribe({
      next: (day) => {
        this.sheet.set(day);
        this.alerts.showSuccess('Journée clôturée.');
      },
      error: (err) => this.alerts.showError(err?.error?.message || 'La journée n’a pas pu être clôturée.'),
    });
  }

  pdf(): void {
    this.sales.dayClosurePdf(this.date()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `cloture-ventes-${this.date()}.pdf`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.alerts.showError('Le PDF n’a pas pu être téléchargé.'),
    });
  }

  private load(): void {
    this.loading.set(true);
    this.sales.dayClosure(this.date()).subscribe({
      next: (day) => {
        this.sheet.set(day);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
