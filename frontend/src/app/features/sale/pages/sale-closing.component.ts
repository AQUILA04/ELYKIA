import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { SaleClosingItem, SaleOperationsService } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

type Range = 'TODAY' | 'WEEK' | 'CUSTOM';

function iso(date: Date): string {
  return date.toISOString().slice(0, 10);
}

/** Échéances : crédits en cours dont la fin prévue tombe sur la période (mises dues chaque jour, pas d'échéancier). */
@Component({
  selector: 'app-sales-closing',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent,
    ElyEmptyStateComponent, ElyPaginatorComponent, ElySegmentedComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="RECOUVREMENT"
        title="Échéances"
        subtitle="Ventes à crédit en cours qui doivent se clôturer sur la période."
        icon="event"
      />
      <ely-segmented ariaLabel="Période" [options]="ranges" [value]="range()" (valueChange)="onRange($event)" />
      <section class="sale-card">
        <div class="sale-form">
          <label>Du <input class="sale-input" type="date" [ngModel]="from()" (ngModelChange)="setCustom('from', $event)" /></label>
          <label>Au <input class="sale-input" type="date" [ngModel]="to()" (ngModelChange)="setCustom('to', $event)" /></label>
          <label>Commercial <input class="sale-input" [ngModel]="commercial()" (ngModelChange)="commercial.set($event)" (change)="reload(0)" /></label>
        </div>
      </section>
      <ely-data-table title="Ventes à clôturer" [subtitle]="page().page.totalElements + ' vente(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="event_available" title="Aucune échéance" subtitle="Aucune vente ne se termine sur cette période." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Référence</th><th>Client</th><th>Commercial</th><th>Fin prévue</th><th class="sale-num">Mise</th><th class="sale-num">Reste</th></tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td><a [routerLink]="['/sales', row.id]">{{ row.reference }}</a></td>
                  <td>{{ row.clientName || '—' }}</td>
                  <td>{{ row.commercial || '—' }}</td>
                  <td>{{ row.expectedEnd }}</td>
                  <td class="sale-num">{{ row.dailyStake | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.remaining | number: '1.0-0' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="page().page.number" [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements" [totalPages]="page().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesClosingComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  readonly ranges: ElySegmentedOption<Range>[] = [
    { value: 'TODAY', label: 'Aujourd’hui' },
    { value: 'WEEK', label: '7 jours' },
    { value: 'CUSTOM', label: 'Période' },
  ];
  readonly range = signal<Range>('TODAY');
  readonly from = signal(iso(new Date()));
  readonly to = signal(iso(new Date()));
  readonly commercial = signal('');
  readonly loading = signal(true);
  readonly page = signal<ElyPage<SaleClosingItem>>(emptyElyPage());

  ngOnInit(): void {
    this.reload(0);
  }

  onRange(value: string): void {
    this.range.set(value as Range);
    const today = new Date();
    if (value === 'TODAY') {
      this.from.set(iso(today));
      this.to.set(iso(today));
    } else if (value === 'WEEK') {
      const end = new Date(today);
      end.setDate(end.getDate() + 6);
      this.from.set(iso(today));
      this.to.set(iso(end));
    }
    this.reload(0);
  }

  setCustom(field: 'from' | 'to', value: string): void {
    this.range.set('CUSTOM');
    (field === 'from' ? this.from : this.to).set(value);
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  reload(page: number, size = this.page().page.size || 20): void {
    this.loading.set(true);
    this.ops.closing(this.from(), this.to(), page, size, this.commercial().trim() || undefined).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
