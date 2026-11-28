import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

export interface ElySegmentedOption<T extends string = string> {
  value: T;
  label: string;
}

@Component({
  selector: 'ely-segmented',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ely-segmented" role="tablist" [attr.aria-label]="ariaLabel()">
      @for (opt of options(); track opt.value) {
        <button
          type="button"
          role="tab"
          class="ely-segmented__btn"
          [class.ely-segmented__btn--active]="value() === opt.value"
          [attr.aria-selected]="value() === opt.value"
          (click)="select(opt.value)"
        >
          {{ opt.label }}
        </button>
      }
    </div>
  `,
  styles: [
    `
      .ely-segmented {
        display: inline-flex;
        align-items: center;
        gap: 4px;
        padding: 4px;
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-sm);
        font-family: var(--ely-font-sans);
      }

      .ely-segmented__btn {
        min-height: 32px;
        padding: 0 12px;
        border: none;
        border-radius: calc(var(--ely-radius-sm) - 2px);
        background: transparent;
        color: var(--ely-text-muted);
        font-family: var(--ely-font-sans);
        font-size: 13px;
        font-weight: 600;
        cursor: pointer;
        transition: background 0.15s ease, color 0.15s ease;

        &:hover:not(.ely-segmented__btn--active) {
          background: var(--ely-color-primary-subtle);
          color: var(--ely-color-primary);
        }

        &:focus-visible {
          outline: 2px solid var(--ely-color-accent);
          outline-offset: 1px;
        }
      }

      .ely-segmented__btn--active {
        background: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
      }
    `,
  ],
})
export class ElySegmentedComponent<T extends string = string> {
  readonly options = input.required<readonly ElySegmentedOption<T>[]>();
  readonly value = input.required<T>();
  readonly ariaLabel = input<string>('Sélection de période');
  readonly valueChange = output<T>();

  select(next: T): void {
    if (next !== this.value()) {
      this.valueChange.emit(next);
    }
  }
}
