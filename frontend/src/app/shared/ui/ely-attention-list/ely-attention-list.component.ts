import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';

export type ElyAttentionSeverity = 'late' | 'warn' | 'info';

export interface ElyAttentionItem {
  id: string;
  moduleId?: string;
  severity: ElyAttentionSeverity;
  title: string;
  detail: string;
  count?: number;
  route?: string;
  actionLabel?: string;
}

const SEVERITY_ORDER: Record<ElyAttentionSeverity, number> = {
  late: 0,
  warn: 1,
  info: 2,
};

@Component({
  selector: 'ely-attention-list',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (sortedItems().length > 0) {
      <section class="ely-attention" aria-label="Points d'attention">
        <div class="ely-attention__header">
          <span class="material-symbols-outlined ely-attention__icon" aria-hidden="true">
            notifications_active
          </span>
          <h2 class="ely-attention__title">{{ heading() }}</h2>
        </div>

        <div class="ely-attention__list">
          @for (item of sortedItems(); track item.id) {
            @if (item.route) {
              <a
                class="ely-attention__item"
                [class]="'ely-attention__item ely-attention__item--' + item.severity"
                [routerLink]="item.route"
              >
                <div class="ely-attention__body">
                  <span class="ely-attention__item-title">{{ item.title }}</span>
                  <span class="ely-attention__item-detail">{{ item.detail }}</span>
                </div>
                <div class="ely-attention__meta">
                  @if (item.count !== undefined && item.count !== null) {
                    <span class="ely-attention__count">{{ item.count }}</span>
                  }
                  <span class="ely-attention__action">
                    {{ item.actionLabel || 'Voir' }}
                    <span class="material-symbols-outlined" aria-hidden="true">chevron_right</span>
                  </span>
                </div>
              </a>
            } @else {
              <div
                class="ely-attention__item"
                [class]="'ely-attention__item ely-attention__item--' + item.severity"
              >
                <div class="ely-attention__body">
                  <span class="ely-attention__item-title">{{ item.title }}</span>
                  <span class="ely-attention__item-detail">{{ item.detail }}</span>
                </div>
                @if (item.count !== undefined && item.count !== null) {
                  <span class="ely-attention__count">{{ item.count }}</span>
                }
              </div>
            }
          }
        </div>
      </section>
    }
  `,
  styles: [
    `
      .ely-attention {
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        padding: 16px 20px;
        box-shadow: var(--ely-shadow-sm);
        display: flex;
        flex-direction: column;
        gap: 12px;
        font-family: var(--ely-font-sans);
      }

      .ely-attention__header {
        display: flex;
        align-items: center;
        gap: 8px;
      }

      .ely-attention__icon {
        font-size: 18px;
        color: var(--ely-status-late);
      }

      .ely-attention__title {
        margin: 0;
        font-size: 13px;
        font-weight: 700;
        text-transform: uppercase;
        letter-spacing: 0.06em;
        color: var(--ely-text);
      }

      .ely-attention__list {
        display: flex;
        flex-direction: column;
        gap: 8px;
      }

      .ely-attention__item {
        position: relative;
        overflow: hidden;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 12px;
        padding: 12px 14px 12px 18px;
        border-radius: var(--ely-radius-sm);
        text-decoration: none;
        color: var(--ely-text);
        transition: transform 0.15s ease, box-shadow 0.15s ease;

        &::before {
          content: '';
          position: absolute;
          left: 0;
          top: 0;
          bottom: 0;
          width: 4px;
        }

        &:hover {
          transform: translateY(-1px);
          box-shadow: var(--ely-shadow-sm);
        }
      }

      .ely-attention__item--late {
        background: var(--ely-status-late-bg);
        &::before { background: var(--ely-status-late); }
        .ely-attention__count { color: var(--ely-status-late); }
      }

      .ely-attention__item--warn {
        background: var(--ely-status-warn-bg);
        &::before { background: var(--ely-status-warn); }
        .ely-attention__count { color: var(--ely-status-warn); }
      }

      .ely-attention__item--info {
        background: var(--ely-status-info-bg);
        &::before { background: var(--ely-status-info); }
        .ely-attention__count { color: var(--ely-status-info); }
      }

      .ely-attention__body {
        display: flex;
        flex-direction: column;
        gap: 2px;
        min-width: 0;
      }

      .ely-attention__item-title {
        font-size: 13px;
        font-weight: 700;
        color: var(--ely-text);
      }

      .ely-attention__item-detail {
        font-size: 12px;
        color: var(--ely-text-muted);
      }

      .ely-attention__meta {
        display: flex;
        align-items: center;
        gap: 10px;
        flex-shrink: 0;
      }

      .ely-attention__count {
        font-family: var(--ely-font-mono);
        font-size: 15px;
        font-weight: 600;
        font-variant-numeric: tabular-nums;
      }

      .ely-attention__action {
        display: inline-flex;
        align-items: center;
        gap: 2px;
        font-size: 12px;
        font-weight: 600;
        color: var(--ely-color-primary);

        .material-symbols-outlined {
          font-size: 18px;
        }
      }
    `,
  ],
})
export class ElyAttentionListComponent {
  readonly items = input.required<readonly ElyAttentionItem[]>();
  readonly title = input<string | null>(null);

  readonly sortedItems = computed(() =>
    [...this.items()].sort((a, b) => SEVERITY_ORDER[a.severity] - SEVERITY_ORDER[b.severity]),
  );

  readonly heading = computed(() => {
    const custom = this.title();
    if (custom) {
      return custom;
    }
    const count = this.sortedItems().length;
    return count === 1 ? '1 point d’attention' : `${count} points d’attention`;
  });
}
