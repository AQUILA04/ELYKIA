import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { SaleListItem, SaleSummary, SalesService } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-sales-list',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, 
    CommonModule,
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyEmptyStateComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="VENTES"
        title="Registre des ventes"
        subtitle="Ventes à crédit et ventes caisse de l'agence, avec le reste à recouvrer. Les ventes tontine restent au module Tontine."
        icon="list_alt"
      />

      <section class="sale-kpis">
        <ely-kpi-card label="Ventes" [value]="'' + (summary()?.count ?? 0)" tone="primary" />
        <ely-kpi-card
          label="Montant"
          [value]="((summary()?.totalAmount ?? 0) | number: '1.0-0') + ' F'"
          tone="ok"
        />
        <ely-kpi-card
          label="Reste"
          [value]="((summary()?.remaining ?? 0) | number: '1.0-0') + ' F'"
          tone="late"
        />
      </section>

      <ely-segmented
        ariaLabel="Type de vente"
        [options]="typeOptions"
        [value]="type()"
        (valueChange)="onType($event)"
      />

      <ely-data-table title="Ventes" [subtitle]="page().page.totalElements + ' vente(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement des ventes…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="receipt_long" title="Aucune vente" subtitle="Changez le filtre ou enregistrez une vente." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Date</th>
                <th>Client</th>
                <th>Type</th>
                <th>Statut</th>
                <th class="sale-num">Montant</th>
                <th class="sale-num">Reste</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>{{ row.reference }}</td>
                  <td>{{ row.date }}</td>
                  <td>{{ row.clientName || '—' }}</td>
                  <td>{{ row.type | statusFr }}</td>
                  <td>{{ row.status | statusFr }}</td>
                  <td class="sale-num">{{ row.totalAmount | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.remaining | number: '1.0-0' }}</td>
                  <td><a class="sale-btn" [routerLink]="['/sales', row.id]">Fiche</a></td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator
          elyTableFooter
          [pageIndex]="page().page.number"
          [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements"
          [totalPages]="page().page.totalPages"
          (pageChange)="onPage($event)"
        />
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesListComponent implements OnInit {
  private readonly sales = inject(SalesService);
  readonly typeOptions: ElySegmentedOption[] = [
    { value: '', label: 'Toutes' },
    { value: 'CASH', label: 'Comptant' },
    { value: 'CREDIT', label: 'Crédit' },
  ];
  readonly type = signal('');
  readonly loading = signal(true);
  readonly page = signal<ElyPage<SaleListItem>>(emptyElyPage());
  readonly summary = signal<SaleSummary | null>(null);

  ngOnInit(): void {
    this.reload(0);
  }

  onType(value: string): void {
    this.type.set(value);
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  private reload(page: number, size = this.page().page.size || 20): void {
    this.loading.set(true);
    const type = this.type() || undefined;
    this.sales.summary(type).subscribe({ next: (s) => this.summary.set(s) });
    this.sales.list({ type, page, size }).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
