import { ChangeDetectionStrategy, Component, ViewEncapsulation, computed, input, output } from '@angular/core';

export interface ElyPageChangeEvent {
  page: number;
  size: number;
}

@Component({
  selector: 'ely-paginator',
  standalone: true,
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (totalElements() > 0) {
      <nav class="ely-paginator" aria-label="Pagination">
        <div class="ely-paginator__range">
          <span class="ely-paginator__mono">{{ startItem() }}–{{ endItem() }}</span>
          <span>sur</span>
          <span class="ely-paginator__mono">{{ totalElements() }}</span>
        </div>

        <div class="ely-paginator__controls">
          <label class="ely-paginator__size">
            <span>Par page</span>
            <select
              [value]="pageSize()"
              (change)="onSizeSelect($event)"
              aria-label="Nombre d'éléments par page"
            >
              @for (opt of pageSizeOptions(); track opt) {
                <option [value]="opt" [selected]="opt === pageSize()">{{ opt }}</option>
              }
            </select>
          </label>

          <div class="ely-paginator__pages">
            <button
              type="button"
              class="ely-paginator__btn"
              [disabled]="pageIndex() <= 0"
              (click)="goTo(pageIndex() - 1)"
              aria-label="Page précédente"
            >
              ‹
            </button>

            @for (item of visiblePages(); track $index) {
              @if (item === -1) {
                <span class="ely-paginator__ellipsis" aria-hidden="true">…</span>
              } @else {
                <button
                  type="button"
                  class="ely-paginator__btn"
                  [class.ely-paginator__btn--active]="item === pageIndex()"
                  [attr.aria-current]="item === pageIndex() ? 'page' : null"
                  (click)="goTo(item)"
                >
                  {{ item + 1 }}
                </button>
              }
            }

            <button
              type="button"
              class="ely-paginator__btn"
              [disabled]="pageIndex() >= totalPages() - 1"
              (click)="goTo(pageIndex() + 1)"
              aria-label="Page suivante"
            >
              ›
            </button>
          </div>
        </div>
      </nav>
    }
  `,
  styles: [
    `
      .ely-paginator {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 12px;
        padding: 12px 18px;
        border-top: 1px solid var(--ely-border);
        background: var(--ely-surface-card);
        font-family: var(--ely-font-sans);
        font-size: 12px;
        color: var(--ely-text-muted);
      }

      .ely-paginator__range {
        display: flex;
        align-items: center;
        gap: 5px;
      }

      .ely-paginator__mono {
        font-family: var(--ely-font-mono);
        font-weight: 600;
        color: var(--ely-text);
      }

      .ely-paginator__controls {
        display: flex;
        align-items: center;
        gap: 14px;
        flex-wrap: wrap;
      }

      .ely-paginator__size {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        margin: 0;
      }

      .ely-paginator__size select {
        padding: 4px 8px;
        border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-family: var(--ely-font-mono);
        font-size: 12px;
      }

      .ely-paginator__pages {
        display: inline-flex;
        align-items: center;
        gap: 4px;
      }

      .ely-paginator__btn {
        min-width: 32px;
        height: 32px;
        padding: 0 8px;
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-card);
        color: var(--ely-text);
        font-family: var(--ely-font-mono);
        font-size: 12px;
        font-weight: 600;
        cursor: pointer;
        transition: background 0.15s ease, border-color 0.15s ease;
      }

      .ely-paginator__btn:hover:not(:disabled) {
        background: var(--ely-color-primary-surface);
        border-color: var(--ely-color-primary);
        color: var(--ely-color-primary);
      }

      .ely-paginator__btn--active {
        background: var(--ely-color-primary);
        border-color: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
      }

      .ely-paginator__btn--active:hover:not(:disabled) {
        background: var(--ely-color-primary-hover);
        color: var(--ely-color-on-primary);
      }

      .ely-paginator__btn:disabled {
        opacity: 0.4;
        cursor: not-allowed;
      }

      .ely-paginator__ellipsis {
        padding: 0 4px;
        color: var(--ely-text-subtle);
      }
    `,
  ],
})
export class ElyPaginatorComponent {
  readonly pageIndex = input<number>(0);
  readonly pageSize = input<number>(20);
  readonly totalElements = input<number>(0);
  readonly totalPages = input<number>(0);
  readonly pageSizeOptions = input<number[]>([20, 50, 100]);

  readonly pageChange = output<ElyPageChangeEvent>();

  readonly startItem = computed(() =>
    this.totalElements() === 0 ? 0 : this.pageIndex() * this.pageSize() + 1,
  );

  readonly endItem = computed(() =>
    Math.min((this.pageIndex() + 1) * this.pageSize(), this.totalElements()),
  );

  readonly visiblePages = computed<number[]>(() => {
    const total = this.totalPages();
    const current = this.pageIndex();
    if (total <= 7) {
      return Array.from({ length: total }, (_, i) => i);
    }
    const pages: number[] = [0];
    const start = Math.max(1, current - 1);
    const end = Math.min(total - 2, current + 1);
    if (start > 1) pages.push(-1);
    for (let i = start; i <= end; i++) pages.push(i);
    if (end < total - 2) pages.push(-1);
    pages.push(total - 1);
    return pages;
  });

  goTo(page: number): void {
    if (page < 0 || page >= this.totalPages() || page === this.pageIndex()) {
      return;
    }
    this.pageChange.emit({ page, size: this.pageSize() });
  }

  onSizeSelect(event: Event): void {
    const target = event.target as HTMLSelectElement;
    const size = Number(target.value) || 20;
    this.pageChange.emit({ page: 0, size });
  }
}
