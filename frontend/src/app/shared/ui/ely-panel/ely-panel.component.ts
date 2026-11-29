import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export interface ElyPanelRow {
  label: string;
  value: string;
  ratio?: number;
  tone?: 'primary' | 'accent' | 'ok' | 'late' | 'warn';
}

@Component({
  selector: 'ely-panel',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="ely-panel">
      <header class="ely-panel__header">
        <div class="ely-panel__heading">
          <h2 class="ely-panel__title">{{ title() }}</h2>
          @if (subtitle()) {
            <span class="ely-panel__subtitle">{{ subtitle() }}</span>
          }
        </div>
        <ng-content select="[elyPanelAction]" />
      </header>

      @if (rows().length > 0) {
        <div class="ely-panel__rows">
          @for (row of rows(); track row.label) {
            <div class="ely-panel__row">
              <div class="ely-panel__row-top">
                <span class="ely-panel__row-label">{{ row.label }}</span>
                <span class="ely-panel__row-value">{{ row.value }}</span>
              </div>
              @if (row.ratio !== undefined) {
                <div class="ely-panel__bar-track">
                  <div
                    class="ely-panel__bar-fill"
                    [class]="'ely-panel__bar-fill ely-panel__bar-fill--' + (row.tone || 'primary')"
                    [style.width.%]="clampRatio(row.ratio)"
                  ></div>
                </div>
              }
            </div>
          }
        </div>
      }

      <div class="ely-panel__body">
        <ng-content />
      </div>
    </section>
  `,
  styles: [
    `
      .ely-panel {
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        padding: 18px 20px;
        box-shadow: var(--ely-shadow-sm);
        display: flex;
        flex-direction: column;
        gap: 14px;
        font-family: var(--ely-font-sans);
      }

      .ely-panel__header {
        display: flex;
        align-items: flex-start;
        justify-content: space-between;
        gap: 10px;
      }

      .ely-panel__heading {
        display: flex;
        flex-direction: column;
        gap: 2px;
      }

      .ely-panel__title {
        margin: 0;
        font-size: 14px;
        font-weight: 700;
        color: var(--ely-color-primary);
      }

      .ely-panel__subtitle {
        font-size: 12px;
        color: var(--ely-text-subtle);
      }

      .ely-panel__rows {
        display: flex;
        flex-direction: column;
        gap: 12px;
      }

      .ely-panel__row {
        display: flex;
        flex-direction: column;
        gap: 6px;
      }

      .ely-panel__row-top {
        display: flex;
        align-items: baseline;
        justify-content: space-between;
        gap: 8px;
      }

      .ely-panel__row-label {
        font-size: 13px;
        color: var(--ely-text-muted);
      }

      .ely-panel__row-value {
        font-family: var(--ely-font-mono);
        font-variant-numeric: tabular-nums;
        font-size: 13px;
        font-weight: 600;
        color: var(--ely-text);
      }

      .ely-panel__bar-track {
        height: 6px;
        border-radius: var(--ely-radius-pill);
        background: var(--ely-surface-page);
        overflow: hidden;
      }

      .ely-panel__bar-fill {
        height: 100%;
        border-radius: var(--ely-radius-pill);
        transition: width 0.25s ease;
      }

      .ely-panel__bar-fill--primary { background: var(--ely-color-primary); }
      .ely-panel__bar-fill--accent { background: var(--ely-color-accent); }
      .ely-panel__bar-fill--ok { background: var(--ely-status-ok); }
      .ely-panel__bar-fill--late { background: var(--ely-status-late); }
      .ely-panel__bar-fill--warn { background: var(--ely-status-warn); }
    `,
  ],
})
export class ElyPanelComponent {
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
  readonly rows = input<readonly ElyPanelRow[]>([]);

  clampRatio(value: number): number {
    return Math.max(0, Math.min(100, value));
  }
}
