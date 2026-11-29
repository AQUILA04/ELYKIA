import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'ely-empty-state',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ely-empty-state" [attr.aria-busy]="loading()">
      @if (loading()) {
        <span class="ely-empty-state__spinner" aria-hidden="true"></span>
      } @else {
        <span class="material-symbols-outlined ely-empty-state__icon" aria-hidden="true">
          {{ icon() }}
        </span>
      }
      <p class="ely-empty-state__title">{{ title() }}</p>
      @if (subtitle()) {
        <p class="ely-empty-state__subtitle">{{ subtitle() }}</p>
      }
      <div class="ely-empty-state__actions">
        <ng-content />
      </div>
    </div>
  `,
  styles: [
    `
      @keyframes elySpin {
        to { transform: rotate(360deg); }
      }

      .ely-empty-state {
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: center;
        text-align: center;
        padding: 40px 20px;
        gap: 8px;
        font-family: var(--ely-font-sans);
      }

      .ely-empty-state__icon {
        font-size: 36px;
        color: var(--ely-text-subtle);
      }

      .ely-empty-state__spinner {
        width: 28px;
        height: 28px;
        border: 3px solid var(--ely-border);
        border-top-color: var(--ely-color-primary);
        border-radius: var(--ely-radius-pill);
        animation: elySpin 0.8s linear infinite;
      }

      .ely-empty-state__title {
        margin: 0;
        font-size: 14px;
        font-weight: 700;
        color: var(--ely-text);
      }

      .ely-empty-state__subtitle {
        margin: 0;
        max-width: 420px;
        font-size: 13px;
        color: var(--ely-text-muted);
        line-height: 1.45;
      }

      .ely-empty-state__actions {
        margin-top: 8px;
      }
    `,
  ],
})
export class ElyEmptyStateComponent {
  readonly title = input.required<string>();
  readonly subtitle = input<string | null>(null);
  readonly icon = input<string>('inbox');
  readonly loading = input<boolean>(false);
}
