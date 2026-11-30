import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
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
import { FormerDetailLine, FormerKind, FormerRow, SaleOperationsService } from '../sale-operations.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

const AMOUNT_LABELS: Record<FormerKind, string> = {
  credits: 'Reste à la reprise',
  tontine: 'Cotisé',
  agency: 'Ventes agence',
};

/** Ancien portefeuille repris de l'année précédente (crédits, membres tontine, clients agence), en lecture. */
@Component({
  selector: 'app-sales-former-portfolio',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent,
    ElyPaginatorComponent, ElySegmentedComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="PORTEFEUILLE" title="Ancien portefeuille" subtitle="Crédits, membres tontine et clients agence repris de l’année précédente." icon="history_edu" />
      <ely-segmented ariaLabel="Portefeuille" [options]="kinds" [value]="kind()" (valueChange)="onKind($event)" />
      <ely-data-table [title]="title()" [subtitle]="page().page.totalElements + ' ligne(s)'">
        @if (loading()) {
          <ely-empty-state icon="hourglass_empty" title="Chargement…" [loading]="true" />
        } @else if (page().content.length === 0) {
          <ely-empty-state icon="history_edu" title="Rien à afficher" subtitle="Aucune donnée reprise pour ce portefeuille." />
        } @else {
          <table class="ely-table">
            <thead><tr><th>Référence</th><th>Client</th><th>Téléphone</th><th class="sale-num">{{ amountLabel() }}</th><th></th></tr></thead>
            <tbody>
              @for (row of page().content; track row.id) {
                <tr>
                  <td>{{ row.reference || '—' }}</td>
                  <td>{{ row.name }}</td>
                  <td>{{ row.phone || '—' }}</td>
                  <td class="sale-num">{{ row.amount | number: '1.0-0' }}</td>
                  <td><button type="button" class="sale-btn" (click)="open(row)">Détail</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="page().page.number" [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements" [totalPages]="page().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>
      @if (selected(); as row) {
        <section class="sale-card">
          <h2>{{ row.name }} · {{ row.reference }}</h2>
          @for (line of detail(); track line.id) {
            <div class="sale-row">
              <span>{{ line.date | date: 'dd/MM/yyyy' }} {{ line.reference ? '· ' + line.reference : '' }}</span>
              <span class="sale-num">{{ line.amount | number: '1.0-0' }} F</span>
            </div>
          }
          @if (detail().length === 0) {
            <p class="sale-muted">Aucune opération.</p>
          }
        </section>
      }
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesFormerPortfolioComponent implements OnInit {
  private readonly ops = inject(SaleOperationsService);
  readonly kinds: ElySegmentedOption<FormerKind>[] = [
    { value: 'credits', label: 'Crédits' },
    { value: 'tontine', label: 'Tontine' },
    { value: 'agency', label: 'Agence' },
  ];
  private readonly route = inject(ActivatedRoute);
  readonly kind = signal<FormerKind>('credits');
  readonly commercial = signal<string | null>(null);
  readonly loading = signal(true);
  readonly page = signal<ElyPage<FormerRow>>(emptyElyPage());
  readonly selected = signal<FormerRow | null>(null);
  readonly detail = signal<FormerDetailLine[]>([]);

  ngOnInit(): void {
    const query = this.route.snapshot.queryParamMap;
    const tab = query.get('tab');
    if (tab === 'tontine' || tab === 'credits' || tab === 'agency') {
      this.kind.set(tab);
    }
    this.commercial.set(query.get('commercial'));
    this.reload(0);
  }

  title(): string {
    return this.kinds.find((option) => option.value === this.kind())?.label ?? '';
  }

  amountLabel(): string {
    return AMOUNT_LABELS[this.kind()];
  }

  onKind(value: string): void {
    this.kind.set(value as FormerKind);
    this.selected.set(null);
    this.reload(0);
  }

  onPage(event: ElyPageChangeEvent): void {
    this.reload(event.page, event.size);
  }

  open(row: FormerRow): void {
    this.selected.set(row);
    this.ops.formerDetail(this.kind(), row.id).subscribe({ next: (lines) => this.detail.set(lines), error: () => this.detail.set([]) });
  }

  private reload(page: number, size = this.page().page.size || 20): void {
    this.loading.set(true);
    this.ops.formerPortfolio(this.kind(), page, size, this.commercial() ?? undefined).subscribe({
      next: (result) => {
        this.page.set(result);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
