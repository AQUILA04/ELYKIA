import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type ElyKpiTone = 'primary' | 'accent' | 'ok' | 'late' | 'warn';

@Component({
  selector: 'ely-kpi-card',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="ely-kpi-card" [class]="'ely-kpi-card ely-kpi-card--' + tone()">
      <div class="ely-kpi-card__header">
        <span class="ely-kpi-card__label">{{ label() }}</span>
        @if (trend()) {
          <span class="ely-kpi-card__trend">{{ trend() }}</span>
        }
      </div>
      <div class="ely-kpi-card__value">{{ value() }}</div>
      @if (subtext()) {
        <div class="ely-kpi-card__subtext">{{ subtext() }}</div>
      }
    </article>
  `,
  styles: [
    `
      .ely-kpi-card {
        position: relative;
        overflow: hidden;
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        padding: 16px 18px 16px 20px;
        box-shadow: var(--ely-shadow-sm);
        display: flex;
        flex-direction: column;
        gap: 6px;
        font-family: var(--ely-font-sans);

        &::before {
          content: '';
          position: absolute;
          left: 0;
          top: 0;
          bottom: 0;
          width: 4px;
          background: var(--ely-color-primary);
        }
      }

      .ely-kpi-card--primary::before { background: var(--ely-color-primary); }
      .ely-kpi-card--accent::before { background: var(--ely-color-accent); }
      .ely-kpi-card--ok::before { background: var(--ely-status-ok); }
      .ely-kpi-card--late::before { background: var(--ely-status-late); }
      .ely-kpi-card--warn::before { background: var(--ely-status-warn); }

      .ely-kpi-card__header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 8px;
      }

      .ely-kpi-card__label {
        font-size: 11px;
        font-weight: 700;
        letter-spacing: 0.06em;
        text-transform: uppercase;
        color: var(--ely-text-muted);
      }

      .ely-kpi-card__trend {
        font-family: var(--ely-font-mono);
        font-size: 11px;
        font-weight: 500;
        color: var(--ely-text-subtle);
      }

      .ely-kpi-card__value {
        font-family: var(--ely-font-mono);
        font-variant-numeric: tabular-nums;
        font-size: 24px;
        font-weight: 600;
        line-height: 1.15;
        color: var(--ely-color-primary);
      }

      .ely-kpi-card--accent .ely-kpi-card__value { color: var(--ely-color-accent); }
      .ely-kpi-card--ok .ely-kpi-card__value { color: var(--ely-status-ok); }
      .ely-kpi-card--late .ely-kpi-card__value { color: var(--ely-status-late); }
      .ely-kpi-card--warn .ely-kpi-card__value { color: var(--ely-status-warn); }

      .ely-kpi-card__subtext {
        font-size: 12px;
        color: var(--ely-text-subtle);
        line-height: 1.35;
      }
    `,
  ],
})
export class ElyKpiCardComponent {
  readonly label = input.required<string>();
  readonly value = input.required<string>();
  readonly subtext = input<string | null>(null);
  readonly trend = input<string | null>(null);
  readonly tone = input<ElyKpiTone>('primary');
}
