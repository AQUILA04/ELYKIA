import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type ElyPillTone = 'primary' | 'accent' | 'late' | 'warn' | 'ok' | 'info' | 'neutral';

@Component({
  selector: 'ely-pill',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="ely-pill" [class]="'ely-pill ely-pill--' + tone()" [class.ely-pill--mono]="mono()">
      <ng-content />
    </span>
  `,
  styles: [
    `
      .ely-pill {
        display: inline-flex;
        align-items: center;
        justify-content: center;
        gap: 4px;
        padding: 2px 10px;
        border-radius: var(--ely-radius-pill);
        font-family: var(--ely-font-sans);
        font-size: 11px;
        font-weight: 700;
        line-height: 1.4;
        white-space: nowrap;
      }

      .ely-pill--mono {
        font-family: var(--ely-font-mono);
        font-variant-numeric: tabular-nums;
      }

      .ely-pill--primary {
        background: var(--ely-color-primary-subtle);
        color: var(--ely-color-primary);
      }

      .ely-pill--accent {
        background: var(--ely-color-accent-subtle);
        color: var(--ely-color-accent);
      }

      .ely-pill--late {
        background: var(--ely-status-late-bg);
        color: var(--ely-status-late);
      }

      .ely-pill--warn {
        background: var(--ely-status-warn-bg);
        color: var(--ely-status-warn);
      }

      .ely-pill--ok {
        background: var(--ely-status-ok-bg);
        color: var(--ely-status-ok);
      }

      .ely-pill--info {
        background: var(--ely-status-info-bg);
        color: var(--ely-status-info);
      }

      .ely-pill--neutral {
        background: var(--ely-surface-page);
        color: var(--ely-text-muted);
      }
    `,
  ],
})
export class ElyPillComponent {
  readonly tone = input<ElyPillTone>('primary');
  readonly mono = input<boolean>(false);
}
